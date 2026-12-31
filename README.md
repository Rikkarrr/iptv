# Oma TV

Fernsehen für Oma auf einem Google-TV-Stick (Strong LEAP-UNA+): Türkisch, Kurdisch, Syrisch, Deutsch.
Die App ersetzt den Startbildschirm, Stick an heißt Fernsehen läuft. Die Senderliste kommt täglich frisch von GitHub Pages.

| Ordner | Inhalt |
|---|---|
| `playlist/` | Senderauswahl, Regeln, Skripte (Node 24, keine Zusatzpakete) |
| `site/` | fertige Liste für die App (`channels.json`) und für jede IPTV-App (`tv.m3u`) |
| `app/` | Android-App (Kotlin, Media3) |
| `docs/` | Einrichtung und Bedienkarte für Oma |

## Häufige Aufgaben

```sh
node playlist/curate.mjs --force   # Auswahl neu zusammenstellen (nur von einem deutschen Anschluss)
node playlist/build.mjs            # Liste aus der Auswahl bauen
node playlist/check.mjs --all      # alle Adressen testen -> playlist/sendertest.md
node --test "playlist/test/*.test.mjs"
./gradlew.bat testDebugUnitTest assembleRelease   # App bauen
bash tools/release.sh              # neue App-Version nach site/app/ (Selbst-Update auf dem Stick)
```

- Sender ausblenden: in `playlist/channels.json` bei dem Sender `"enabled": false` setzen, hochladen.
- Warum ein Sender fehlt: `playlist/ausgeschlossen.md`.
- Einrichtung des Sticks: [docs/einrichtung.md](docs/einrichtung.md).
