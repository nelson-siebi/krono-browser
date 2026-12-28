# Feuille de Route — Krono Browser (Android & PC)

## Phase 0 — Preuve de concept (Actuelle)
- Squelette modulaire Android (`:core:engine`, `:core:runtime`, `:app`).
- Maintien d’une `GeckoSession` active en arrière-plan + `ForegroundService` + `WakeLock` + exemption Doze.
- Serveur de test heartbeat (`test-server/`) + script ADB (`scripts/measure_android.sh`).
- CI GitHub Actions générant les APK splités par ABI.

## Phase 1 — Noyau Navigateur & Gestion RAM Intelligente
- Gestionnaire multi-onglets avec 3 états : **Tâche Longue (épinglé)**, **Actif**, **Gelé / Déchargé**.
- Tableau de bord des tâches longues (progression, alertes, détection de déconnexion, reprise).
- Persistance de l’état des onglets après redémarrage du processus.

## Phase 2 — Extensions & Moteur de Téléchargement Rust
- Module `:core:extensions` basé sur `WebExtensionController` de GeckoView (installation `.xpi`, permissions, gestionnaire d’extensions).
- Module `core-rust/downloader` : téléchargement multi-segments (HTTP Range), pause/reprise fiable, file d’attente, limites de bande passante, intégré sur Android via UniFFI.

## Phase 3 — Multitâche Avancé, Desktop PC & Assistant IA
- Écran partagé interne (2 onglets côte à côte) et mode fenêtre flottante / PiP.
- Démarrage de `desktop/` (Windows / Linux / macOS) réutilisant `core-rust/`.
- Module `:feature:ai` optionnel et désactivable (zéro impact RAM tant qu’inutilisé).
