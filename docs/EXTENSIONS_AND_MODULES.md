# Krono Browser — Guide Développeur : Extensions, IA Colab & Modules (Nelsius Studio)

Krono Browser est conçu avec une architecture **modulaire** (`core/*` + `feature/*`) basée sur **GeckoView (moteur Firefox)** sur Android et **Tauri** sur PC. Ce guide explique comment créer des extensions, connecter une IA externe (Google Colab / Ollama / API perso) et brancher de nouveaux services Nelsius (comme une plateforme d'actualités) sans toucher au cœur du navigateur.

---

## 1. Créer une Extension pour Krono Browser (WebExtensions `.xpi`)

Krono supporte nativement le standard **WebExtensions** (compatible Firefox / Chrome Manifest V2 & V3) via `KronoExtensionManager`.

### Structure minimale d'une extension
```text
mon-extension-krono/
├── manifest.json
├── content.js      # Modifie les pages web, injecte des boutons/UI, automatise des actions
├── background.js   # Écoute les requêtes réseau, gère des proxies/VPN, stocke des données
└── icon.png
```

### Exemple `manifest.json`
```json
{
  "manifest_version": 2,
  "name": "Mon Outil Nelsius",
  "version": "1.0.0",
  "description": "Ajoute des outils personnalisés directement sur les pages web dans Krono.",
  "permissions": ["storage", "tabs", "<all_urls>"],
  "content_scripts": [
    {
      "matches": ["<all_urls>"],
      "js": ["content.js"]
    }
  ],
  "background": {
    "scripts": ["background.js"]
  }
}
```

### Empaqueter et installer dans Krono
1. Compressez le contenu du dossier en archive ZIP et renommez-la en **`mon-extension.xpi`**.
2. Hébergez le `.xpi` sur GitHub Releases, votre serveur ou Mozilla AMO.
3. Dans Krono Browser : ouvrez **Menu Krono → Extensions → Installer depuis une URL (`.xpi`)** et collez le lien.
4. Chaque extension dispose de sa propre fiche laboratoire (permissions, activation/désactivation, mise à jour, désinstallation).

---

## 2. Connecter votre propre IA hébergée sur Google Colab (ou Ollama / Serveur Perso)

L'**Assistant IA Vocal** et le **Chat IA** de Krono utilisent tous les deux `KronoAiManager`, qui supporte n'importe quel endpoint compatible OpenAI (`/v1/chat/completions`), Ollama (`/api/chat`), ou simple JSON `{"response": "..."}`.

### Exemple serveur rapide sur Google Colab (FastAPI + Cloudflared)
```python
from fastapi import FastAPI
from pydantic import BaseModel

app = FastAPI()

class ChatReq(BaseModel):
    model: str = "colab-llm"
    messages: list[dict]

@app.post("/v1/chat/completions")
def chat(req: ChatReq):
    user_prompt = req.messages[-1]["content"]
    # Appelez ici votre modèle (vLLM, Transformers, llama.cpp, etc.)
    reply = "Votre réponse générée par Colab"
    return {
        "choices": [{"message": {"role": "assistant", "content": reply}}]
    }
```
1. Exposez le port avec `cloudflared tunnel --url http://localhost:8000` (ou `ngrok`).
2. Dans Krono : **Assistant IA → ⚙ Réglages → Fournisseur : Colab / Ollama / Serveur Perso**.
3. Collez `https://votre-tunnel.trycloudflare.com/v1/chat/completions` et cliquez sur **Tester la connexion**.
4. Dès que le test passe, **la Bulle IA Vocale** sur toutes vos pages utilise immédiatement votre IA Colab pour parler, réfléchir, déplacer son curseur lumineux, remplir des formulaires et cliquer en direct sous vos yeux !

---

## 3. Brancher de futurs services Nelsius (ex. Plateforme d'Actualités)

Le contrat [`KronoFeedContract.kt`](../android/core/storage/src/main/java/com/krono/browser/core/storage/KronoFeedContract.kt) permet d'ajouter un flux d'actualités ou des cartes partenaires sur la page d'accueil sans modifier le moteur :

```kotlin
class NelsiusNewsFeedProvider : KronoFeedProvider {
    override val providerId = "nelsius_news"
    override val displayName = "Nelsius Actualités"

    override suspend fun fetchFeed(limit: Int): List<KronoFeedCard> {
        // Appeler votre API JSON Nelsius News et retourner List<KronoFeedCard>
        return emptyList()
    }
}

// Au démarrage dans KronoApplication :
KronoServiceRegistry.registerFeedProvider(NelsiusNewsFeedProvider())
```

---

## 4. Architecture Modulaire Android
- `core:engine` — Moteur GeckoView (onglets, tâches longues, sessions isolées `S1`/`S2`, mode privé, export PDF, curseur IA).
- `core:downloader` — Moteur IDM multi-segments résilient (HTTP 206, reprise après crash, images Base64/Google).
- `core:extensions` — Gestionnaire WebExtensions `.xpi` + catalogue AMO.
- `core:runtime` — Service avant-plan, WakeLock CPU, notifications épurées.
- `core:storage` — Paramètres, historique, raccourcis, et `KronoServiceRegistry`.
- `feature:ai`, `feature:downloads`, `feature:izydownloader`, `feature:extensions`, `feature:tabs`, `feature:tasks` — Modules UI indépendants et faciles à maintenir.
