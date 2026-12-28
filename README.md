# Krono Browser

**Krono** est un navigateur nouvelle génération (Android & PC), **modulaire, léger à l’usage et conçu pour les tâches longues et le multitâche avancé**.

Contrairement aux navigateurs mobiles classiques qui gèlent le JavaScript ou tuent les onglets dès que l’utilisateur bascule vers une autre application (WhatsApp, etc.) ou éteint l’écran, Krono permet d’épingler des onglets en **Mode Tâche Longue** tout en gelant explicitement les onglets secondaires (`0 Mo RAM`) grâce à la sauvegarde/restauration d’état GeckoView.

---

## Architecture du Monorepo

```text
krono-browser/
├── android/
│   ├── core/designsystem/ # Système de design UPDI (Carbon Graphite + Chrono Amber, tabular-nums)
│   ├── core/engine/       # Moteur multi-onglets GeckoView, gel RAM réel (SessionState), Mode PC
│   ├── core/runtime/      # ForegroundService synchronisé aux tâches épinglées, WakeLock CPU, Doze
│   ├── feature/tabs/      # Gestionnaire d’onglets & mémoire (Épinglés / Actifs / Gelés + « Geler autres »)
│   ├── feature/tasks/     # Centre de contrôle télémétrie (RAM PSS, Batterie, Chrono, WakeLock, Mode PC)
│   └── app/               # Dock chronomètre bas (ergonomie pouce), Page d’accueil 0 Mo RAM, GeckoView
├── desktop/               # Version PC (Windows / Linux / macOS) — planifiée
├── core-rust/             # Cœur partagé Android + PC (téléchargeur segmenté façon IDM, moteur de tâches)
├── test-server/           # Serveur Node.js + page de test JS/heartbeat (Phase 0)
├── scripts/               # Scripts ADB de mesure RAM (PSS/RSS) et batterie
└── docs/                  # Architecture technique et feuille de route
```

## Feuille de route

- [x] **Phase 0 (PoC Android)** : GeckoView persistant + `ForegroundService` + serveur de test heartbeat + ABI splits & compression APK + CI GitHub Actions.
- [x] **Phase 1 (Noyau Navigateur & Design System UPDI)** :
  - Identité visuelle **Precision Telemetry × Modular Workbench** (graphite carbone + ambre chrono, zéro style IA générique).
  - Barre de commande ergonomique en bas (*thumb-first*), omnibar intelligente (URL / recherche), page d’accueil Compose `0 Mo RAM`.
  - Multi-onglets avec 3 états réels : **Tâche Longue (épinglé)**, **Standard (actif)**, **Gelé (session fermée + état restauré au clic)**.
  - Bouton 1-clic **« Geler les autres onglets »** et **Mode PC (Desktop User-Agent)** par onglet (Colab, GitHub).
- [x] **Phase 2 (Extensions & Téléchargeur Rust)** : Support natif des extensions Firefox (`:core:extensions` / `WebExtensionController` + catalogue AMO 1-clic) + moteur de téléchargement segmenté HTTP Range façon IDM (`core-rust/downloader` testé en Rust + `:core:downloader` & `:feature:downloads` sur Android).
- [x] **Phase 3 (Multitâche, PC & IA)** : Écran partagé interne glissable à 2 sessions `GeckoView` simultanées, démarrage de `desktop/` (PC Rust branché sur `core-rust/downloader`), et module **Krono IA** (`:feature:ai`) optionnel chargé en *lazy loading* (Gemini / OpenAI / Ollama local).

## Compilation rapide (Android)

```bash
cd android
gradle assembleDebug
```

Les APK optimisés par architecture (`app-arm64-v8a-debug.apk`, ~100 Mo) sont générés dans `android/app/build/outputs/apk/debug/` et automatiquement construits par GitHub Actions.
