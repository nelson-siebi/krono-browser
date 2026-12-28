# Architecture Technique — Krono Browser

## 1. Principes directeurs

1. **Modularité stricte** : le moteur web, le runtime arrière-plan, le téléchargeur, les extensions et l’IA vivent dans des modules indépendants.
2. **Légèreté à l’exécution** : les modules avancés (IA, téléchargeur, outils secondaires) sont chargés paresseusement (*lazy loading*). Les onglets non marqués « Tâche Longue » sont gelés pour limiter l’empreinte RAM.
3. **Partage Android + PC via Rust (`core-rust/`)** : la logique critique bas niveau (téléchargement segmenté HTTP Range + reprise SQLite, file de tâches, synchronisation) est écrite une seule fois en Rust et exposée à Android via **UniFFI** et au desktop en natif.

## 2. Cycle de vie Android (Phase 0)

- **`KronoApplication`** instancie `KronoEngineManager` au niveau du processus applicatif.
- **`KronoEngineManager` (`:core:engine`)** possède le `GeckoRuntime` et les `GeckoSession`. Lorsqu’une `Activity` passe en arrière-plan (`onStop`) ou est recréée, seule la surface visuelle (`GeckoView`) est détachée via `releaseSession()`, **sans fermer la `GeckoSession`**.
- Quand un onglet est épinglé en **Mode Tâche Longue** :
  - `GeckoSession.setActive(true)` est maintenu explicitement.
  - `KronoForegroundService` (`:core:runtime`) démarre en `foregroundServiceType="specialUse"` avec une notification persistante affichant Uptime, RAM (PSS) et Batterie.
  - Un `PARTIAL_WAKE_LOCK` optionnel (avec timeout de sécurité) permet de garder le CPU actif écran éteint.

## 3. Optimisation de la taille APK

GeckoView embarque `libxul.so`. Pour garder des téléchargements raisonnables :
- **ABI splits** (`arm64-v8a`, `armeabi-v7a`, `x86_64`) dans `android/app/build.gradle.kts`.
- **Compression des bibliothèques natives** (`jniLibs.useLegacyPackaging = true`) pour réduire la taille de téléchargement de l’APK de ~187 Mo à ~65–75 Mo sur `arm64-v8a`.
