(() => {
  // 1. Theme Toggle
  const themeBtn = document.getElementById("themeToggle");
  if (localStorage.getItem("krono_web_theme") === "light") {
    document.body.classList.add("light");
  }
  themeBtn?.addEventListener("click", () => {
    const isLight = document.body.classList.toggle("light");
    localStorage.setItem("krono_web_theme", isLight ? "light" : "dark");
  });

  // 2. Live Interactive Phone Showcase
  const SCREENS = ["home", "tabs", "split", "tools"];
  let activeIndex = 0;
  let elapsedSec = 6138; // 01:42:18

  const phoneScreen = document.getElementById("phoneScreen");
  const dockUrl = document.getElementById("dockUrl");
  const screenButtons = document.querySelectorAll(".screen-tab");

  function fmtChrono(totalSec) {
    const h = Math.floor(totalSec / 3600);
    const m = Math.floor((totalSec % 3600) / 60);
    const s = totalSec % 60;
    return `${String(h).padStart(2, "0")}:${String(m).padStart(2, "0")}:${String(s).padStart(2, "0")}`;
  }

  function renderScreen(name) {
    if (!phoneScreen) return;
    if (name === "home") {
      dockUrl.textContent = "Rechercher ou URL…";
      phoneScreen.innerHTML = `
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
          <div style="display:flex;align-items:center;gap:8px;font-weight:700;font-size:17px;">
            <img src="/assets/krono-logo.png" alt="" width="28" height="28" style="border-radius:8px;" />
            Krono
          </div>
          <span class="m-badge" style="background:var(--emerald-soft);color:var(--emerald);">92 Mo • 4 gelés</span>
        </div>
        <div class="m-now">
          <div style="width:32px;height:32px;border-radius:10px;background:var(--amber-soft);color:var(--amber);display:flex;align-items:center;justify-content:center;font-weight:800;">⚡</div>
          <div style="flex:1;min-width:0;">
            <div style="font-size:12px;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">train_llm.ipynb — Colab</div>
            <div style="font-size:10.5px;color:var(--ink-2);">Tâche longue active • Mode PC</div>
          </div>
          <span class="m-badge" id="nowChrono" style="background:var(--amber-soft);color:var(--amber);">${fmtChrono(elapsedSec)}</span>
        </div>
        <div class="m-dials">
          <div class="m-dial"><div class="m-sq" style="background:linear-gradient(135deg,#F9AB00,#E37400);">CO</div>Colab PC</div>
          <div class="m-dial"><div class="m-sq" style="background:#24292F;">GH</div>GitHub</div>
          <div class="m-dial"><div class="m-sq" style="background:#E11D48;">▶</div>YouTube</div>
          <div class="m-dial"><div class="m-sq" style="background:#10A37F;">AI</div>Krono IA</div>
        </div>
        <div class="m-card">
          <div style="display:flex;justify-content:space-between;font-size:11.5px;font-weight:700;">
            <span>IDM • 8 segments</span>
            <span class="mono" style="color:var(--emerald);">6.4 Mo/s • 68%</span>
          </div>
          <div style="font-size:11px;color:var(--ink-2);margin-top:3px;">dataset-vision-v4.tar.zst</div>
          <div class="m-segs">
            <span><i style="width:100%"></i></span><span><i style="width:100%"></i></span>
            <span><i style="width:86%"></i></span><span><i style="width:74%"></i></span>
            <span><i style="width:62%;background:var(--amber)"></i></span><span><i style="width:52%"></i></span>
            <span><i style="width:41%"></i></span><span><i style="width:30%"></i></span>
          </div>
        </div>`;
    } else if (name === "tabs") {
      dockUrl.textContent = "6 onglets • 92 Mo RAM";
      phoneScreen.innerHTML = `
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px;">
          <strong style="font-size:17px;">Onglets</strong>
          <span class="m-badge" style="background:var(--ice-soft);color:var(--ice);">❄ Geler autres</span>
        </div>
        <div class="m-grid2">
          <div class="m-tab-card pin">
            <div style="font-size:11.5px;font-weight:700;">train_llm.ipynb</div>
            <div style="font-size:10px;color:var(--ink-2);">colab.research.google.com</div>
            <span class="m-badge" style="background:var(--amber-soft);color:var(--amber);">⚡ PC • Actif</span>
          </div>
          <div class="m-tab-card pin">
            <div style="font-size:11.5px;font-weight:700;">Heartbeat PoC</div>
            <div style="font-size:10px;color:var(--ink-2);">192.168.1.42:8765</div>
            <span class="m-badge" style="background:var(--amber-soft);color:var(--amber);">⚡ Actif</span>
          </div>
          <div class="m-tab-card">
            <div style="font-size:11.5px;font-weight:700;">krono-browser</div>
            <div style="font-size:10px;color:var(--ink-2);">github.com</div>
            <span class="m-badge" style="background:var(--emerald-soft);color:var(--emerald);">En RAM</span>
          </div>
          <div class="m-tab-card" style="opacity:0.7;">
            <div style="font-size:11.5px;font-weight:700;">GeckoView API</div>
            <div style="font-size:10px;color:var(--ink-2);">mozilla.github.io</div>
            <span class="m-badge" style="background:var(--ice-soft);color:var(--ice);">❄ 0 Mo</span>
          </div>
        </div>`;
    } else if (name === "split") {
      dockUrl.textContent = "[H] colab.research.google.com";
      phoneScreen.innerHTML = `
        <div class="m-split-pane" style="border-color:rgba(255,159,46,0.65);">
          <div style="display:flex;justify-content:space-between;font-size:10.5px;font-family:var(--mono);color:var(--amber);">
            <span>● HAUT • colab.research.google.com</span><span>⚡</span>
          </div>
          <div class="mono" style="font-size:10.5px;color:var(--ink-2);line-height:1.6;">
            GPU T4 Connected<br/>
            Epoch 18/50 — loss: 0.1842<br/>
            Heartbeat OK (Δt = 3.0s)
          </div>
          <span class="m-badge" style="background:var(--amber-soft);color:var(--amber);">Mode PC actif</span>
        </div>
        <div class="m-split-handle"><span></span></div>
        <div class="m-split-pane">
          <div style="font-size:10.5px;font-family:var(--mono);color:var(--ink-2);">○ BAS • docs.pytorch.org</div>
          <div style="font-size:11.5px;color:var(--ink-2);line-height:1.5;">
            Documentation PyTorch ouverte simultanément pendant que votre notebook tourne au-dessus.
          </div>
          <span class="m-badge" style="background:var(--emerald-soft);color:var(--emerald);">Session live</span>
        </div>`;
    } else {
      dockUrl.textContent = "colab.research.google.com";
      phoneScreen.innerHTML = `
        <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:12px;">
          <div>
            <div style="font-weight:700;font-size:15px;">Outils Krono</div>
            <div class="mono" style="font-size:10.5px;color:var(--ink-2);">RAM 92 Mo • Bat 88%</div>
          </div>
          <span class="m-badge" style="background:var(--amber-soft);color:var(--amber);">✦ Krono IA</span>
        </div>
        <div class="m-tiles">
          <div class="m-tile on">⚡ Tâche Longue</div>
          <div class="m-tile on">⧉ Écran partagé</div>
          <div class="m-tile on">🖥 Mode PC</div>
          <div class="m-tile">↓ IDM (8 seg)</div>
          <div class="m-tile">🧩 uBlock .xpi</div>
          <div class="m-tile">☀ Clair/Sombre</div>
        </div>
        <div class="m-card">
          <div style="font-size:12px;font-weight:700;margin-bottom:4px;">Extensions installées</div>
          <div style="font-size:11px;color:var(--emerald);">● uBlock Origin v1.61 — Actif</div>
          <div style="font-size:11px;color:var(--emerald);margin-top:2px;">● Dark Reader v4.9 — Actif</div>
        </div>`;
    }
  }

  screenButtons.forEach((btn, idx) => {
    btn.addEventListener("click", () => {
      activeIndex = idx;
      screenButtons.forEach((b) => {
        b.classList.remove("active");
        b.setAttribute("aria-selected", "false");
      });
      btn.classList.add("active");
      btn.setAttribute("aria-selected", "true");
      renderScreen(btn.dataset.screen);
    });
  });

  document.getElementById("cycleScreenBtn")?.addEventListener("click", () => {
    activeIndex = (activeIndex + 1) % SCREENS.length;
    screenButtons[activeIndex]?.click();
  });

  renderScreen("home");
  setInterval(() => {
    elapsedSec += 1;
    const chronoEl = document.getElementById("nowChrono");
    if (chronoEl) chronoEl.textContent = fmtChrono(elapsedSec);
  }, 1000);

  // 3. Download Platform Tabs
  const platTabs = document.querySelectorAll(".plat-tab");
  platTabs.forEach((tab) => {
    tab.addEventListener("click", () => {
      platTabs.forEach((t) => t.classList.remove("active"));
      tab.classList.add("active");
      const target = tab.dataset.platform;
      document.querySelectorAll(".platform-panel").forEach((p) => {
        p.classList.toggle("hidden", p.id !== `panel-${target}`);
      });
    });
  });

  // 4. Live GitHub Releases / Actions Sync
  async function syncRelease() {
    try {
      const res = await fetch("/api/release");
      if (!res.ok) return;
      const data = await res.json();

      const heroVer = document.getElementById("heroVersion");
      const badgeVer = document.getElementById("releaseVersionText");
      const commitInfo = document.getElementById("releaseCommitInfo");
      const ciLink = document.getElementById("ciStatusLink");

      if (heroVer) heroVer.textContent = data.version;
      if (badgeVer) {
        badgeVer.textContent =
          data.source === "github-release"
            ? `Release ${data.version}`
            : `Build CI ${data.version}`;
      }

      if (data.downloads) {
        const setLink = (id, sizeId, item, directText) => {
          const el = document.getElementById(id);
          const sz = document.getElementById(sizeId);
          if (el && item?.url) {
            el.href = item.url;
            if (item.direct) {
              el.removeAttribute("target");
              el.setAttribute("download", "");
              const cta = el.querySelector(".dl-cta");
              if (cta && directText) cta.textContent = directText;
            }
          }
          if (sz && item?.size) sz.textContent = item.size;
        };
        setLink("dlArm64", "sizeArm64", data.downloads.androidArm64, "Téléchargement direct (.apk) ↓");
        setLink("dlArmv7", "sizeArmv7", data.downloads.androidArmv7, "Téléchargement direct (.apk) ↓");
        setLink("dlWindows", "sizeWindows", data.downloads.windows, "Téléchargement direct Windows ↓");
        setLink("dlLinux", "sizeLinux", data.downloads.linux, "Téléchargement direct Linux ↓");
      }

      if (commitInfo && data.commitSha) {
        const dateStr = new Date(data.publishedAt).toLocaleDateString("fr-FR", {
          day: "2-digit",
          month: "short",
          year: "numeric",
        });
        commitInfo.textContent = `Commit ${data.commitSha} • ${dateStr}${data.commitMessage ? ` — ${data.commitMessage.slice(0, 60)}` : ""}`;
      }
      if (ciLink && data.ciRunUrl) {
        ciLink.href = data.ciRunUrl;
      }
    } catch {
      // Keep fallback GitHub links intact
    }
  }

  syncRelease();
})();
