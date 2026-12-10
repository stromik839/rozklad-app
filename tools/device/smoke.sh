#!/usr/bin/env bash
# На емуляторі (CI: Android 8…15): ставить APK, імпортує тестовий розклад, проходить головні екрани,
# гортає сторінки, змінює розмір вікна, потім випадкові дотики. Падіння застосунку — помилка збірки.
# Знімки, тексти екранів і журнал — у device-report/api-<рівень>-<збірка>.
# Використання: tools/device/smoke.sh <api> [preview|release]  (release — та сама збірка, що піде людям)
set -u
API="$1"; KIND="${2:-preview}"
if [ "$KIND" = release ]; then
  PKG=rozklad.app.o; APK=$(ls apk/Rozklad-*.apk | grep -v preview | head -1)
else
  PKG=rozklad.app.o.debug; APK=$(ls apk/Rozklad-preview-*.apk | head -1)
fi
OUT="device-report/api-$API-$KIND"; mkdir -p "$OUT"
export PKG OUT
adb install -r "$APK" || { echo "install failed"; exit 1; }
adb logcat -c || true
adb logcat -v threadtime > "$OUT/logcat-live.txt" 2>/dev/null & LOGCAT=$!
python3 -u tools/device/walk.py "$API"
timeout 30 adb shell monkey -p "$PKG" -s 4242 --throttle 150 --pct-syskeys 0 --pct-appswitch 0 --ignore-security-exceptions -v 300 > "$OUT/monkey.txt" 2>&1 || true
kill "$LOGCAT" 2>/dev/null || true
timeout 120 adb logcat -d > "$OUT/logcat.txt" || cp "$OUT/logcat-live.txt" "$OUT/logcat.txt"
failed=0
if grep -A2 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "Process: $PKG"; then
  echo "::error::Android API $API: застосунок упав"; grep -A40 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -120; failed=1
fi
if grep -q "// CRASH: $PKG" "$OUT/monkey.txt"; then
  echo "::error::Android API $API: застосунок упав під час випадкових дотиків"; grep -A40 "// CRASH: $PKG" "$OUT/monkey.txt" | head -80; failed=1
fi
grep -q "ANR in $PKG" "$OUT/logcat.txt" && echo "::warning::Android API $API: застосунок не відповідав (емулятор повільний?)"
[ -f "$OUT/walk-errors.txt" ] && { echo "::error::Android API $API: $(cat "$OUT/walk-errors.txt")"; failed=1; }
exit $failed
