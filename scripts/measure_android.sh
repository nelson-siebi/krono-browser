#!/usr/bin/env bash
set -euo pipefail

PKG="com.krono.browser"

echo "=== Krono Browser — Mesures RAM & Batterie (ADB) ==="
echo "Package: ${PKG}"
echo ""

echo "--- 1. Processus actifs (UI + GeckoView content processes) ---"
adb shell ps -A | grep -E "NAME|${PKG}" || true
echo ""

echo "--- 2. Mémoire RAM (Total PSS) ---"
adb shell dumpsys meminfo "${PKG}" | grep -E "TOTAL PSS|TOTAL RSS|Java Heap|Native Heap|Graphics" || true
echo ""

echo "--- 3. État Batterie & WakeLocks ---"
adb shell dumpsys battery | grep -E "level|temperature|status|powered" || true
echo ""
echo "--- 4. WakeLocks actifs pour ${PKG} ---"
adb shell dumpsys power | grep -A 5 -i "KronoBrowser" || echo "Aucun WakeLock actif."
