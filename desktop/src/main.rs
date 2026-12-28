//! Krono Browser Desktop (PC) — Rust Host Shell
//!
//! Directly links against the shared `krono_downloader` crate from `core-rust/`,
//! exposing the Flagship v2 Desktop UI and native segmented-download planning API.
//! Ready to be packaged with Tauri v2 (WebView2 / WebKitGTK / WKWebView) for
//! Windows, Linux, and macOS.

use krono_downloader::{plan_segments, DEFAULT_MIN_CHUNK_BYTES};
use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream};
use std::thread;

const DESKTOP_UI_HTML: &str = include_str!("../ui/index.html");
const DEFAULT_PORT: u16 = 17420;

fn main() {
    let port: u16 = std::env::var("KRONO_DESKTOP_PORT")
        .ok()
        .and_then(|s| s.parse().ok())
        .unwrap_or(DEFAULT_PORT);

    let addr = format!("127.0.0.1:{port}");
    let listener = TcpListener::bind(&addr).expect("Failed to bind Krono Desktop host");
    println!("=== Krono Browser Desktop (PC) v0.1 ===");
    println!("Core Rust Engine : krono-downloader linked");
    println!("Desktop UI URL   : http://{addr}");
    println!("Press Ctrl+C to stop.");

    for stream in listener.incoming().flatten() {
        thread::spawn(move || handle_client(stream));
    }
}

fn handle_client(mut stream: TcpStream) {
    let mut buf = [0u8; 8192];
    let n = match stream.read(&mut buf) {
        Ok(n) if n > 0 => n,
        _ => return,
    };
    let req = String::from_utf8_lossy(&buf[..n]);
    let first_line = req.lines().next().unwrap_or("");
    let mut parts = first_line.split_whitespace();
    let method = parts.next().unwrap_or("GET");
    let path = parts.next().unwrap_or("/");

    match (method, path) {
        ("GET", "/") | ("GET", "/index.html") => {
            write_response(&mut stream, "200 OK", "text/html; charset=utf-8", DESKTOP_UI_HTML);
        }
        ("GET", "/api/health") => {
            let json = r#"{"app":"Krono Desktop","version":"0.1.0","rustCore":"krono-downloader","status":"ok"}"#;
            write_response(&mut stream, "200 OK", "application/json; charset=utf-8", json);
        }
        ("GET", p) if p.starts_with("/api/plan-segments") => {
            let total = extract_query_u64(p, "bytes").unwrap_or(100 * 1024 * 1024);
            let segs_req = extract_query_u64(p, "segments").unwrap_or(8) as usize;
            let json = build_segments_json(total, segs_req);
            write_response(&mut stream, "200 OK", "application/json; charset=utf-8", &json);
        }
        _ => {
            write_response(&mut stream, "404 Not Found", "application/json", r#"{"error":"not_found"}"#);
        }
    }
}

pub fn build_segments_json(total_bytes: u64, requested_segments: usize) -> String {
    let segs = plan_segments(total_bytes, requested_segments, DEFAULT_MIN_CHUNK_BYTES);
    let items: Vec<String> = segs
        .iter()
        .map(|s| {
            format!(
                r#"{{"index":{},"start":{},"end":{},"length":{}}}"#,
                s.index,
                s.start_byte,
                s.end_byte,
                s.total_bytes()
            )
        })
        .collect();
    format!(
        r#"{{"totalBytes":{},"segmentCount":{},"segments":[{}]}}"#,
        total_bytes,
        segs.len(),
        items.join(",")
    )
}

fn extract_query_u64(path: &str, key: &str) -> Option<u64> {
    let query = path.split('?').nth(1)?;
    for pair in query.split('&') {
        let mut kv = pair.splitn(2, '=');
        if kv.next()? == key {
            return kv.next()?.parse::<u64>().ok();
        }
    }
    None
}

fn write_response(stream: &mut TcpStream, status: &str, content_type: &str, body: &str) {
    let resp = format!(
        "HTTP/1.1 {status}\r\nContent-Type: {content_type}\r\nContent-Length: {}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n{body}",
        body.len()
    );
    let _ = stream.write_all(resp.as_bytes());
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn desktop_bridge_plans_8_segments_via_shared_rust_core() {
        let json = build_segments_json(8 * 1024 * 1024, 8);
        assert!(json.contains(r#""segmentCount":8"#));
        assert!(json.contains(r#""totalBytes":8388608"#));
    }

    #[test]
    fn parses_query_parameters_safely() {
        assert_eq!(extract_query_u64("/api/plan-segments?bytes=1048576&segments=4", "bytes"), Some(1_048_576));
        assert_eq!(extract_query_u64("/api/plan-segments?bytes=1048576&segments=4", "segments"), Some(4));
    }
}
