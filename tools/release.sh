#!/usr/bin/env bash
# Neue App-Version für das Selbst-Update veröffentlichen.
# Vorher in gradle.properties omatv.versionCode (+1) und omatv.versionName erhöhen.
# Danach: git add -A && git commit -m "App-Version …" && git push  (GitHub Pages verteilt sie)
set -euo pipefail
cd "$(dirname "$0")/.."
code=$(grep '^omatv.versionCode=' gradle.properties | cut -d= -f2 | tr -d '\r')
name=$(grep '^omatv.versionName=' gradle.properties | cut -d= -f2 | tr -d '\r')
./gradlew.bat testDebugUnitTest assembleRelease --console=plain -q
mkdir -p site/app
rm -f site/app/oma-tv-*.apk
cp app/build/outputs/apk/release/app-release.apk "site/app/oma-tv-$code.apk"
sha=$(sha256sum "site/app/oma-tv-$code.apk" | cut -d' ' -f1)
printf '{\n  "versionCode": %s,\n  "versionName": "%s",\n  "apk": "oma-tv-%s.apk",\n  "sha256": "%s"\n}\n' "$code" "$name" "$code" "$sha" > site/app/version.json
cat site/app/version.json
echo "Fertig: Version $name ($code) liegt in site/app/. Jetzt committen und pushen."
