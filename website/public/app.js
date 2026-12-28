const CHAPTERS = [
  {
    title: "Vos tâches longues continuent, même écran éteint.",
    body: "Sur les navigateurs classiques, quitter une page coupe votre session Google Colab, votre export cloud ou votre téléchargement. Krono épingle les onglets critiques via un service Android dédié tout en gelant les onglets inactifs à 0 Mo de RAM.",
    facts: [
      { val: "0 Mo", lbl: "RAM par onglet gelé" },
      { val: "GeckoView", lbl: "Moteur Firefox natif" },
      { val: "1 tap", lbl: "Épinglage Tâche Longue" }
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
    title: "Téléchargeur IDM multi-segments avec temps restant en direct.",
    body: "Vos fichiers lourds sont découpés jusqu'à 8 flux HTTP Range parallèles avec barre de progression et temps restant (ETA) dans la barre de notification Android. Même si vous fermez le navigateur ou perdez le réseau, la reprise repart exactement au même octet.",
    facts: [
      { val: "8 flux", lbl: "Accélération HTTP Range" },
      { val: "ETA live", lbl: "Barre de notification" },
      { val: "100%", lbl: "Reprise après coupure" }
    ]
  },
  {
    title: "IA Universelle (y compris Colab) & Extensions Firefox (.xpi).",
    body: "Connectez Gemini, OpenAI, Claude ou votre propre modèle hébergé sur Google Colab / Ollama, avec accès optionnel à vos sessions ouvertes. Ajoutez des extensions Firefox (.xpi) sans rien coder en dur et gérez la confidentialité site par site.",
    facts: [
      { val: "Colab / BYOK", lbl: "N'importe quelle IA" },
      { val: ".xpi", lbl: "Extensions Firefox natives" },
      { val: "Par site", lbl: "Effacement cookies & cache" }
    ]
  }
];

function initMobileNav() {
  const btn = document.getElementById("menuToggle");
  const drawer = document.getElementById("mobileDrawer");
  if (!btn || !drawer) return;
  btn.addEventListener("click", () => {
    const open = drawer.classList.toggle("open");
    btn.setAttribute("aria-expanded", String(open));
  });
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
    const version = data.version || "v0.7.0";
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
    container.innerHTML = `<p style="color:var(--ink-muted);padding:24px 0;">Impossible de charger l'historique en direct. <a href="https://github.com/nelson-siebi/krono-browser/releases" style="color:var(--cyan);text-decoration:underline;">Voir les releases sur GitHub →</a></p>`;
  }
}

document.addEventListener("DOMContentLoaded", () => {
  initMobileNav();
  initChapters();
  hydrateReleaseData();
  hydrateReleasesHistory();
});
