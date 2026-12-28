import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PUBLIC_DIR = path.join(__dirname, "public");
const PORT = Number(process.env.PORT || 8080);
const HOST = process.env.K_SERVICE ? "0.0.0.0" : "127.0.0.1";
const GITHUB_REPO = "nelson-siebi/krono-browser";

const MIME_TYPES = {
  ".html": "text/html; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".json": "application/json; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".jpeg": "image/jpeg",
  ".webp": "image/webp",
  ".svg": "image/svg+xml",
  ".ico": "image/x-icon",
  ".xml": "application/xml; charset=utf-8",
  ".txt": "text/plain; charset=utf-8",
};

let cachedRelease = null;
let cachedAtMs = 0;
const CACHE_TTL_MS = 5 * 60 * 1000;

async function fetchGitHubJson(apiPath) {
  const res = await fetch(`https://api.github.com${apiPath}`, {
    headers: {
      Accept: "application/vnd.github+json",
      "User-Agent": "Krono-Browser-Website/1.0",
    },
    signal: AbortSignal.timeout(6000),
  });
  if (!res.ok) return null;
  return res.json();
}

async function getLiveReleaseInfo() {
  const now = Date.now();
  if (cachedRelease && now - cachedAtMs < CACHE_TTL_MS) {
    return cachedRelease;
  }

  const repoUrl = `https://github.com/${GITHUB_REPO}`;
  const actionsUrl = `${repoUrl}/actions`;
  const releasesUrl = `${repoUrl}/releases`;

  const fallback = {
    source: "github-actions",
    version: "v0.1.0-alpha",
    tagName: "main",
    publishedAt: new Date().toISOString(),
    commitSha: null,
    commitMessage: null,
    ciRunUrl: actionsUrl,
    releasePageUrl: releasesUrl,
    repoUrl,
    downloads: {
      androidArm64: { label: "Android ARM64 (Recommandé)", size: "~100 Mo", url: actionsUrl, direct: false },
      androidArmv7: { label: "Android 32-bit (ARMv7)", size: "~96 Mo", url: actionsUrl, direct: false },
      windows: { label: "Windows (.exe / .msi)", size: "Tauri v2", url: `${repoUrl}/actions/workflows/desktop-release.yml`, direct: false },
      linux: { label: "Linux (.AppImage / .deb)", size: "Tauri v2", url: `${repoUrl}/actions/workflows/desktop-release.yml`, direct: false },
    },
  };

  try {
    const [latestRelease, runsData, mainCommit] = await Promise.all([
      fetchGitHubJson(`/repos/${GITHUB_REPO}/releases/latest`),
      fetchGitHubJson(`/repos/${GITHUB_REPO}/actions/runs?status=success&per_page=5`),
      fetchGitHubJson(`/repos/${GITHUB_REPO}/commits/main`),
    ]);

    const latestRun = runsData?.workflow_runs?.[0] || null;
    const shaShort = mainCommit?.sha ? mainCommit.sha.slice(0, 7) : null;
    const commitMsg = mainCommit?.commit?.message?.split("\n")[0] || null;
    const commitDate = mainCommit?.commit?.author?.date || latestRun?.updated_at || fallback.publishedAt;

    if (latestRelease && latestRelease.tag_name) {
      const assets = Array.isArray(latestRelease.assets) ? latestRelease.assets : [];
      const findAsset = (matcher) => assets.find((a) => matcher((a.name || "").toLowerCase()));

      const arm64 = findAsset((n) => n.endsWith(".apk") && n.includes("arm64"));
      const armv7 = findAsset((n) => n.endsWith(".apk") && (n.includes("armeabi") || n.includes("armv7")));
      const anyApk = findAsset((n) => n.endsWith(".apk"));
      const win = findAsset((n) => n.endsWith(".exe") || n.endsWith(".msi"));
      const lin = findAsset((n) => n.endsWith(".appimage") || n.endsWith(".deb"));

      const fmtSize = (bytes, def) => (bytes ? `${(bytes / (1024 * 1024)).toFixed(1)} Mo` : def);

      cachedRelease = {
        source: "github-release",
        version: latestRelease.tag_name,
        tagName: latestRelease.tag_name,
        publishedAt: latestRelease.published_at || commitDate,
        commitSha: shaShort,
        commitMessage: latestRelease.name || commitMsg,
        ciRunUrl: latestRun?.html_url || actionsUrl,
        releasePageUrl: latestRelease.html_url || releasesUrl,
        repoUrl,
        downloads: {
          androidArm64: {
            label: "Android ARM64 (Recommandé)",
            size: fmtSize((arm64 || anyApk)?.size, "~100 Mo"),
            url: (arm64 || anyApk)?.browser_download_url || latestRun?.html_url || actionsUrl,
            direct: Boolean(arm64 || anyApk),
          },
          androidArmv7: {
            label: "Android 32-bit (ARMv7)",
            size: fmtSize(armv7?.size, "~96 Mo"),
            url: armv7?.browser_download_url || latestRun?.html_url || actionsUrl,
            direct: Boolean(armv7),
          },
          windows: {
            label: "Windows (.exe / .msi)",
            size: fmtSize(win?.size, "Tauri v2"),
            url: win?.browser_download_url || `${repoUrl}/actions/workflows/desktop-release.yml`,
            direct: Boolean(win),
          },
          linux: {
            label: "Linux (.AppImage / .deb)",
            size: fmtSize(lin?.size, "Tauri v2"),
            url: lin?.browser_download_url || `${repoUrl}/actions/workflows/desktop-release.yml`,
            direct: Boolean(lin),
          },
        },
      };
    } else {
      const targetRunUrl = latestRun?.html_url || actionsUrl;
      cachedRelease = {
        ...fallback,
        version: shaShort ? `v0.1.0 (${shaShort})` : fallback.version,
        publishedAt: commitDate,
        commitSha: shaShort,
        commitMessage: commitMsg,
        ciRunUrl: targetRunUrl,
        downloads: {
          androidArm64: { ...fallback.downloads.androidArm64, url: targetRunUrl },
          androidArmv7: { ...fallback.downloads.androidArmv7, url: targetRunUrl },
          windows: fallback.downloads.windows,
          linux: fallback.downloads.linux,
        },
      };
    }

    cachedAtMs = now;
    return cachedRelease;
  } catch {
    return cachedRelease || fallback;
  }
}

function getBaseUrl(req) {
  const proto = req.headers["x-forwarded-proto"] || "http";
  const host = req.headers.host || `localhost:${PORT}`;
  return `${proto}://${host}`;
}

const server = http.createServer(async (req, res) => {
  const reqUrl = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
  const pathname = reqUrl.pathname;

  if (pathname === "/api/release") {
    const info = await getLiveReleaseInfo();
    res.writeHead(200, {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "public, max-age=60",
    });
    res.end(JSON.stringify(info));
    return;
  }

  if (pathname.startsWith("/download/")) {
    const key = pathname.replace("/download/", "");
    const info = await getLiveReleaseInfo();
    const map = {
      "android-arm64": info.downloads?.androidArm64,
      "android-armv7": info.downloads?.androidArmv7,
      windows: info.downloads?.windows,
      linux: info.downloads?.linux,
    };
    const item = map[key];
    if (item?.url) {
      res.writeHead(302, {
        Location: item.url,
        "Cache-Control": "no-store",
      });
      res.end();
      return;
    }
  }

  if (pathname === "/robots.txt") {
    const base = getBaseUrl(req);
    res.writeHead(200, { "Content-Type": "text/plain; charset=utf-8" });
    res.end(`User-agent: *\nAllow: /\nSitemap: ${base}/sitemap.xml\n`);
    return;
  }

  if (pathname === "/sitemap.xml") {
    const base = getBaseUrl(req);
    const today = new Date().toISOString().split("T")[0];
    res.writeHead(200, { "Content-Type": "application/xml; charset=utf-8" });
    res.end(`<?xml version="1.0" encoding="UTF-8"?>
<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
  <url>
    <loc>${base}/</loc>
    <lastmod>${today}</lastmod>
    <changefreq>weekly</changefreq>
    <priority>1.0</priority>
  </url>
  <url>
    <loc>${base}/telecharger</loc>
    <lastmod>${today}</lastmod>
    <changefreq>weekly</changefreq>
    <priority>0.9</priority>
  </url>
  <url>
    <loc>${base}/studio</loc>
    <lastmod>${today}</lastmod>
    <changefreq>monthly</changefreq>
    <priority>0.8</priority>
  </url>
</urlset>`);
    return;
  }

  const pageRoutes = {
    "/": "/index.html",
    "/telecharger": "/telecharger.html",
    "/studio": "/studio.html",
  };
  const mappedPath = pageRoutes[pathname] || pathname;
  const safePath = path.normalize(mappedPath).replace(/^(\.\.[/\\])+/, "");
  const fullPath = path.join(PUBLIC_DIR, safePath);

  if (!fullPath.startsWith(PUBLIC_DIR) || !fs.existsSync(fullPath) || fs.statSync(fullPath).isDirectory()) {
    const fallbackHtml = path.join(PUBLIC_DIR, "index.html");
    res.writeHead(200, { "Content-Type": "text/html; charset=utf-8" });
    fs.createReadStream(fallbackHtml).pipe(res);
    return;
  }

  const ext = path.extname(fullPath).toLowerCase();
  const mime = MIME_TYPES[ext] || "application/octet-stream";
  const cacheControl = ext === ".html" ? "no-cache" : "public, max-age=86400";
  res.writeHead(200, {
    "Content-Type": mime,
    "Cache-Control": cacheControl,
    "X-Content-Type-Options": "nosniff",
  });
  fs.createReadStream(fullPath).pipe(res);
});

server.listen(PORT, HOST, () => {
  console.log(`Krono Browser Website listening on http://localhost:${PORT}`);
});
