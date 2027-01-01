#![cfg_attr(not(debug_assertions), windows_subsystem = "windows")]

use krono_downloader::ffi::plan_segments_json_string;
use serde::Serialize;
use std::io::{Read, Write};
use std::net::TcpStream;
use std::process::Command;
use std::time::Duration;
use tauri::{
    AppHandle, Emitter, LogicalPosition, LogicalSize, Manager, Url, WebviewBuilder, WebviewUrl,
};

const MAIN_WINDOW_LABEL: &str = "main";
const CHROME_WEBVIEW_LABEL: &str = "chrome";

#[derive(Clone, Serialize)]
struct TabNavPayload {
    tab_id: String,
    url: String,
}

fn tab_label(tab_id: &str) -> String {
    let clean: String = tab_id
        .chars()
        .filter(|c| c.is_ascii_alphanumeric() || *c == '-' || *c == '_')
        .collect();
    format!("tab-{clean}")
}

#[tauri::command]
fn tab_open_or_navigate(
    app: AppHandle,
    tab_id: String,
    url: String,
    x: f64,
    y: f64,
    width: f64,
    height: f64,
    user_agent: Option<String>,
) -> Result<(), String> {
    let parsed = Url::parse(url.trim()).map_err(|e| format!("URL invalide : {e}"))?;
    let label = tab_label(&tab_id);
    let pos = LogicalPosition::new(x.max(0.0), y.max(0.0));
    let size = LogicalSize::new(width.max(120.0), height.max(120.0));

    if let Some(existing) = app.get_webview(&label) {
        existing
            .set_position(pos)
            .map_err(|e| format!("set_position : {e}"))?;
        existing
            .set_size(size)
            .map_err(|e| format!("set_size : {e}"))?;
        existing
            .navigate(parsed)
            .map_err(|e| format!("navigate : {e}"))?;
        existing.show().map_err(|e| format!("show : {e}"))?;
        return Ok(());
    }

    let window = app
        .get_window(MAIN_WINDOW_LABEL)
        .ok_or_else(|| "Fenêtre principale introuvable".to_string())?;

    let emit_app = app.clone();
    let emit_tab_id = tab_id.clone();

    let mut builder = WebviewBuilder::new(&label, WebviewUrl::External(parsed)).on_navigation(
        move |nav_url| {
            let _ = emit_app.emit_to(
                CHROME_WEBVIEW_LABEL,
                "krono:tab-nav",
                TabNavPayload {
                    tab_id: emit_tab_id.clone(),
                    url: nav_url.to_string(),
                },
            );
            true
        },
    );

    if let Some(ua) = user_agent.filter(|u| !u.trim().is_empty()) {
        builder = builder.user_agent(&ua);
    }

    window
        .add_child(builder, pos, size)
        .map_err(|e| format!("Création webview onglet échouée : {e}"))?;

    Ok(())
}

#[tauri::command]
fn tab_set_bounds(
    app: AppHandle,
    tab_id: String,
    x: f64,
    y: f64,
    width: f64,
    height: f64,
) -> Result<(), String> {
    let label = tab_label(&tab_id);
    if let Some(wv) = app.get_webview(&label) {
        wv.set_position(LogicalPosition::new(x.max(0.0), y.max(0.0)))
            .map_err(|e| e.to_string())?;
        wv.set_size(LogicalSize::new(width.max(120.0), height.max(120.0)))
            .map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[tauri::command]
fn tab_show(app: AppHandle, tab_id: String) -> Result<(), String> {
    let label = tab_label(&tab_id);
    if let Some(wv) = app.get_webview(&label) {
        wv.show().map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[tauri::command]
fn tab_hide(app: AppHandle, tab_id: String) -> Result<(), String> {
    let label = tab_label(&tab_id);
    if let Some(wv) = app.get_webview(&label) {
        wv.hide().map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[tauri::command]
fn tab_hide_all(app: AppHandle) -> Result<(), String> {
    for (label, wv) in app.webviews() {
        if label != CHROME_WEBVIEW_LABEL {
            let _ = wv.hide();
        }
    }
    Ok(())
}

#[tauri::command]
fn tab_close(app: AppHandle, tab_id: String) -> Result<(), String> {
    let label = tab_label(&tab_id);
    if let Some(wv) = app.get_webview(&label) {
        wv.close().map_err(|e| e.to_string())?;
    }
    Ok(())
}

#[tauri::command]
fn tab_eval(app: AppHandle, tab_id: String, script: String) -> Result<(), String> {
    let label = tab_label(&tab_id);
    if let Some(wv) = app.get_webview(&label) {
        wv.eval(&script).map_err(|e| e.to_string())?;
    }
    Ok(())
}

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
        "HEAD {path} HTTP/1.1\r\nHost: {host_port}\r\nUser-Agent: KronoBrowser/1.5.7\r\nConnection: close\r\n\r\n"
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
        .setup(|app| {
            let window = tauri::window::WindowBuilder::new(app, MAIN_WINDOW_LABEL)
                .title("Krono Browser")
                .inner_size(1360.0, 860.0)
                .min_inner_size(960.0, 620.0)
                .center()
                .resizable(true)
                .build()?;

            let chrome = WebviewBuilder::new(
                CHROME_WEBVIEW_LABEL,
                WebviewUrl::App("index.html".into()),
            )
            .auto_resize();

            window.add_child(
                chrome,
                LogicalPosition::new(0.0, 0.0),
                LogicalSize::new(1360.0, 860.0),
            )?;

            Ok(())
        })
        .on_window_event(|window, event| {
            if let tauri::WindowEvent::CloseRequested { .. } = event {
                window.app_handle().exit(0);
            }
        })
        .invoke_handler(tauri::generate_handler![
            tab_open_or_navigate,
            tab_set_bounds,
            tab_show,
            tab_hide,
            tab_hide_all,
            tab_close,
            tab_eval,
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
