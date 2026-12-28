# Krono Browser

**Krono** est un navigateur nouvelle génération (Android & PC), **modulaire, léger à l’usage et conçu pour les tâches longues et le multitâche avancé**.

Contrairement aux navigateurs mobiles classiques qui gèlent le JavaScript ou tuent les onglets dès que l’utilisateur bascule vers une autre application (WhatsApp, etc.) ou éteint l’écran, Krono permet d’épingler des onglets en **Mode Tâche Longue** tout en gelant agressivement les onglets secondaires pour préserver la RAM et la batterie.

---

## Architecture du Monorepo

```text
krono-browser/
├── android/          # Application Android (Kotlin + Jetpack Compose + GeckoView)
│   ├── core/engine/  # Gestionnaire GeckoRuntime & GeckoSession persistantes
│   ├── core/runtime/ # ForegroundService (specialUse), WakeLock CPU, télémétrie RAM/Batterie
│   └── app/          # Interface Compose, contrôles Tâche Longue, HUD télémétrie
├── desktop/          # Version PC (Windows / Linux / macOS) — planifiée
├── core-rust/        # Cœur partagé Android + PC (téléchargeur segmenté façon IDM, gestionnaire de tâches)
├── test-server/      # Serveur Node.js + page de test JS/heartbeat (Phase 0)
├── scripts/          # Scripts ADB de mesure RAM (PSS/RSS) et batterie
└── docs/             # Architecture technique et feuille de route
```

## Feuille de route

- [x] **Phase 0 (PoC Android)** : Squelette modulaire Kotlin + Compose + GeckoView + `ForegroundService` + serveur de test heartbeat + ABI splits & compression APK + CI GitHub Actions.
- [ ] **Phase 1 (Noyau Navigateur)** : Multi-onglets, politique RAM intelligente (*Épinglé/Tâche longue* vs *Gelé*), gestionnaire de tâches & reprise après interruption.
- [ ] **Phase 2 (Extensions & Téléchargeur Rust)** : Support des extensions Firefox (`WebExtensionController` / `.xpi`) + moteur de téléchargement segmenté façon IDM dans `core-rust/` (UniFFI).
- [ ] **Phase 3 (Multitâche & PC & IA)** : Écran partagé interne / fenêtres flottantes, version `desktop/`, et module Assistant IA optionnel chargé à la demande.

## Compilation rapide (Android)

```bash
cd android
gradle assembleDebug
```

Les APK optimisés par architecture (ex. `app-arm64-v8a-debug.apk`) sont générés dans `android/app/build/outputs/apk/debug/` et automatiquement construits par GitHub Actions.

## Protocole de test Phase 0

```bash
node test-server/server.mjs
```

Consultez [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) et [docs/ROADMAP.md](docs/ROADMAP.md) pour les détails techniques.
