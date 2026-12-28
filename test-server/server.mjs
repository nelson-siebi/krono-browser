import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const PORT = Number(process.env.PORT || 8765);
const HOST = process.env.HOST || "0.0.0.0";
const PUBLIC_INDEX = path.join(__dirname, "public", "index.html");

/**
 * In-memory tracker for connected browser sessions.
 * Allows proving from the PC terminal that JS on the Android phone
 * kept running and talking to the server while WhatsApp was open or screen was off.
 */
const sessions = new Map();

function getLocalIps() {
  const ips = [];
  const nets = os.networkInterfaces();
  for (const name of Object.keys(nets)) {
    for (const net of nets[name] || []) {
      if (net.family === "IPv4" && !net.internal) {
        ips.push(net.address);
      }
    }
  }
  return ips;
}

function sendJson(res, status, data) {
  const body = JSON.stringify(data, null, 2);
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Access-Control-Allow-Origin": "*",
    "Cache-Control": "no-store",
  });
  res.end(body);
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);

  if (req.method === "OPTIONS") {
    res.writeHead(204, {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
    });
    res.end();
    return;
  }

  if (req.method === "GET" && (url.pathname === "/" || url.pathname === "/index.html")) {
    const html = fs.readFileSync(PUBLIC_INDEX, "utf8");
    res.writeHead(200, {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
    });
    res.end(html);
    return;
  }

  if (req.method === "POST" && url.pathname === "/api/heartbeat") {
    let raw = "";
    req.on("data", (chunk) => {
      raw += chunk;
      if (raw.length > 64 * 1024) req.destroy();
    });
    req.on("end", () => {
      try {
        const payload = JSON.parse(raw || "{}");
        const now = Date.now();
        const sessionId = String(payload.sessionId || "unknown");
        const seq = Number(payload.seq || 0);
        const jsTicks = Number(payload.jsTicks || 0);
        const maxDriftMs = Number(payload.maxDriftMs || 0);
        const visibility = String(payload.visibilityState || "unknown");
        const computeUnits = Number(payload.computeUnits || 0);

        let record = sessions.get(sessionId);
        if (!record) {
          record = {
            sessionId,
            firstSeenAt: now,
            lastSeenAt: now,
            heartbeats: 0,
            maxGapMs: 0,
            suspensions: 0,
            lastSeq: 0,
            lastJsTicks: 0,
            lastVisibility: visibility,
          };
          sessions.set(sessionId, record);
        }

        const gapMs = record.heartbeats > 0 ? now - record.lastSeenAt : 0;
        const wasThrottled = gapMs > 6500; // Expected interval is 3000ms
        if (gapMs > record.maxGapMs) record.maxGapMs = gapMs;
        if (wasThrottled) record.suspensions += 1;

        record.lastSeenAt = now;
        record.heartbeats += 1;
        record.lastSeq = seq;
        record.lastJsTicks = jsTicks;
        record.lastVisibility = visibility;

        const ts = new Date(now).toISOString().split("T")[1].slice(0, 8);
        const flag = wasThrottled ? " [THROTTLED/GAP!]" : "";
        console.log(
          `[${ts}] session=${sessionId} seq=#${seq} ticks=${jsTicks} Δt=${(gapMs / 1000).toFixed(1)}s drift=${maxDriftMs}ms vis=${visibility} work=${computeUnits}${flag}`,
        );

        sendJson(res, 200, {
          ok: true,
          serverTime: now,
          gapMs,
          maxGapMs: record.maxGapMs,
          suspensions: record.suspensions,
          totalHeartbeats: record.heartbeats,
        });
      } catch (err) {
        sendJson(res, 400, { ok: false, error: String(err) });
      }
    });
    return;
  }

  if (req.method === "GET" && url.pathname === "/api/status") {
    const now = Date.now();
    const list = Array.from(sessions.values()).map((s) => ({
      ...s,
      ageSeconds: Math.round((now - s.firstSeenAt) / 1000),
      secondsSinceLastBeat: Number(((now - s.lastSeenAt) / 1000).toFixed(1)),
    }));
    sendJson(res, 200, { serverTime: now, sessions: list });
    return;
  }

  sendJson(res, 404, { error: "Not found" });
});

server.listen(PORT, HOST, () => {
  console.log("=== LongTask Browser Phase 0 Heartbeat Server ===");
  console.log(`Listening on http://${HOST}:${PORT}`);
  console.log(`Emulator URL : http://10.0.2.2:${PORT}`);
  for (const ip of getLocalIps()) {
    console.log(`LAN Phone URL: http://${ip}:${PORT}`);
  }
  console.log("Status JSON  : GET /api/status");
  console.log("Waiting for Android GeckoView heartbeats...\n");
});
