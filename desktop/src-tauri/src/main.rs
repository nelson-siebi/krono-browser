#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use krono_downloader::ffi::plan_segments_json_string;
use std::io::{Read, Write};
use std::net::TcpStream;
use std::process::Command;
use std::time::Duration;

#[tauri::command]
fn plan_download_segments(total_bytes: u64, segments: usize) -> String {
    plan_segments_json_string(total_bytes, segments)
}

#[tauri::command]
fn get_launch_target() -> Option<String> {
    std::env::args()
        .skip(1)
        .find(|arg| !arg.starts_with("--") && !arg.trim().is_empty())
}

#[tauri::command]
fn is_private_launch() -> bool {
    std::env::args().any(|arg| arg == "--private" || arg == "--incognito")
}

#[tauri::command]
fn open_external_url(url: String) -> Result<(), String> {
    let trimmed = url.trim();
    if !(trimmed.starts_with("https://") || trimmed.starts_with("http://")) {
        return Err("Seules les URL http:// et https:// sont autorisées.".to_string());
    }

    #[cfg(target_os = "windows")]
    let status = Command::new("cmd")
        .args(["/C", "start", "", trimmed])
        .status();

    #[cfg(target_os = "macos")]
    let status = Command::new("open").arg(trimmed).status();

    #[cfg(all(unix, not(target_os = "macos")))]
    let status = Command::new("xdg-open").arg(trimmed).status();

    status
        .map_err(|e| format!("Impossible d'ouvrir l'URL : {e}"))
        .and_then(|s| {
            if s.success() {
                Ok(())
            } else {
                Err(format!("Le navigateur système a retourné le code {s}"))
            }
        })
}

#[tauri::command]
fn open_default_apps_settings() -> Result<(), String> {
    #[cfg(target_os = "windows")]
    let status = Command::new("cmd")
        .args(["/C", "start", "", "ms-settings:defaultapps"])
        .status();

    #[cfg(target_os = "linux")]
    let status = Command::new("gnome-control-center")
        .arg("default-applications")
        .status()
        .or_else(|_| Command::new("xfce4-mime-settings").status());

    #[cfg(target_os = "macos")]
    let status = Command::new("open")
        .arg("x-apple.systempreferences:com.apple.Desktop-Settings.extension")
        .status();

    status
        .map(|_| ())
        .map_err(|e| format!("Impossible d'ouvrir les paramètres système : {e}"))
}

#[tauri::command]
fn probe_http_headers(url: String) -> Result<String, String> {
    let trimmed = url.trim();
    let without_scheme = trimmed
        .strip_prefix("http://")
        .ok_or_else(|| "L'inspection TCP directe supporte http:// (utilisez DevTools pour HTTPS).".to_string())?;
    let (host_port, path) = match without_scheme.find('/') {
        Some(idx) => (&without_scheme[..idx], &without_scheme[idx..]),
        None => (without_scheme, "/"),
    };
    let addr = if host_port.contains(':') {
        host_port.to_string()
    } else {
        format!("{host_port}:80")
    };

    let mut stream = TcpStream::connect(&addr).map_err(|e| format!("Connexion échouée : {e}"))?;
    let _ = stream.set_read_timeout(Some(Duration::from_secs(4)));
    let _ = stream.set_write_timeout(Some(Duration::from_secs(4)));

    let req = format!(
        "HEAD {path} HTTP/1.1\r\nHost: {host_port}\r\nUser-Agent: KronoBrowser/1.5.4\r\nConnection: close\r\n\r\n"
    );
    stream
        .write_all(req.as_bytes())
        .map_err(|e| format!("Envoi échoué : {e}"))?;

    let mut buf = [0u8; 4096];
    let n = stream
        .read(&mut buf)
        .map_err(|e| format!("Lecture échouée : {e}"))?;
    Ok(String::from_utf8_lossy(&buf[..n]).to_string())
}

fn main() {
    tauri::Builder::default()
        .invoke_handler(tauri::generate_handler![
            plan_download_segments,
            get_launch_target,
            is_private_launch,
            open_external_url,
            open_default_apps_settings,
            probe_http_headers
        ])
        .run(tauri::generate_context!())
        .expect("error while running Krono Browser Desktop");
}
