# Krono Core (Rust)

Ce dossier accueillera le cœur partagé entre **Krono Android** (via Mozilla UniFFI) et **Krono Desktop** (natif) :

- `downloader/` — Moteur de téléchargement segmenté façon IDM (HTTP Range, reprise après coupure, persistance SQLite).
- `task-engine/` — Orchestrateur de tâches longues, file d’attente et journal d’événements.
- `sync/` — Synchronisation future des tâches et onglets entre mobile et PC.
