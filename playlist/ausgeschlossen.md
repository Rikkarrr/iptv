# Nicht in Omas Liste

Stand: 2026-12-31 21:06 UTC, getestet von einem deutschen Anschluss.
In der Liste: **218 Sender**.

## Grenzfälle: nur über eine nackte IP-Adresse (3)

- **Bric ve Satranc TV** (`BricveSatrancTV.tr`): nur über 139.162.182.79
- **CNN Turk** (`CNNTurk.tr`): nur über 85.117.61.84
- **Alikhbaria Syria** (`AlikhbariaSyria.sy`): nur über 185.9.2.18

Ob der Server dem Sender selbst gehört, ist nicht erkennbar. Zum Freischalten die ID in `rules.mjs` unter `ALLOW_BARE_IP` eintragen und `node playlist/curate.mjs --force` laufen lassen.

## Nur über fremde Server (Weiterverbreitung, nicht der Sender selbst) (4)

- DMAX: raw.githubusercontent.com
- EuroStar: parsa-tv.ya267961.workers.dev
- KRT: raw.githubusercontent.com
- Sozcu TV: raw.githubusercontent.com

## Bezahlsender, eingestellt oder ohne Adresse (8)

- BabyTV: Bezahlsender
- Cartoon Network: Bezahlsender
- Disney Jr.: Bezahlsender
- Eurosport 1: Bezahlsender
- Eurosport 2: Bezahlsender
- FX: Bezahlsender
- OlayTurk TV: eingestellt
- Tivibu Spor: Bezahlsender

## Trotz Störung im Test behalten (wichtige Sender oder kurdische Gruppe) (13)

- Afarin Baxcha: TLS-Fehler
- Al Iraqia Kurdish: Zeitüberschreitung
- Aryen TV: Zeitüberschreitung
- Atrak TV: Server unbekannt
- Kurdistan TV: HTTP 404 (variante)
- NRT TV: HTTP 404 (playlist) / TLS-Fehler
- West Azerbaijan TV: Server unbekannt
- Zoom News: HTTP 521 (playlist)
- KurdMax Badînî: Zeitüberschreitung
- KurdMax Show: Zeitüberschreitung / Zeitüberschreitung
- KurdMax Music: Zeitüberschreitung
- Speda TV: HTTP 404 (playlist) / Server unbekannt
- KNN Channel: HTTP 441 (playlist)

## Gerade nicht erreichbar (kommt beim nächsten Lauf evtl. dazu) (12)

- Aras TV: HTTP 404 (variante)
- Bir TV: HTTP 404 (playlist)
- Guneydogu TV: HTTP 404 (playlist)
- Mercan TV: Zeitüberschreitung
- Tele 1: HTTP 404 (playlist)
- TJK TV 2: HTTP 401 (playlist)
- TJK TV: HTTP 404 (playlist)
- TRT Belgesel: HTTP 403 (playlist)
- TRT Genc: HTTP 403 (playlist)
- TRT Spor: HTTP 403 (playlist)
- TRT Spor Yildiz: HTTP 403 (segment)
- TV8: HTTP 401 (segment)

## Nicht türkischsprachig (aus der Türkei-Liste) (12)

- 4U TV: nicht Türkisch (Sprache: fas)
- A News: nicht Türkisch (Sprache: eng)
- Al-Rafidain TV: nicht Türkisch (Sprache: ara)
- Almahriah TV: nicht Türkisch (Sprache: ara)
- BBC First Turkiye: nicht Türkisch (Sprache: eng)
- CBC: nicht Türkisch (Sprache: aze)
- Elsharq TV: nicht Türkisch (Sprache: ara)
- KN Music TV: nicht Türkisch (Sprache: aze)
- Mekameleen TV: nicht Türkisch (Sprache: ara)
- Moj TV: nicht Türkisch (Sprache: ara)
- RTG int.: nicht Türkisch (Sprache: eng)
- Thaqalayn TV: nicht Türkisch (Sprache: ara)
