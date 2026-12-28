#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use krono_downloader::ffi::plan_segments_json_string;

#[tauri::command]
fn plan_download_segments(total_bytes: u64, segments: usize) -> String {
    plan_segments_json_string(total_bytes, segments)
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![plan_download_segments])
        .run(tauri::generate_context!())
        .expect("error while running Krono Browser Desktop");
}
