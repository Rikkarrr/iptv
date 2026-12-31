#!/usr/bin/env bash
# Einrichtung des Sticks per adb (Git Bash unter Windows).
#   tools/stick.sh pair IP:PORT CODE     einmalig koppeln (Kabelloses Debugging > Mit Code koppeln)
#   tools/stick.sh connect IP:PORT       verbinden (Port unter "Kabelloses Debugging" oben)
#   tools/stick.sh install               App installieren/aktualisieren + Autostart erlauben
#   tools/stick.sh home-on               Home-Taste: 1x Oma TV, 3x Google-Startbildschirm
#   tools/stick.sh home-off              Home-Taste wieder normal (Google-Startbildschirm)
#   tools/stick.sh wifi "NAME" "PASSWORT" WLAN vorab speichern (z. B. Omas WLAN)
#   tools/stick.sh cmd --es channel TRT1.tr   Befehl an die App (siehe Receivers.kt)
#   tools/stick.sh say "Text" [Sekunden]  Mitteilung mittig auf dem Fernseher (Standard 5 s)
#   tools/stick.sh status                Gerät, App-Version, Startbildschirm, Speicher
set -euo pipefail
cd "$(dirname "$0")/.."
PKG=tv.omatv
APK=app/build/outputs/apk/release/app-release.apk
GTV_LAUNCHER=com.google.android.apps.tv.launcherx
# Nicht abschalten: ohne Google-Startbildschirm legt sich der Einrichtungsassistent
# unsichtbar über alles und fängt die Fernbedienung ab.
GTV_SETUP=com.google.android.tungsten.setupwraith

adb_() { adb "$@"; }

case "${1:-}" in
  pair)    adb_ pair "$2" "$3" ;;
  connect) adb_ connect "$2"; adb_ devices -l ;;
  install)
    [ -f "$APK" ] || { echo "Erst bauen: ./gradlew.bat assembleRelease"; exit 1; }
    adb_ install -r -i "$PKG" "$APK"   # -i: App ist ihr eigener Installer -> Selbst-Update ohne Rückfrage
    adb_ shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
    adb_ shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow
    echo "Installiert. Autostart nach dem Hochfahren erlaubt."
    ;;
  home-on)
    # Google-Startbildschirm bleibt an (sonst legt sich der Einrichtungsassistent unsichtbar
    # über alles). Der Home-Dienst von Oma TV übernimmt die Home-Taste:
    # 1x Home = Oma TV, 3x Home schnell = Google-Startbildschirm.
    adb_ shell pm enable "$GTV_SETUP" >/dev/null
    adb_ shell pm enable "$GTV_LAUNCHER" >/dev/null
    adb_ shell settings put secure enabled_accessibility_services "$PKG/$PKG.HomeKeyService"
    adb_ shell settings put secure accessibility_enabled 1
    adb_ shell appops set "$PKG" SYSTEM_ALERT_WINDOW allow
    echo "Home-Taste: 1x Oma TV, 3x Google-Startbildschirm. Rückgängig: tools/stick.sh home-off"
    ;;
  home-off)
    adb_ shell settings put secure enabled_accessibility_services '""'
    adb_ shell pm enable "$GTV_SETUP" >/dev/null
    adb_ shell pm enable "$GTV_LAUNCHER" >/dev/null
    adb_ shell input keyevent KEYCODE_HOME
    ;;
  wifi)
    adb_ shell cmd wifi add-network "$2" wpa2 "$3"
    adb_ shell cmd wifi list-networks
    ;;
  say)
    adb_ shell am broadcast -n "$PKG/.DebugReceiver" -a tv.omatv.CMD --es say "'$2'" --es sec "${3:-5}"
    ;;
  cmd)
    shift
    adb_ shell am broadcast -n "$PKG/.DebugReceiver" -a tv.omatv.CMD "$@"
    ;;
  status)
    adb_ devices -l
    adb_ shell getprop ro.product.model
    adb_ shell getprop ro.build.version.release
    adb_ shell dumpsys package "$PKG" | grep -m1 versionName || echo "App nicht installiert"
    adb_ shell cmd package resolve-activity -c android.intent.category.HOME -a android.intent.action.MAIN | grep -m2 -E 'packageName|name=' || true
    adb_ shell dumpsys meminfo "$PKG" | grep -m1 -E 'TOTAL( PSS)?' || true
    ;;
  *) sed -n '2,12p' "$0"; exit 1 ;;
esac
