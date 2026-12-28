//! C-ABI & Android FFI exports for `krono-downloader`.
//!
//! Enables loading `libkrono_downloader.so` natively from Android (via JNI / UniFFI)
//! or any C-compatible host on Desktop.

use crate::{plan_segments, DEFAULT_MIN_CHUNK_BYTES};
use std::ffi::CString;
use std::os::raw::c_char;

/// Formats planned HTTP Range segments as a JSON array string.
pub fn plan_segments_json_string(total_bytes: u64, requested_segments: usize) -> String {
    let segs = plan_segments(total_bytes, requested_segments, DEFAULT_MIN_CHUNK_BYTES);
    let items: Vec<String> = segs
        .iter()
        .map(|s| {
            format!(
                r#"{{"index":{},"start":{},"end":{}}}"#,
                s.index, s.start_byte, s.end_byte
            )
        })
        .collect();
    format!("[{}]", items.join(","))
}

/// C-ABI entry point returning a heap-allocated NUL-terminated JSON string.
/// Caller must free the returned pointer with [`krono_free_string`].
#[no_mangle]
pub extern "C" fn krono_plan_segments_json(total_bytes: u64, requested_segments: u32) -> *mut c_char {
    let json = plan_segments_json_string(total_bytes, requested_segments as usize);
    CString::new(json)
        .map(CString::into_raw)
        .unwrap_or(std::ptr::null_mut())
}

/// Frees a string previously returned by [`krono_plan_segments_json`].
///
/// # Safety
/// `ptr` must be either null or a pointer previously returned by `krono_plan_segments_json`.
#[no_mangle]
pub unsafe extern "C" fn krono_free_string(ptr: *mut c_char) {
    if !ptr.is_null() {
        let _ = CString::from_raw(ptr);
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::ffi::CStr;

    #[test]
    fn ffi_c_abi_returns_valid_segment_json_and_frees_cleanly() {
        let ptr = krono_plan_segments_json(4 * 1024 * 1024, 4);
        assert!(!ptr.is_null());
        unsafe {
            let s = CStr::from_ptr(ptr).to_str().unwrap().to_string();
            krono_free_string(ptr);
            assert!(s.contains(r#""index":0"#));
            assert!(s.contains(r#""index":3"#));
        }
    }
}
