const CHAPTERS = [
  {
    title: "Vos tâches longues continuent, même écran éteint.",
    body: "Sur les navigateurs classiques, quitter une page coupe votre session Google Colab, votre export cloud ou votre téléchargement. Krono épingle les onglets critiques via un service Android dédié, récupère automatiquement les processus tués (zéro écran blanc) et gèle les onglets inactifs à 0 Mo de RAM.",
    facts: [
      { val: "0 Mo", lbl: "RAM par onglet gelé" },
      { val: "GeckoView", lbl: "Moteur Firefox natif" },
      { val: "Auto", lbl: "Récupération anti-écran blanc" }
    ]
  },
  {
    title: "IzyDownloader intégré : prévisualisez et téléchargez en HD.",
    body: "Dès que vous ouvrez une vidéo sur YouTube, TikTok, Instagram, Facebook ou X, Krono la détecte automatiquement. Prévisualisez la vidéo, choisissez MP4 1080p/4K ou Audio MP3, et retrouvez vos fichiers avec leurs vraies vignettes vidéo prêtes à lire ou partager.",
    facts: [
      { val: "MP4 / MP3", lbl: "Vidéo HD & Audio" },
      { val: "Auto", lbl: "Détection en navigation" },
      { val: "Vignettes", lbl: "Aperçu & lecture directe" }
    ]
  },
  {
    title: "Téléchargeur IDM multi-segments avec icônes par type de fichier.",
    body: "Vos fichiers lourds sont découpés jusqu'à 8 flux HTTP Range parallèles avec barre de progression, temps restant (ETA) et badge visuel selon le type de fichier (MP4, MP3, PDF, APK, ZIP) directement dans la barre de notification Android.",
    facts: [
      { val: "8 flux", lbl: "Accélération HTTP Range" },
      { val: "Badges", lbl: "Icône par type de fichier" },
      { val: "100%", lbl: "Reprise après coupure" }
    ]
  },
  {
    title: "Bulle IA Vocale temps réel, Colab & Extensions Firefox (.xpi).",
    body: "Parlez directement à la boule IA flottante pour scroller progressivement, remplir un formulaire, valider un bouton ou interroger Gemini, OpenAI, Claude ou votre serveur Google Colab / Ollama. Ajoutez des extensions .xpi et gérez la confidentialité par site.",
    facts: [
      { val: "Voix + JS", lbl: "Actions live sur la page" },
      { val: "Colab / BYOK", lbl: "N'importe quelle IA" },
      { val: ".xpi", lbl: "Extensions Firefox natives" }
    ]
  }
];

const SIM_TABS = {
  colab: {
    url: "https://colab.research.google.com/drive/krono-training-v1",
    title: "Session Google Colab protégée en arrière-plan",
    desc: "Upload de fichiers natif (<input type=\"file\">), permissions micro/caméra et récupération anti-écran blanc.",
    code: "[Epoch 14/20] loss=0.0412 • GPU T4 connecté\nKrono Service: CPU WakeLock ON • 0 coupure en 2h",
    ram: "RAM 142 Mo • 4 onglets gelés (0 Mo)"
  },
  izy: {
    url: "https://www.youtube.com/watch?v=krono-demo-4k",
    title: "Vidéo HD détectée par IzyDownloader",
    desc: "Prévisualisation instantanée avant téléchargement, choix 1080p / MP3 et export automatique dans Téléchargements/Krono/.",
    code: "IzyDownloader • 1080p MP4 (48.2 Mo) • 8 segments actifs\nNotification: Badge [MP4] • 6.8 Mo/s • ~4s restantes",
    ram: "RAM 118 Mo • Téléchargement IDM actif"
  },
  form: {
    url: "https://nelsiuspay.com/dashboard/workspace",
    title: "Formulaire piloté à la voix par Krono IA",
    desc: "Dites « remplis email avec contact@nelsius.com » puis « valide » — la bulle IA exécute l'action en direct sur le DOM.",
    code: "Champ détecté: input[name=\"email\"]\nStatut: Prêt pour saisie vocale ou validation IA",
    ram: "RAM 104 Mo • Bulle IA Vocale active"
  }
};

function initMobileNav() {
  const btn = document.getElementById("menuToggle");
  const drawer = document.getElementById("mobileDrawer");
  if (!btn || !drawer) return;
  btn.addEventListener("click", () => {
    const open = drawer.classList.toggle("open");
    btn.setAttribute("aria-expanded", String(open));
  });
  drawer.querySelectorAll("a").forEach(a => {
    a.addEventListener("click", () => {
      drawer.classList.remove("open");
      btn.setAttribute("aria-expanded", "false");
    });
  });
}

function initScrollReveal() {
  const els = document.querySelectorAll(".reveal");
  if (!els.length || !("IntersectionObserver" in window)) {
    els.forEach(el => el.classList.add("visible"));
    return;
  }
  const obs = new IntersectionObserver(
    entries => {
      entries.forEach(entry => {
        if (entry.isIntersecting) {
          entry.target.classList.add("visible");
          obs.unobserve(entry.target);
        }
      });
    },
    { threshold: 0.12 }
  );
  els.forEach(el => obs.observe(el));
}

function initKronoSimulator() {
  const sim = document.getElementById("kronoSim");
  if (!sim) return;

  const urlEl = document.getElementById("simUrl");
  const titleEl = document.getElementById("simPageTitle");
  const descEl = document.getElementById("simPageDesc");
  const codeEl = document.getElementById("simPageCode");
  const ramEl = document.getElementById("simRamBadge");
  const clockEl = document.getElementById("simClock");
  const pageStage = document.getElementById("simPageStage");
  const transcriptEl = document.getElementById("simAiTranscript");

  let currentTab = "colab";
  let currentUa = "Android";
  let seconds = 102;

  setInterval(() => {
    seconds += 1;
    const m = String(Math.floor(seconds / 60)).padStart(2, "0");
    const s = String(seconds % 60).padStart(2, "0");
    if (clockEl) clockEl.textContent = `${m}:${s}`;
  }, 1000);

  function renderTab(key) {
    currentTab = key;
    const t = SIM_TABS[key] || SIM_TABS.colab;
    sim.querySelectorAll(".sim-tab").forEach(b => b.classList.toggle("active", b.dataset.simTab === key));
    if (urlEl) urlEl.textContent = t.url;
    if (titleEl) titleEl.textContent = t.title;
    if (descEl) descEl.textContent = t.desc;
    if (codeEl) codeEl.innerHTML = escapeHtml(t.code).replace(/\n/g, "<br/>") + `<br/>User-Agent actif: ${escapeHtml(currentUa)}`;
    if (ramEl) ramEl.textContent = t.ram;
  }

  sim.querySelectorAll(".sim-tab").forEach(btn => {
    btn.addEventListener("click", () => renderTab(btn.dataset.simTab));
  });

  sim.querySelectorAll(".sim-ua-btn").forEach(btn => {
    btn.addEventListener("click", () => {
      currentUa = btn.dataset.ua || "Android";
      sim.querySelectorAll(".sim-ua-btn").forEach(b => b.classList.toggle("active", b === btn));
      renderTab(currentTab);
      if (transcriptEl) {
        transcriptEl.innerHTML = `<span>USER-AGENT MIS À JOUR</span>Identité de l'onglet basculée sur <strong>${escapeHtml(currentUa)}</strong> — page rechargée instantanément.`;
      }
    });
  });

  sim.querySelectorAll(".ai-cmd-chip").forEach(chip => {
    chip.addEventListener("click", () => {
      const cmd = chip.dataset.aiCmd;
      pageStage.classList.remove("scrolling");
      void pageStage.offsetWidth;
      if (cmd === "scroll") {
        pageStage.classList.add("scrolling");
        transcriptEl.innerHTML = `<span>KRONO IA • ACTION EXÉCUTÉE</span>« Scroll progressivement » → Défilement fluide activé sur la page active. Dites « stop » pour arrêter.`;
      } else if (cmd === "fill") {
        renderTab("form");
        codeEl.innerHTML = `input[name="email"].value = "contact@nelsius.com" ✓<br/>Événements DOM input/change déclenchés • Prêt à valider`;
        transcriptEl.innerHTML = `<span>KRONO IA • FORMULAIRE REMPLI</span>« Remplis email » → Champ détecté et rempli automatiquement avec <strong>contact@nelsius.com</strong>.`;
      } else if (cmd === "find") {
        pageStage.classList.add("scrolling");
        transcriptEl.innerHTML = `<span>KRONO IA • RECHERCHE PAGE</span>« Où est le bouton ? » → Élément localisé, centré à l'écran et mis en surbrillance.`;
      } else if (cmd === "summary") {
        transcriptEl.innerHTML = `<span>KRONO IA • LECTURE VOCALE</span>Vous avez 3 onglets actifs : votre entraînement GPU Colab (Epoch 14), une vidéo YouTube HD prête dans IzyDownloader, et NelsiusPay.`;
      }
    });
  });

  renderTab("colab");
}

function initChapters() {
  const tabs = document.querySelectorAll(".chapter-tab");
  const stage = document.getElementById("chapterStage");
  if (!tabs.length || !stage) return;

  function render(idx) {
    const ch = CHAPTERS[idx] || CHAPTERS[0];
    tabs.forEach((t, i) => t.classList.toggle("active", i === idx));
    stage.innerHTML = `
      <div>
        <h3>${ch.title}</h3>
        <p>${ch.body}</p>
      </div>
      <div class="chapter-facts">
        ${ch.facts.map(f => `<div><div class="fact-val">${f.val}</div><div class="fact-lbl">${f.lbl}</div></div>`).join("")}
      </div>
    `;
  }

  tabs.forEach((tab, i) => tab.addEventListener("click", () => render(i)));
  render(0);
}

async function hydrateReleaseData() {
  try {
    const res = await fetch("/api/release");
    if (!res.ok) return;
    const data = await res.json();
    const version = data.version || "v1.0.0";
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
    // Keep graceful defaults
  }
}

function escapeHtml(s) {
  return String(s || "").replace(/[&<>"']/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}

async function hydrateReleasesHistory() {
  const container = document.getElementById("releasesHistoryList");
  if (!container) return;

  try {
    const res = await fetch("/api/releases");
    if (!res.ok) throw new Error("HTTP " + res.status);
    const data = await res.json();
    const list = Array.isArray(data.releases) ? data.releases : [];
    const countEl = document.getElementById("releaseCount");
    if (countEl) countEl.textContent = `${list.length} version(s) publiée(s)`;

    if (!list.length) {
      container.innerHTML = `<p style="color:var(--ink-muted);padding:24px 0;">Aucune version publiée trouvée pour le moment.</p>`;
      return;
    }

    container.innerHTML = list.map(rel => {
      const dateStr = rel.publishedAt
        ? new Date(rel.publishedAt).toLocaleDateString("fr-FR", { year: "numeric", month: "long", day: "numeric" })
        : "";
      const arm64Btn = rel.arm64Url
        ? `<a href="${escapeHtml(rel.arm64Url)}" class="btn btn-brand btn-sm">APK ARM64 (${escapeHtml(rel.arm64Size)})</a>`
        : "";
      const armv7Btn = rel.armv7Url
        ? `<a href="${escapeHtml(rel.armv7Url)}" class="btn btn-ghost btn-sm">ARMv7 (${escapeHtml(rel.armv7Size)})</a>`
        : "";
      const ghBtn = rel.htmlUrl
        ? `<a href="${escapeHtml(rel.htmlUrl)}" target="_blank" rel="noopener" class="btn btn-ghost btn-sm">GitHub</a>`
        : "";
      return `
        <div class="release-row">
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
        </div>
      `;
    }).join("");
  } catch {
    container.innerHTML = `<p style="color:var(--ink-muted);padding:24px 0;">Impossible de charger l'historique en direct. <a href="https://github.com/nelson-siebi/krono-browser/releases" style="color:var(--sky);text-decoration:underline;">Voir les releases sur GitHub →</a></p>`;
  }
}

document.addEventListener("DOMContentLoaded", () => {
  initMobileNav();
  initScrollReveal();
  initKronoSimulator();
  initChapters();
  hydrateReleaseData();
  hydrateReleasesHistory();
});
