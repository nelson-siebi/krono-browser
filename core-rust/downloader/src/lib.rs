//! Krono Browser — Shared Segmented Download Engine (Android + PC)
//!
//! Pure, zero-bloat Rust core implementing IDM-style multi-segment HTTP Range
//! partitioning, persistent resume manifests, and parallel chunk assembly.
//! Designed to be exposed to Android via UniFFI/JNI and to Krono Desktop natively.

pub mod ffi;

use std::fs::{self, OpenOptions};
use std::io::{self, Read, Seek, SeekFrom, Write};
use std::net::TcpStream;
use std::path::{Path, PathBuf};
use std::sync::{Arc, Mutex};
use std::thread;

/// Minimum chunk size (256 KiB) before splitting into additional parallel segments.
pub const DEFAULT_MIN_CHUNK_BYTES: u64 = 256 * 1024;
pub const MAX_SEGMENTS: usize = 16;

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum DownloadStatus {
    Queued,
    Running,
    Paused,
    Completed,
    Failed(String),
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct SegmentState {
    pub index: usize,
    pub start_byte: u64,
    pub end_byte: u64, // inclusive
    pub downloaded_bytes: u64,
}

impl SegmentState {
    pub fn total_bytes(&self) -> u64 {
        if self.end_byte >= self.start_byte {
            self.end_byte - self.start_byte + 1
        } else {
            0
        }
    }

    pub fn is_complete(&self) -> bool {
        self.downloaded_bytes >= self.total_bytes()
    }

    /// Returns the remaining inclusive byte range `(resume_start, end_byte)` for HTTP `Range`,
    /// or `None` if this segment is already complete.
    pub fn remaining_range(&self) -> Option<(u64, u64)> {
        if self.is_complete() {
            None
        } else {
            Some((self.start_byte + self.downloaded_bytes, self.end_byte))
        }
    }

    pub fn progress_ratio(&self) -> f32 {
        let total = self.total_bytes();
        if total == 0 {
            1.0
        } else {
            (self.downloaded_bytes as f32 / total as f32).clamp(0.0, 1.0)
        }
    }
}

#[derive(Debug, Clone)]
pub struct DownloadManifest {
    pub id: String,
    pub url: String,
    pub output_path: PathBuf,
    pub total_bytes: u64,
    pub supports_range: bool,
    pub segments: Vec<SegmentState>,
}

impl DownloadManifest {
    pub fn new(
        id: impl Into<String>,
        url: impl Into<String>,
        output_path: impl Into<PathBuf>,
        total_bytes: u64,
        supports_range: bool,
        requested_segments: usize,
    ) -> Self {
        let segments = plan_segments(
            total_bytes,
            if supports_range { requested_segments } else { 1 },
            DEFAULT_MIN_CHUNK_BYTES,
        );
        Self {
            id: id.into(),
            url: url.into(),
            output_path: output_path.into(),
            total_bytes,
            supports_range,
            segments,
        }
    }

    pub fn downloaded_bytes(&self) -> u64 {
        self.segments.iter().map(|s| s.downloaded_bytes).sum()
    }

    pub fn is_complete(&self) -> bool {
        !self.segments.is_empty() && self.segments.iter().all(SegmentState::is_complete)
    }

    pub fn progress_percent(&self) -> f32 {
        if self.total_bytes == 0 {
            return 0.0;
        }
        ((self.downloaded_bytes() as f64 / self.total_bytes as f64) * 100.0) as f32
    }

    pub fn manifest_path(&self) -> PathBuf {
        let mut p = self.output_path.as_os_str().to_os_string();
        p.push(".krono.dl");
        PathBuf::from(p)
    }

    /// Persists resume state atomically to `<output>.krono.dl` so interrupted downloads
    /// can resume from the exact byte offset on next launch.
    pub fn save_resume_file(&self) -> io::Result<()> {
        let path = self.manifest_path();
        let tmp_path = path.with_extension("dl.tmp");
        let mut out = String::new();
        out.push_str(&format!("id={}\n", self.id));
        out.push_str(&format!("url={}\n", self.url));
        out.push_str(&format!("total={}\n", self.total_bytes));
        out.push_str(&format!("range={}\n", self.supports_range));
        for seg in &self.segments {
            out.push_str(&format!(
                "seg={},{},{},{}\n",
                seg.index, seg.start_byte, seg.end_byte, seg.downloaded_bytes
            ));
        }
        fs::write(&tmp_path, out)?;
        fs::rename(tmp_path, path)?;
        Ok(())
    }

    /// Restores a previously saved `.krono.dl` resume manifest from disk.
    pub fn load_resume_file(output_path: impl AsRef<Path>) -> io::Result<Self> {
        let output_path = output_path.as_ref().to_path_buf();
        let mut mpath = output_path.as_os_str().to_os_string();
        mpath.push(".krono.dl");
        let content = fs::read_to_string(PathBuf::from(mpath))?;

        let mut id = String::new();
        let mut url = String::new();
        let mut total_bytes = 0u64;
        let mut supports_range = false;
        let mut segments = Vec::new();

        for line in content.lines() {
            if let Some(v) = line.strip_prefix("id=") {
                id = v.to_string();
            } else if let Some(v) = line.strip_prefix("url=") {
                url = v.to_string();
            } else if let Some(v) = line.strip_prefix("total=") {
                total_bytes = v.parse().unwrap_or(0);
            } else if let Some(v) = line.strip_prefix("range=") {
                supports_range = v == "true";
            } else if let Some(v) = line.strip_prefix("seg=") {
                let parts: Vec<&str> = v.split(',').collect();
                if parts.len() == 4 {
                    segments.push(SegmentState {
                        index: parts[0].parse().unwrap_or(0),
                        start_byte: parts[1].parse().unwrap_or(0),
                        end_byte: parts[2].parse().unwrap_or(0),
                        downloaded_bytes: parts[3].parse().unwrap_or(0),
                    });
                }
            }
        }

        if id.is_empty() || url.is_empty() || segments.is_empty() {
            return Err(io::Error::new(
                io::ErrorKind::InvalidData,
                "Corrupted Krono download resume manifest",
            ));
        }

        Ok(Self {
            id,
            url,
            output_path,
            total_bytes,
            supports_range,
            segments,
        })
    }
}

/// Computes non-overlapping, contiguous inclusive HTTP byte ranges for a file.
pub fn plan_segments(
    total_bytes: u64,
    requested_segments: usize,
    min_chunk_bytes: u64,
) -> Vec<SegmentState> {
    if total_bytes == 0 {
        return Vec::new();
    }

    let safe_requested = requested_segments.clamp(1, MAX_SEGMENTS);
    let max_by_size = if min_chunk_bytes == 0 {
        safe_requested
    } else {
        (total_bytes / min_chunk_bytes).max(1) as usize
    };
    let count = safe_requested.min(max_by_size).max(1);

    let base_chunk = total_bytes / count as u64;
    let remainder = total_bytes % count as u64;

    let mut segments = Vec::with_capacity(count);
    let mut cursor = 0u64;
    for index in 0..count {
        let extra = if (index as u64) < remainder { 1 } else { 0 };
        let len = base_chunk + extra;
        let end = cursor + len - 1;
        segments.push(SegmentState {
            index,
            start_byte: cursor,
            end_byte: end,
            downloaded_bytes: 0,
        });
        cursor = end + 1;
    }
    segments
}

/// Executes a parallel multi-segment HTTP/1.1 Range download (for `http://host:port/path`).
/// Pre-allocates the destination file and writes each segment directly at its byte offset.
pub fn execute_http_segmented_download(manifest: &mut DownloadManifest) -> io::Result<()> {
    let (host_port, req_path) = parse_http_url(&manifest.url)?;

    let file = OpenOptions::new()
        .create(true)
        .write(true)
        .read(true)
        .open(&manifest.output_path)?;
    file.set_len(manifest.total_bytes)?;
    drop(file);

    let shared_manifest = Arc::new(Mutex::new(manifest.clone()));
    let mut handles = Vec::new();

    for seg in manifest.segments.clone() {
        let Some((resume_start, end_byte)) = seg.remaining_range() else {
            continue;
        };
        let host_port = host_port.clone();
        let req_path = req_path.clone();
        let out_path = manifest.output_path.clone();
        let shared = Arc::clone(&shared_manifest);
        let seg_index = seg.index;

        handles.push(thread::spawn(move || -> io::Result<()> {
            let mut stream = TcpStream::connect(&host_port)?;
            let req = format!(
                "GET {req_path} HTTP/1.1\r\nHost: {host_port}\r\nRange: bytes={resume_start}-{end_byte}\r\nConnection: close\r\n\r\n"
            );
            stream.write_all(req.as_bytes())?;

            let mut raw = Vec::new();
            stream.read_to_end(&mut raw)?;

            let header_end = find_header_end(&raw).ok_or_else(|| {
                io::Error::new(io::ErrorKind::InvalidData, "Malformed HTTP response")
            })?;
            let body = &raw[header_end..];
            let expected = (end_byte - resume_start + 1) as usize;
            if body.len() < expected {
                return Err(io::Error::new(
                    io::ErrorKind::UnexpectedEof,
                    format!("Short read on segment {seg_index}: got {}, expected {expected}", body.len()),
                ));
            }

            let mut f = OpenOptions::new().write(true).open(&out_path)?;
            f.seek(SeekFrom::Start(resume_start))?;
            f.write_all(&body[..expected])?;

            if let Ok(mut guard) = shared.lock() {
                if let Some(s) = guard.segments.get_mut(seg_index) {
                    s.downloaded_bytes += expected as u64;
                }
                let _ = guard.save_resume_file();
            }
            Ok(())
        }));
    }

    for h in handles {
        let res = h
            .join()
            .map_err(|_| io::Error::new(io::ErrorKind::Other, "Segment worker panicked"))?;
        res?;
    }

    let updated = shared_manifest
        .lock()
        .map_err(|_| io::Error::new(io::ErrorKind::Other, "Manifest lock poisoned"))?
        .clone();
    *manifest = updated;

    if manifest.is_complete() {
        let _ = fs::remove_file(manifest.manifest_path());
    }
    Ok(())
}

fn parse_http_url(url: &str) -> io::Result<(String, String)> {
    let without_scheme = url
        .strip_prefix("http://")
        .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidInput, "Only http:// is supported in core test transport"))?;
    let (host_port, path) = match without_scheme.find('/') {
        Some(idx) => (&without_scheme[..idx], &without_scheme[idx..]),
        None => (without_scheme, "/"),
    };
    let resolved_host = if host_port.contains(':') {
        host_port.to_string()
    } else {
        format!("{host_port}:80")
    };
    Ok((resolved_host, path.to_string()))
}

fn find_header_end(buf: &[u8]) -> Option<usize> {
    buf.windows(4)
        .position(|w| w == b"\r\n\r\n")
        .map(|pos| pos + 4)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::net::TcpListener;

    #[test]
    fn plans_exact_contiguous_segments_with_remainder() {
        let segs = plan_segments(1003, 4, 100);
        assert_eq!(segs.len(), 4);
        assert_eq!((segs[0].start_byte, segs[0].end_byte), (0, 250));
        assert_eq!((segs[1].start_byte, segs[1].end_byte), (251, 501));
        assert_eq!((segs[2].start_byte, segs[2].end_byte), (502, 752));
        assert_eq!((segs[3].start_byte, segs[3].end_byte), (753, 1002));
        let sum: u64 = segs.iter().map(SegmentState::total_bytes).sum();
        assert_eq!(sum, 1003);
    }

    #[test]
    fn falls_back_to_single_segment_for_small_files() {
        let segs = plan_segments(128 * 1024, 8, DEFAULT_MIN_CHUNK_BYTES);
        assert_eq!(segs.len(), 1);
        assert_eq!((segs[0].start_byte, segs[0].end_byte), (0, 128 * 1024 - 1));
    }

    #[test]
    fn persists_and_restores_resume_manifest() {
        let tmp_dir = std::env::temp_dir().join("krono_dl_manifest_test");
        let _ = fs::create_dir_all(&tmp_dir);
        let out_file = tmp_dir.join("archive.bin");

        let mut manifest = DownloadManifest::new(
            "dl-42",
            "http://example.com/archive.bin",
            &out_file,
            2 * 1024 * 1024,
            true,
            4,
        );
        manifest.segments[0].downloaded_bytes = 524_288; // complete
        manifest.segments[1].downloaded_bytes = 100_000; // partial
        manifest.save_resume_file().unwrap();

        let restored = DownloadManifest::load_resume_file(&out_file).unwrap();
        assert_eq!(restored.id, "dl-42");
        assert!(restored.segments[0].is_complete());
        assert_eq!(restored.segments[0].remaining_range(), None);
        assert_eq!(
            restored.segments[1].remaining_range(),
            Some((524_288 + 100_000, 1_048_575))
        );

        let _ = fs::remove_dir_all(&tmp_dir);
    }

    #[test]
    fn executes_parallel_4_segment_http_range_download_end_to_end() {
        let payload: Arc<Vec<u8>> = Arc::new((0..(1024 * 1024)).map(|i| (i % 251) as u8).collect());
        let listener = TcpListener::bind("127.0.0.1:0").unwrap();
        let addr = listener.local_addr().unwrap();

        let server_payload = Arc::clone(&payload);
        let server_handle = thread::spawn(move || {
            for _ in 0..4 {
                let (mut stream, _) = listener.accept().unwrap();
                let mut req_buf = [0u8; 1024];
                let n = stream.read(&mut req_buf).unwrap();
                let req_str = String::from_utf8_lossy(&req_buf[..n]);
                let range_line = req_str
                    .lines()
                    .find(|l| l.to_ascii_lowercase().starts_with("range: bytes="))
                    .unwrap();
                let bounds = range_line.split('=').nth(1).unwrap().trim();
                let mut parts = bounds.split('-');
                let start: usize = parts.next().unwrap().parse().unwrap();
                let end: usize = parts.next().unwrap().parse().unwrap();
                let slice = &server_payload[start..=end];
                let header = format!(
                    "HTTP/1.1 206 Partial Content\r\nContent-Length: {}\r\nAccept-Ranges: bytes\r\n\r\n",
                    slice.len()
                );
                stream.write_all(header.as_bytes()).unwrap();
                stream.write_all(slice).unwrap();
            }
        });

        let tmp_dir = std::env::temp_dir().join("krono_dl_e2e_test");
        let _ = fs::create_dir_all(&tmp_dir);
        let out_file = tmp_dir.join("payload.bin");

        let mut manifest = DownloadManifest::new(
            "e2e-1",
            format!("http://{addr}/payload.bin"),
            &out_file,
            payload.len() as u64,
            true,
            4,
        );
        execute_http_segmented_download(&mut manifest).unwrap();
        server_handle.join().unwrap();

        assert!(manifest.is_complete());
        let downloaded = fs::read(&out_file).unwrap();
        assert_eq!(downloaded, *payload);

        let _ = fs::remove_dir_all(&tmp_dir);
    }
}
