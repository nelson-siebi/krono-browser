# Architecture Technique — Krono Browser

## 1. Principes directeurs

1. **Modularité stricte** : chaque responsabilité possède son module Gradle isolé (`:core:designsystem`, `:core:engine`, `:core:runtime`, `:feature:tabs`, `:feature:tasks`, puis `:core:extensions`, `:core:downloader`, `:feature:ai`).
2. **Légèreté réelle à l’exécution** :
   - Les nouveaux onglets s’ouvrent sur `KronoStartPage` (Compose natif, **0 `GeckoSession` allouée**).
   - Le gel d’onglet (`freezeTab` / `freezeAllNonPinnedBackgroundTabs`) ferme réellement la `GeckoSession` après sauvegarde du `GeckoSession.SessionState`, libérant la RAM du processus de contenu tout en restaurant l’historique et le scroll au réveil.
3. **Direction artistique UPDI (Zéro slop IA)** :
   - Archétype **Precision Telemetry × Structured Modular Workbench** (Niveau d’expressivité 3).
   - Palette **Carbon Graphite** (`#101110` / `#161816` / `#1E211E`), séparations hairline `1dp`, accent **Chrono Amber (`#E89B2D`)** réservé aux tâches longues actives, et chiffres tabulaires (`tnum`) sur toutes les métriques.
   - Navigation **thumb-first** par dock chronomètre en bas de l’écran pour maximiser la surface web.
4. **Partage Android + PC via Rust (`core-rust/`)** : la logique critique bas niveau (téléchargement segmenté HTTP Range + reprise SQLite, file de tâches, synchronisation) sera écrite en Rust et exposée à Android via **UniFFI** et au desktop en natif.

## 2. Cycle de vie Multi-Onglets & Persistance Android

- **`KronoApplication`** instancie `KronoEngineManager` au niveau du processus applicatif.
- **`KronoEngineManager` (`:core:engine`)** gère la table des `GeckoSession` et leurs états :
  - `PINNED_LONG_TASK` : `session.setActive(true)` reste forcé même lorsqu’un autre onglet est affiché ou que l’utilisateur passe sur WhatsApp / éteint l’écran.
  - `ACTIVE` : actif uniquement quand affiché au premier plan.
  - `FROZEN` : `session.close()` exécuté, `SessionState` conservé en mémoire pour restauration transparente (`session.restoreState`).
- **`KronoForegroundService` (`:core:runtime`)** se synchronise automatiquement avec `pinnedCount` : il démarre dès le premier onglet épinglé, affiche le nombre de tâches + chrono + RAM + batterie, et s’arrête proprement dès que la dernière tâche est libérée.
