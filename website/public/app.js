const CHAPTERS = [
  {
    title: "Vos tâches longues continuent, même écran éteint.",
    body: "Sur les navigateurs classiques, quitter une page tue votre session Google Colab, votre export cloud ou votre téléchargement. Krono épingle les onglets critiques via un service Android dédié tout en gelant les onglets inactifs à 0 Mo de RAM.",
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
      { val: "Aperçu", lbl: "Vignettes & lecture directe" }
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
    title: "Conçu pour tous, puissant quand vous en avez besoin.",
    body: "Un accueil épuré avec une seule barre de recherche Google, vos favoris épinglés (dont NelsiusPay), un menu clair et des mises à jour directes dans l'application. Les outils avancés (écran partagé, extensions Firefox .xpi, assistant IA) restent discrètement rangés dans le menu.",
    facts: [
      { val: "In-App", lbl: "Mises à jour sans conflit" },
      { val: ".xpi", lbl: "Extensions Firefox" },
      { val: "Clair / Sombre", lbl: "Thème adaptatif" }
    ]
  }
];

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
    const version = data.version || "v0.6.0";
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
    // Keep graceful server defaults
  }
}

document.addEventListener("DOMContentLoaded", () => {
  initChapters();
  hydrateReleaseData();
});
