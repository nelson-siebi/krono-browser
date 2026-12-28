# Krono Desktop (PC — Windows / Linux / macOS)

Version PC de **Krono Browser**, branchée directement sur le cœur partagé **`core-rust/downloader`** (`krono-downloader`).

## Lancer Krono Desktop en local

```bash
cargo run --manifest-path desktop/Cargo.toml
```

Puis ouvre `http://127.0.0.1:17420` (ou empaquette avec Tauri v2 sur Windows/Linux/macOS).

## Lancer les tests Rust (Desktop + Core)

```bash
cargo test --manifest-path desktop/Cargo.toml
```
