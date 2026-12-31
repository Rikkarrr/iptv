// Baut die Liste für die App aus der Auswahl (channels.json) und den aktuellen
// iptv-org-Adressen. Läuft täglich auf GitHub; braucht keinen deutschen Anschluss.
// Aufruf: node playlist/build.mjs
import { writeFile, mkdir } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { API, fetchJson, readJsonIfExists, hostOf, hostMatches, isBareIp, qualityRank } from './lib.mjs';
import { DENY_HOSTS } from './rules.mjs';

const knownBad = (host) => isBareIp(host) || DENY_HOSTS.some((p) => hostMatches(host, p));

const here = dirname(fileURLToPath(import.meta.url));
const ROOT = join(here, '..');
const SITE = join(ROOT, 'site');
export const FORMAT = 1;

function typeFor(url, known) {
  if (known?.[url]) return known[url];
  return /\.m3u8(\?|$)/i.test(url) ? 'hls' : 'auto';
}

/** Reine Logik, ohne Netz: Auswahl + API-Streams + alte Liste -> neue Liste */
export function buildList(curation, apiStreams, previous) {
  const byChannel = new Map();
  for (const s of apiStreams) {
    if (!s.channel) continue;
    if (!byChannel.has(s.channel)) byChannel.set(s.channel, []);
    byChannel.get(s.channel).push(s);
  }
  const prevById = new Map((previous?.channels || []).map((c) => [c.id, c]));
  const warnings = [];

  const channels = [];
  for (const c of curation.channels) {
    if (c.enabled === false) continue;
    const allow = c.allowHosts || [];
    const hostIndex = (url) => allow.findIndex((p) => hostMatches(hostOf(url), p));
    const found = (byChannel.get(c.id) || [])
      .filter((s) => hostIndex(s.url) !== -1)
      .sort((a, b) =>
        (b.feed === c.feed) - (a.feed === c.feed) ||
        hostIndex(a.url) - hostIndex(b.url) ||
        qualityRank(b.quality) - qualityRank(a.quality))
      .map((s) => ({ url: s.url, type: typeFor(s.url, c.types), ua: s.user_agent || null, ref: s.referrer || null }));
    // Zusatz-Adressen aus rules.mjs (nicht in iptv-org) immer dahinter
    for (const s of c.static || []) {
      const url = typeof s === 'string' ? s : s.url;
      found.push({ url, type: typeFor(url, c.types), ua: null, ref: (typeof s === 'string' ? null : s.ref) || null });
    }

    // Neue, noch nicht erlaubte Server melden (werden nicht übernommen)
    for (const s of byChannel.get(c.id) || []) {
      const host = hostOf(s.url);
      if (hostIndex(s.url) === -1 && !knownBad(host)) warnings.push(`${c.name}: neuer Server ${host} (nicht übernommen, prüfen)`);
    }

    let streams = found;
    let stale = false;
    if (streams.length === 0) {
      streams = prevById.get(c.id)?.streams || [];
      stale = streams.length > 0;
      warnings.push(`${c.name}: keine aktuelle Adresse, ${stale ? 'behalte die letzte' : 'fällt weg'}`);
    }
    if (streams.length === 0) continue;
    channels.push({
      id: c.id,
      num: c.num,
      name: c.name,
      groups: c.groups,
      logo: c.logo || null,
      streams: dedupe(streams).slice(0, 4),
      ...(stale ? { stale: true } : {}),
    });
  }
  channels.sort((a, b) => a.num - b.num);
  return { list: { format: FORMAT, groups: curation.groups, channels }, warnings };
}

function dedupe(streams) {
  const seen = new Set();
  return streams.filter((s) => (seen.has(s.url) ? false : seen.add(s.url)));
}

export function toM3u(list) {
  const groupName = Object.fromEntries(list.groups.map((g) => [g.id, g.name.de]));
  const lines = ['#EXTM3U'];
  for (const c of list.channels) {
    const s = c.streams[0];
    const attrs = [
      `tvg-id="${c.id}"`, `tvg-chno="${c.num}"`, c.logo ? `tvg-logo="${c.logo}"` : null,
      s.ua ? `http-user-agent="${s.ua}"` : null, s.ref ? `http-referrer="${s.ref}"` : null,
      `group-title="${groupName[c.groups[0]] || c.groups[0]}"`,
    ].filter(Boolean);
    lines.push(`#EXTINF:-1 ${attrs.join(' ')},${c.name}`);
    if (s.ref) lines.push(`#EXTVLCOPT:http-referrer=${s.ref}`);
    if (s.ua) lines.push(`#EXTVLCOPT:http-user-agent=${s.ua}`);
    lines.push(s.url);
  }
  return lines.join('\n') + '\n';
}

const INDEX_HTML = (list, stamp) => `<!DOCTYPE html>
<html lang="de"><head><meta charset="utf-8"><title>Senderliste</title>
<meta name="viewport" content="width=device-width,initial-scale=1"></head>
<body style="font-family:system-ui,sans-serif;max-width:40rem;margin:2rem auto;padding:0 1rem">
<h1>Senderliste</h1>
<p>${list.channels.length} Sender, Stand ${stamp}.</p>
<ul><li><a href="channels.json">channels.json</a> (für die App)</li>
<li><a href="tv.m3u">tv.m3u</a> (für jede IPTV-App, z. B. VLC)</li></ul>
</body></html>
`;

async function main() {
  const curation = await readJsonIfExists(join(here, 'channels.json'));
  if (!curation) throw new Error('playlist/channels.json fehlt. Erst node playlist/curate.mjs laufen lassen.');
  const previous = await readJsonIfExists(join(SITE, 'channels.json'));
  const apiStreams = await fetchJson(`${API}/streams.json`);
  const { list, warnings } = buildList(curation, apiStreams, previous);

  const same = previous && JSON.stringify({ ...previous, generated: undefined }) === JSON.stringify(list);
  if (same) {
    console.log(`Unverändert: ${list.channels.length} Sender.`);
  } else {
    const stamp = new Date().toISOString();
    await mkdir(SITE, { recursive: true });
    await writeFile(join(SITE, 'channels.json'), JSON.stringify({ ...list, generated: stamp }, null, 1) + '\n');
    await writeFile(join(SITE, 'tv.m3u'), toM3u(list));
    await writeFile(join(SITE, 'index.html'), INDEX_HTML(list, stamp.slice(0, 10)));
    await writeFile(join(SITE, '.nojekyll'), '');
    console.log(`Geschrieben: ${list.channels.length} Sender.`);
  }
  for (const w of warnings) console.log('  Hinweis:', w);
}

if (process.argv[1] && fileURLToPath(import.meta.url) === process.argv[1]) {
  main().catch((e) => {
    console.error(e);
    process.exit(1);
  });
}
