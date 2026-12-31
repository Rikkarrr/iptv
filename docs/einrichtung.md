# Einrichtung des Sticks

Für dich als Helfer. Oma braucht davon nichts zu wissen.

## 1. Stick vorbereiten (bei dir)

1. Stick in einen Fernseher oder Monitor mit HDMI stecken, Strom über das **mitgelieferte Netzteil**.
2. Google TV einrichten: WLAN (dasselbe wie der PC), Google-Konto.
3. Entwicklermodus: Einstellungen > System > Info > 7-mal auf **Android TV OS-Build** drücken.
4. Einstellungen > System > Entwickleroptionen: **USB-Debugging** und **Kabelloses Debugging** einschalten.
5. Kabelloses Debugging > **Gerät mit Kopplungscode koppeln**. IP:Port und Code notieren.

## 2. App aufspielen (am PC, Git Bash im Projektordner)

```sh
tools/stick.sh pair 192.168.2.50:41234 123456   # Werte vom Bildschirm "Mit Code koppeln"
tools/stick.sh connect 192.168.2.50:39555       # IP:Port oben unter "Kabelloses Debugging"
./gradlew.bat assembleRelease
tools/stick.sh install
tools/stick.sh home-on                          # Home-Taste: 1x Oma TV, 3x Google-Startbildschirm
tools/stick.sh wifi "Omas WLAN" "Passwort"      # optional: Omas WLAN vorab speichern
tools/stick.sh status
```

Kommt beim Installieren eine Rückfrage von **Play Protect** auf den Bildschirm: "Trotzdem installieren" wählen.

## 3. Bei Oma

1. Stick an einen freien HDMI-Anschluss, Strom über das **Netzteil** in die Steckdose. Nicht an den USB des Fernsehers, sonst startet der Stick bei jedem Einschalten neu (dauert etwa eine Minute).
2. Am Samsung **Anynet+ (HDMI-CEC)** einschalten: Einstellungen > Allgemein > Verwaltung externer Geräte. Dann schaltet die Stick-Fernbedienung den Fernseher mit ein und regelt die Lautstärke. Oft funktioniert auch Omas Samsung-Fernbedienung.
3. WLAN verbinden, falls nicht vorab gespeichert: OK 5 Sekunden halten > WLAN-Einstellungen.
4. **Sprache** einstellen: OK 5 Sekunden halten > Sprache (Deutsch, Türkçe, Kurdî).
5. Bedienkarte ausdrucken: `docs/oma-karte.html` im Browser öffnen > Drucken.

## Bedienung

| Taste | Wirkung |
|---|---|
| Einschalten / Home | letzter Sender läuft |
| **3× Home schnell** | Google-TV-Startbildschirm (für dich als Helfer). Zurück zu Oma TV: Oma TV in der App-Leiste öffnen, Fernseher ausschalten oder nochmal 3× Home |
| Hoch / Runter, Kanal +/- | nächster / voriger Sender |
| OK | Senderliste (links Gruppen, rechts Sender) |
| Links / Rechts | Senderliste |
| Zurück | Liste schließen; zeigt sonst den Sendernamen. Beendet die App nie. |
| Ziffern (falls vorhanden) | Sender direkt: Türkisch ab 1, Kurdisch ab 201, Syrien ab 301, Deutsch ab 401 |
| **OK 5 Sekunden halten** | verstecktes Menü: Sprache, Liste neu laden, Sendertest, WLAN, Android-Einstellungen |

## Wartung aus der Ferne

- **Sender reparieren, entfernen, umbenennen:** `playlist/channels.json` auf GitHub ändern. Die App holt die Liste beim Start und alle 6 Stunden. Die GitHub-Aktion aktualisiert die Adressen zusätzlich jeden Morgen.
- **Neue Sender suchen:** `node playlist/curate.mjs` zeigt, was neu dazugekommen ist. Mit `--force` wird die Auswahl neu geschrieben, eigene Änderungen gehen dabei verloren.
- **App-Update aus der Ferne (automatisch):** In `gradle.properties` `omatv.versionCode` um 1 erhöhen und `omatv.versionName` anpassen, dann `tools/release.sh` ausführen, committen und pushen. Die App prüft beim Start und alle 6 Stunden `…/app/version.json`, lädt die neue Version, prüft die Prüfsumme und installiert sich ohne Rückfrage neu. Sie muss dafür ihr eigener Installer sein; das erledigt `tools/stick.sh install` (`adb install -i tv.omatv`). Android nimmt nur Updates mit deinem Signierschlüssel an.
- **App-Update per Kabel/WLAN (Notfall):** Stick im selben WLAN wie der PC: `tools/stick.sh connect IP:5555`, dann `tools/stick.sh install`. Dieser Stick (Strong LEAP-UNA+) lässt adb dauerhaft auf Port 5555 zu, auch nach einem Neustart. Die IP steht unter Einstellungen > Netzwerk.
- **Von Hand prüfen:** OK 5 Sekunden halten > "App-Update suchen".
- **Einschränkung beim Selbst-Update:** Der Strong-Stick setzt die Freigabe "unbekannte Apps installieren" bei jedem Neustart zurück (z. B. nach Stromausfall). Dann wartet das Update, ohne Oma einen Dialog zu zeigen. Freigabe wieder setzen: `tools/stick.sh install` vom PC, oder am Stick unter Einstellungen > Apps > Sicherheit & Einschränkungen > Unbekannte Quellen > Oma TV einschalten. Damit der Stick selten neu startet: mit Netzteil betreiben, nicht über den USB des Fernsehers.

## Rückgängig machen

- Home-Taste wieder normal: `tools/stick.sh home-off` (schaltet den Home-Dienst von Oma TV ab).
- Den Google-Startbildschirm **nicht** abschalten: Sonst legt sich der Einrichtungsassistent unsichtbar über Oma TV, und die Fernbedienung reagiert nicht mehr. Deshalb übernimmt ein Bedienungshilfe-Dienst von Oma TV die Home-Taste.
- Ohne PC: 3× Home > Google-TV-Startbildschirm, oder OK 5 Sekunden halten > Android-Einstellungen > Apps > Oma TV > Deinstallieren. Danach ist Google TV wieder ganz normal.

## Wichtig

- Der Signierschlüssel liegt in `%USERPROFILE%\.omatv\` (z. B. `C:\Users\<Name>\.omatv\`) (Datei `omatv-release.jks` und `signing.properties`). **Sicher aufbewahren**, z. B. auf einem USB-Stick. Ohne ihn lässt sich die App nicht mehr aktualisieren, nur neu installieren.
- Kabelloses Debugging bleibt an, damit spätere Updates möglich sind. Es funktioniert nur im WLAN, in dem der Stick gerade ist.
