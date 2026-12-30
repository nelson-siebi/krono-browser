const ARCH_ITEMS = [
  {
    title: "Sessions longues maintenues même écran éteint",
    body: "Quitter un navigateur mobile ordinaire suspend le JavaScript et tue l'onglet en arrière-plan. Krono épingle les tâches critiques dans un Foreground Service Android dédié avec WakeLock CPU, récupère automatiquement les processus arrêtés (sans écran blanc) et décharge les onglets inactifs à 0 Mo de RAM.",
    facts: [
      { val: "0 Mo", lbl: "RAM par onglet gelé" },
      { val: "GeckoView", lbl: "Moteur Firefox natif" },
      { val: "Auto", lbl: "Reprise anti-écran blanc" }
    ]
  },
  {
    title: "IzyDownloader intégré pour vidéo HD et audio",
    body: "Sur YouTube, TikTok, Instagram, Facebook ou X, Krono détecte le flux vidéo en cours de lecture. Prévisualisez la source, choisissez le format MP4 ou MP3 (avec chunks 4 Mo et rafraîchissement automatique d'URL signée) et retrouvez vos fichiers avec leurs vraies vignettes.",
    facts: [
      { val: "MP4 / MP3", lbl: "Vidéo HD & Audio" },
      { val: "4 Mo", lbl: "Chunks CDN résistants" },
      { val: "Auto", lbl: "Rafraîchissement URL signée" }
    ]
  },
  {
    title: "Téléchargeur multi-segments façon IDM",
    body: "Les fichiers volumineux sont découpés jusqu'à 8 flux HTTP Range parallèles avec file d'attente configurable, reprise exacte octet par octet, vitesse et temps restant estimé (ETA). Chaque notification affiche le type de fichier réel (MP4, MP3, PDF, APK, ZIP).",
    facts: [
      { val: "8 flux", lbl: "Accélération HTTP Range" },
      { val: "File d'attente", lbl: "Limites configurables" },
      { val: "HTTP 206", lbl: "Reprise exacte après coupure" }
    ]
  },
  {
    title: "IA optionnelle, mémoire de page et extensions .xpi",
    body: "L'assistant IA consomme 0 Mo de RAM tant qu'il reste fermé. Ouvert via sa pilule ancrée, il lit le contexte de vos onglets, pilote la page avec curseur visible et frappe en direct, et se connecte à Gemini, OpenAI, Claude ou votre serveur Ollama / Google Colab. Les extensions Firefox .xpi s'installent nativement.",
    facts: [
      { val: "BYOK / Local", lbl: "Gemini, OpenAI, Colab, Ollama" },
      { val: "FR natif", lbl: "Traduction modulaire" },
      { val: ".xpi", lbl: "WebExtensionController" }
    ]
  }
];

const SIM_TABS = {
  colab: {
    url: "https://colab.research.google.com/drive/krono-training",
    title: "Session Google Colab protégée en arrière-plan",
    desc: "Upload de fichiers natif, permissions micro/caméra et maintien actif via Foreground Service Android sans écran blanc.",
    code: "[Epoch 14/20] loss=0.0412  gpu=T4  status=running\nForegroundService: WakeLock ON  •  0 coupure en 2h",
    ram: "RAM 142 Mo · 4 gelés (0 Mo)"
  },
  izy: {
    url: "https://www.youtube.com/watch?v=krono-demo",
    title: "Flux vidéo HD détecté par IzyDownloader",
    desc: "Prévisualisation directe, chunks Range 4 Mo avec rafraîchissement d'URL signée et enregistrement dans Téléchargements/Krono/.",
    code: "IzyDownloader  1080p MP4 (48.2 Mo)  8 segments actifs\nQueue: [MP4] 6.8 Mo/s  •  ETA 00:04  •  HTTP 206 OK",
    ram: "RAM 118 Mo · IDM actif"
  },
  form: {
    url: "https://nelsiuspay.com/dashboard/workspace",
    title: "Action en direct sur la page active",
    desc: "La pilule IA ancrée lit la structure DOM, positionne son curseur visible, remplit un champ ou résume les onglets ouverts.",
    code: "Contexte: 3 onglets lus  •  Sélecteur: input[name=\"email\"]\nStatut: prêt pour saisie assistée ou validation",
    ram: "RAM 104 Mo · Pilule IA active"
  }
};

function escapeHtml(value) {
  return String(value || "").replace(/[&<>"']/g, ch => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;"
  }[ch]));
}

function initMobileNav() {
  const btn = document.getElementById("menuToggle");
  const drawer = document.getElementById("mobileDrawer");
  if (!btn || !drawer) return;

  btn.addEventListener("click", () => {
    const isOpen = drawer.classList.toggle("open");
    btn.setAttribute("aria-expanded", String(isOpen));
  });

  drawer.querySelectorAll("a").forEach(link => {
    link.addEventListener("click", () => {
      drawer.classList.remove("open");
      btn.setAttribute("aria-expanded", "false");
    });
  });

  document.addEventListener("keydown", evt => {
    if (evt.key === "Escape" && drawer.classList.contains("open")) {
      drawer.classList.remove("open");
      btn.setAttribute("aria-expanded", "false");
      btn.focus();
    }
  });
}

function initWorkbench() {
  const root = document.getElementById("kronoSim");
  if (!root) return;

  const urlEl = document.getElementById("simUrl");
  const titleEl = document.getElementById("simPageTitle");
  const descEl = document.getElementById("simPageDesc");
  const codeEl = document.getElementById("simPageCode");
  const ramEl = document.getElementById("simRamBadge");
  const clockEl = document.getElementById("simClock");
  const stageEl = document.getElementById("simPageStage");
  const transcriptEl = document.getElementById("simAiTranscript");

  let activeTab = "colab";
  let activeUa = "Android";
  let seconds = 102;

  window.setInterval(() => {
    seconds += 1;
    const mins = String(Math.floor(seconds / 60)).padStart(2, "0");
    const secs = String(seconds % 60).padStart(2, "0");
    if (clockEl) clockEl.textContent = `${mins}:${secs}`;
  }, 1000);

  function renderTab(key) {
    activeTab = key;
    const tab = SIM_TABS[key] || SIM_TABS.colab;
    root.querySelectorAll(".wb-tab").forEach(btn => {
      const selected = btn.dataset.simTab === key;
      btn.classList.toggle("active", selected);
      btn.setAttribute("aria-selected", String(selected));
    });
    if (urlEl) urlEl.textContent = tab.url;
    if (titleEl) titleEl.textContent = tab.title;
    if (descEl) descEl.textContent = tab.desc;
    if (codeEl) {
      codeEl.innerHTML = `${escapeHtml(tab.code).replace(/\n/g, "<br/>")}<br/>User-Agent: ${escapeHtml(activeUa)}`;
    }
    if (ramEl) ramEl.textContent = tab.ram;
  }

  root.querySelectorAll(".wb-tab").forEach(btn => {
    btn.addEventListener("click", () => renderTab(btn.dataset.simTab));
  });

  root.querySelectorAll(".wb-ua-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      activeUa = btn.dataset.ua || "Android";
      root.querySelectorAll(".wb-ua-btn").forEach(b => {
        b.classList.toggle("active", b === btn);
      });
      renderTab(activeTab);
      if (transcriptEl) {
        transcriptEl.innerHTML = `<span class="wb-label">USER-AGENT MODIFIÉ</span>Identité de l'onglet basculée sur <strong>${escapeHtml(activeUa)}</strong>.`;
      }
    });
  });

  root.querySelectorAll(".wb-cmd").forEach(btn => {
    btn.addEventListener("click", () => {
      const cmd = btn.dataset.aiCmd;
      stageEl.classList.add("is-highlighted");
      window.setTimeout(() => stageEl.classList.remove("is-highlighted"), 420);

      if (cmd === "scroll") {
        transcriptEl.innerHTML = `<span class="wb-label">ACTION · SCROLL</span>Défilement progressif lancé sur la page active. Dire « stop » interrompt le mouvement.`;
      } else if (cmd === "fill") {
        renderTab("form");
        if (codeEl) {
          codeEl.innerHTML = `input[name="email"].value = "contact@nelsius.com"<br/>Événements DOM input/change déclenchés  •  User-Agent: ${escapeHtml(activeUa)}`;
        }
        transcriptEl.innerHTML = `<span class="wb-label">ACTION · FORMULAIRE</span>Champ email détecté et complété avec <strong>contact@nelsius.com</strong>.`;
      } else if (cmd === "find") {
        transcriptEl.innerHTML = `<span class="wb-label">ACTION · REPÉRAGE</span>Élément cible localisé dans le DOM, centré dans le viewport et mis en évidence.`;
      } else if (cmd === "summary") {
        transcriptEl.innerHTML = `<span class="wb-label">MÉMOIRE DE SESSION</span>3 onglets indexés : entraînement Colab (Epoch 14), vidéo YouTube HD prête dans IzyDownloader, espace NelsiusPay.`;
      }
    });
  });

  renderTab("colab");
}

function initArchitectureTabs() {
  const tabs = document.querySelectorAll(".arch-tab");
  const stage = document.getElementById("archStage");
  if (!tabs.length || !stage) return;

  function render(index) {
    const item = ARCH_ITEMS[index] || ARCH_ITEMS[0];
    tabs.forEach((tab, i) => {
      const active = i === index;
      tab.classList.toggle("active", active);
      tab.setAttribute("aria-selected", String(active));
    });
    stage.innerHTML = `
      <div>
        <h3>${escapeHtml(item.title)}</h3>
        <p>${escapeHtml(item.body)}</p>
      </div>
      <div class="arch-facts">
        ${item.facts.map(f => `
          <div class="arch-fact">
            <span class="arch-fact-lbl">${escapeHtml(f.lbl)}</span>
            <span class="arch-fact-val">${escapeHtml(f.val)}</span>
          </div>
        `).join("")}
      </div>
    `;
  }

  tabs.forEach((tab, i) => {
    tab.addEventListener("click", () => render(i));
  });
  render(0);
}

async function hydrateReleaseData() {
  try {
    const res = await fetch("/api/release");
    if (!res.ok) return;
    const data = await res.json();
    const version = data.version || "v1.5.4";
    const arm64Size = data.downloads?.androidArm64?.size || "~100 Mo";
    const armv7Size = data.downloads?.androidArmv7?.size || "~96 Mo";

    document.querySelectorAll("[data-release-version]").forEach(el => {
      el.textContent = version;
    });
    document.querySelectorAll("[data-arm64-size]").forEach(el => {
      el.textContent = arm64Size;
    });
    document.querySelectorAll("[data-armv7-size]").forEach(el => {
      el.textContent = armv7Size;
    });
    const notesEl = document.getElementById("releaseNotes");
    if (notesEl && data.commitMessage) {
      notesEl.textContent = data.commitMessage;
    }
  } catch {
    // Graceful static defaults kept as-is
  }
}

async function hydrateReleasesHistory() {
  const container = document.getElementById("releasesHistoryList");
  if (!container) return;

  try {
    const res = await fetch("/api/releases");
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    const data = await res.json();
    const list = Array.isArray(data.releases) ? data.releases : [];
    const countEl = document.getElementById("releaseCount");
    if (countEl) countEl.textContent = `${list.length} version(s) publiée(s)`;

    if (!list.length) {
      container.innerHTML = `<p style="color:var(--ink-secondary);padding:24px 0;">Aucune version publiée trouvée pour le moment.</p>`;
      return;
    }

    container.innerHTML = list.map(rel => {
      const dateStr = rel.publishedAt
        ? new Date(rel.publishedAt).toLocaleDateString("fr-FR", {
            year: "numeric",
            month: "long",
            day: "numeric"
          })
        : "";
      const arm64Btn = rel.arm64Url
        ? `<a href="${escapeHtml(rel.arm64Url)}" class="btn btn-amber btn-sm">ARM64 (${escapeHtml(rel.arm64Size)})</a>`
        : "";
      const armv7Btn = rel.armv7Url
        ? `<a href="${escapeHtml(rel.armv7Url)}" class="btn btn-outline btn-sm">ARMv7 (${escapeHtml(rel.armv7Size)})</a>`
        : "";
      const ghBtn = rel.htmlUrl
        ? `<a href="${escapeHtml(rel.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-outline btn-sm">GitHub</a>`
        : "";
      return `
        <article class="release-row">
          <div>
            <div class="release-tag">
              <span>${escapeHtml(rel.tag)}</span>
              ${rel.isLatest ? '<span class="badge-latest">DERNIÈRE</span>' : ""}
            </div>
            <div class="release-date">${escapeHtml(dateStr)}</div>
          </div>
          <div>
            <h3 class="release-title">${escapeHtml(rel.name)}</h3>
            <p class="release-notes">${escapeHtml(rel.notes || "Build officiel signé par GitHub Actions (Nelsius Studio).")}</p>
          </div>
          <div class="release-actions">
            ${arm64Btn}${armv7Btn}${ghBtn}
          </div>
        </article>
      `;
    }).join("");
  } catch {
    container.innerHTML = `<p style="color:var(--ink-secondary);padding:24px 0;">Impossible de charger l'historique en direct. <a href="https://github.com/nelson-siebi/krono-browser/releases" class="text-link">Voir les releases sur GitHub</a>.</p>`;
  }
}

document.addEventListener("DOMContentLoaded", () => {
  initMobileNav();
  initWorkbench();
  initArchitectureTabs();
  hydrateReleaseData();
  hydrateReleasesHistory();
});
