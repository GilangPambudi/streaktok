#!/usr/bin/env bash
set -uo pipefail

PKG=dev.pambudi.streaktok
ACT=dev.pambudi.streaktok/.MainActivity
OUT=shots
PREFS=/data/data/$PKG/shared_prefs/streaktok.xml

rm -rf "$OUT"
mkdir -p "$OUT"
cp apk/TAG "$OUT/release.txt" 2>/dev/null || true

log() { echo "[shots] $*"; }

cat > /tmp/ui.py <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

mode, path, query = sys.argv[1], sys.argv[2], sys.argv[3]
maxy = int(sys.argv[4]) if len(sys.argv) > 4 else 10**9
pick = sys.argv[5] if len(sys.argv) > 5 else "first"
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(0)
hits = []
for n in root.iter("node"):
    m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", n.get("bounds", ""))
    if not m:
        continue
    x1, y1, x2, y2 = map(int, m.groups())
    cx, cy = (x1 + x2) // 2, (y1 + y2) // 2
    if mode == "text":
        if (n.get("text") == query or n.get("content-desc") == query) and cy < maxy:
            hits.append((cx, cy))
    elif mode == "class":
        if n.get("class") == query:
            hits.append((cx, cy))
    elif mode == "checkable":
        if n.get("checkable") == "true":
            hits.append((cx, cy))
if not hits:
    sys.exit(0)
if mode in ("class", "checkable"):
    i = int(pick)
    if i < len(hits):
        print(*hits[i])
elif pick == "last":
    print(*sorted(hits, key=lambda h: h[1])[-1])
else:
    print(*hits[0])
PY

dump() {
  local i
  for i in 1 2 3; do
    rm -f /tmp/ui.xml
    adb shell rm -f /sdcard/ui.xml
    adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
    adb pull /sdcard/ui.xml /tmp/ui.xml >/dev/null 2>&1
    if [ -s /tmp/ui.xml ]; then return 0; fi
    sleep 1
  done
  log "uiautomator dump failed"
  return 1
}

scroll_down() { adb shell input swipe 540 1700 540 1000 400; sleep 1; }

tap_text() {
  local t="$1" maxy="${2:-100000}" pick="${3:-first}" scrolls="${4:-0}" c i
  for ((i = 0; i <= scrolls + 2; i++)); do
    c=""
    if dump; then c=$(python3 /tmp/ui.py text /tmp/ui.xml "$t" "$maxy" "$pick"); fi
    if [ -n "$c" ]; then
      log "tap '$t' at $c"
      adb shell input tap $c
      return 0
    fi
    if ((i < scrolls)); then scroll_down; else sleep 1; fi
  done
  log "NOT FOUND: '$t'"
  cp /tmp/ui.xml "$OUT/notfound-$(echo "$t" | tr -c 'A-Za-z0-9' '_').xml" 2>/dev/null || true
  return 1
}

tap_class() {
  local c=""
  if dump; then c=$(python3 /tmp/ui.py class /tmp/ui.xml "$1" 100000 "$2"); fi
  if [ -n "$c" ]; then
    log "tap class $1 #$2 at $c"
    adb shell input tap $c
    return 0
  fi
  log "NOT FOUND: class $1 #$2"
  return 1
}

tab() {
  local x
  if ! tap_text "$1" 100000 last; then
    case "$1" in
      Home) x=174 ;;
      Chats) x=418 ;;
      History) x=661 ;;
      Settings) x=905 ;;
    esac
    log "fallback tab tap $1 at $x 2200"
    adb shell input tap "$x" 2200
  fi
  sleep 3
}

hide_kb() {
  if adb shell dumpsys input_method 2>/dev/null | grep 'mInputShown=true' >/dev/null; then
    log "hiding keyboard"
    adb shell input keyevent 4
    sleep 1
  fi
}

demo() {
  adb shell settings put global sysui_demo_allowed 1
  local b="adb shell am broadcast -a com.android.systemui.demo -e command"
  $b enter >/dev/null
  $b clock -e hhmm 0941 >/dev/null
  $b battery -e level 100 -e plugged false >/dev/null
  $b network -e wifi show -e level 4 >/dev/null
  $b network -e mobile show -e datatype none -e level 4 >/dev/null
  $b notifications -e visible false >/dev/null
}

set_theme() {
  adb shell cmd uimode night "$1"
  sleep 2
  demo
  sleep 1
}

launch() {
  adb shell am force-stop $PKG
  adb shell input keyevent 3
  sleep 1
  adb shell am start -W -S --activity-clear-task -n $ACT >/dev/null
  sleep 6
}

STEP=0
snap() {
  STEP=$((STEP + 1))
  local name
  name=$(printf '%02d-%s' "$STEP" "$1")
  mkdir -p "$OUT/debug"
  adb exec-out screencap -p > "$OUT/debug/$name.png"
  dump && cp /tmp/ui.xml "$OUT/debug/$name.xml"
  log "snap $name"
}

type_into() {
  if tap_class android.widget.EditText "$1"; then
    sleep 1
    adb shell input text "$2"
    sleep 1
  fi
}

open_add_chat() {
  adb shell input tap 850 1990
  sleep 2
  if dump && [ -n "$(python3 /tmp/ui.py class /tmp/ui.xml android.widget.EditText 100000 0)" ]; then
    return 0
  fi
  log "add-chat dialog did not open"
  return 1
}

cap() {
  sleep 1
  adb exec-out screencap -p > "$OUT/$1.png"
  log "captured $1 ($(stat -c %s "$OUT/$1.png") bytes)"
}

log "waiting for boot"
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
sleep 5

adb shell input keyevent 82
adb shell wm dismiss-keyguard
adb shell svc power stayon true
adb shell settings put system screen_off_timeout 1800000

adb shell cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.gestural \
  || adb shell cmd overlay enable com.android.internal.systemui.navbar.gestural
sleep 8
demo

log "installing $(ls apk/*.apk)"
adb install -r apk/*.apk
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS
adb shell dumpsys deviceidle whitelist +$PKG

log "setup pass (light)"
set_theme no
launch
tap_text "Start" 2250 first 4
sleep 3
snap home-first

tab Settings
snap settings-top
tap_text "Background automation"
sleep 1
tap_text "At set times"
sleep 1
snap settings-schedule
tap_text "Violet" 1950 first 8
sleep 2
snap settings-violet

tab Chats
snap chats-empty

if open_add_chat; then
  type_into 0 "demo.friend"
  type_into 1 "Demo%sFriend"
  hide_kb
  snap add-1-filled
  tap_text "Save"
  sleep 2
fi
snap after-1

if open_add_chat; then
  type_into 0 "sample_buddy"
  hide_kb
  tap_text "Save"
  sleep 2
fi
snap after-2

if open_add_chat; then
  tap_text "Group"
  sleep 1
  type_into 0 "Test%sCrew"
  hide_kb
  snap add-3-filled
  tap_text "Save"
  sleep 2
fi
hide_kb
snap after-3

c=""
if dump; then c=$(python3 /tmp/ui.py checkable /tmp/ui.xml x 100000 1); fi
if [ -n "$c" ]; then
  log "pause second chat at $c"
  adb shell input tap $c
fi
sleep 2
snap chats-done

for mode in light dark; do
  log "capture pass ($mode)"
  if [ "$mode" = light ]; then set_theme no; else set_theme yes; fi
  launch
  cap "01-home-$mode"
  tab Chats
  cap "02-chats-$mode"
  if open_add_chat; then
    type_into 0 "demo.pal"
    type_into 1 "Demo%sPal"
    hide_kb
    cap "03-add-chat-$mode"
    tap_text "Cancel"
    sleep 2
  fi
  tab Settings
  cap "04-settings-$mode"
done

log "onboarding in the chosen colours"
if adb root; then
  sleep 3
  adb wait-for-device
  until [ "$(adb shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 1; done
  adb shell am force-stop $PKG
  adb shell "sed -e 's/onboarding_done\" value=\"true/onboarding_done\" value=\"false/' $PREFS > /data/local/tmp/p.xml && cat /data/local/tmp/p.xml > $PREFS"
  adb shell grep -o 'onboarding_done[^/]*' $PREFS
  adb shell grep -o 'theme_color[^<]*' $PREFS
  for mode in light dark; do
    if [ "$mode" = light ]; then set_theme no; else set_theme yes; fi
    launch
    cap "00-onboarding-$mode"
  done
else
  log "adb root not available"
fi

dump && cp /tmp/ui.xml "$OUT/last-ui.xml"
adb logcat -d > "$OUT/logcat.txt" 2>/dev/null || true
log "done"
ls -la "$OUT"
exit 0
