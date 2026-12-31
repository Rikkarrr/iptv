// Stellt die Senderauswahl zusammen: playlist/channels.json + playlist/ausgeschlossen.md
// Aufruf: node playlist/curate.mjs [--force]
// Muss von einem deutschen Internetanschluss laufen (Stream-Tests, Geosperren).
import { writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import {
  API, LISTS, fetchJson, fetchText, parseM3u, cleanName, hostOf, hostMatches, isBareIp,
  qualityRank, mapLimit, probe, readJsonIfExists,
} from './lib.mjs';
import {
  GROUPS, SOURCES, DE_CHANNELS, PRIORITY, CATEGORY_ORDER, DENY_HOSTS, DENY_CHANNELS,
  ALLOW_BARE_IP, TR_LANGUAGES, KU_LANGUAGES, KEEP_ALL_GROUPS, EXTRA_IDS, EXTRA_STREAMS,
} from './rules.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const OUT = join(here, 'channels.json');
const REPORT = join(here, 'ausgeschlossen.md');
const force = process.argv.includes('--force');
const MAX_PROBES_PER_CHANNEL = 4;

const t0 = Date.now();
const log = (...a) => console.log(`[${((Date.now() - t0) / 1000).toFixed(1)}s]`, ...a);

log('Lade iptv-org-Daten …');
const [apiChannels, feeds, logos, streams, ...lists] = await Promise.all([
  fetchJson(`${API}/channels.json`),
  fetchJson(`${API}/feeds.json`),
  fetchJson(`${API}/logos.json`),
  fetchJson(`${API}/streams.json`),
  ...SOURCES.map((s) => fetchText(`${LISTS}/${s.list}.m3u`)),
]);

const channelById = new Map(apiChannels.map((c) => [c.id, c]));
const feedLangs = new Map(feeds.map((f) => [`${f.channel}@${f.id}`, f.languages || []]));
const mainFeed = new Map(feeds.filter((f) => f.is_main).map((f) => [f.channel, f.id]));
const streamsByChannel = new Map();
for (const s of streams) {
  if (!s.channel) continue;
  if (!streamsByChannel.has(s.channel)) streamsByChannel.set(s.channel, []);
  streamsByChannel.get(s.channel).push(s);
}

const isKurdish = (langs) => langs.some((l) => KU_LANGUAGES.includes(l));

// ---- 1. Kandidaten sammeln ----
const cand = new Map(); // id -> {id, groups:Set, kurdish, categories, notes:Set, m3uLogo}
const excluded = []; // {id, name, reason}

function addCandidate(id, group, entry) {
  if (!cand.has(id)) {
    cand.set(id, { id, groups: new Set(), kurdish: false, category: entry?.category || null, m3uLogo: entry?.logo || null, not247: false });
  }
  const c = cand.get(id);
  c.groups.add(group);
  if (entry?.name?.includes('[Not 24/7]')) c.not247 = true;
  return c;
}

SOURCES.forEach((src, i) => {
  for (const e of parseM3u(lists[i])) {
    if (!e.channel) continue;
    const langs = feedLangs.get(e.id) || [];
    const kurdish = isKurdish(langs);
    if (src.group === 'tr') {
      if (kurdish) addCandidate(e.channel, 'ku', e).kurdish = true;
      else if (langs.length === 0 || langs.some((l) => TR_LANGUAGES.includes(l))) addCandidate(e.channel, 'tr', e);
      else excluded.push({ id: e.channel, name: cleanName(e.name), reason: `nicht Türkisch (Sprache: ${langs.join(', ')})` });
    } else {
      const c = addCandidate(e.channel, src.group, e);
      if (kurdish || src.group === 'ku') {
        c.kurdish = true;
        c.groups.add('ku');
      }
    }
  }
});
for (const id of DE_CHANNELS) addCandidate(id, 'de', null);
for (const [id, group] of Object.entries(EXTRA_IDS)) {
  const c = addCandidate(id, group, null);
  if (group === 'ku') c.kurdish = true;
}
// Zusatz-Adressen: neue Sender ("x."-ID) oder Ersatz für bestehende
for (const x of EXTRA_STREAMS) {
  const known = cand.has(x.id) || channelById.has(x.id);
  const c = cand.get(x.id) || addCandidate(x.id, x.group || 'ku', { logo: x.logo || null });
  if (!known) c.custom = { name: x.name };
  if ((x.group || cand.get(x.id)?.groups.values().next().value) === 'ku') c.kurdish = true;
  c.static = [...(c.static || []), ...x.urls.map((url) => ({ url, ref: x.ref || null }))];
}

// Kanäle, die in der Türkisch-Liste wegen anderer Sprache fielen, aber woanders drin sind: nicht doppelt melden
for (let i = excluded.length - 1; i >= 0; i--) if (cand.has(excluded[i].id)) excluded.splice(i, 1);

// ---- 2. Regeln anwenden, Streams wählen ----
const toProbe = [];
for (const c of cand.values()) {
  const meta = channelById.get(c.id);
  c.name = meta ? cleanName(meta.name) : c.custom?.name || c.id;
  if (!meta && !c.custom) { c.drop = 'unbekannter Sender'; continue; }
  if (meta?.closed) { c.drop = 'eingestellt'; continue; }
  if (meta?.is_nsfw) { c.drop = 'nicht jugendfrei'; continue; }
  if (DENY_CHANNELS[c.id]) { c.drop = DENY_CHANNELS[c.id]; continue; }

  const extra = (c.static || []).map((s) => ({ channel: c.id, feed: null, url: s.url, referrer: s.ref, quality: null, _static: true }));
  const all = [...(streamsByChannel.get(c.id) || []), ...extra];
  const main = mainFeed.get(c.id);
  c.denied = [];
  c.allowed = [];
  for (const s of all) {
    const host = hostOf(s.url);
    if (DENY_HOSTS.some((p) => hostMatches(host, p))) c.denied.push({ host, why: 'fremder Server' });
    else if (isBareIp(host) && !ALLOW_BARE_IP[c.id]) c.denied.push({ host, why: 'nackte IP-Adresse', bareIp: true });
    else c.allowed.push(s);
  }
  c.allowed.sort((a, b) =>
    (a._static ? 1 : 0) - (b._static ? 1 : 0) ||
    (b.feed === main) - (a.feed === main) ||
    qualityRank(b.quality) - qualityRank(a.quality) ||
    (a.labels?.includes('Geo-blocked') ? 1 : 0) - (b.labels?.includes('Geo-blocked') ? 1 : 0));
  if (c.allowed.length === 0) {
    const bare = c.denied.length > 0 && c.denied.every((d) => d.bareIp);
    c.drop = c.denied.length === 0 ? 'keine Stream-Adresse' : bare ? 'GRENZFALL' : 'nur über fremde Server';
    continue;
  }
  for (const s of c.allowed.slice(0, MAX_PROBES_PER_CHANNEL)) toProbe.push({ c, s });
}

log(`Teste ${toProbe.length} Streams von ${[...cand.values()].filter((c) => !c.drop).length} Sendern …`);
const results = await mapLimit(toProbe, 20, ({ s }) =>
  probe({ url: s.url, ua: s.user_agent, ref: s.referrer }, { timeoutMs: 10000 }));
toProbe.forEach(({ c, s }, i) => {
  s._probe = results[i];
  if (results[i].ok) c.ok = true;
});
// Zweiter Versuch mit mehr Zeit: manche Sender-Server antworten zeitweise sehr langsam
const retry = toProbe.filter(({ c, s }) => !c.ok && !s._probe.ok);
if (retry.length) {
  log(`Zweiter Versuch für ${retry.length} Streams …`);
  const again = await mapLimit(retry, 10, ({ s }) =>
    probe({ url: s.url, ua: s.user_agent, ref: s.referrer }, { timeoutMs: 20000 }));
  retry.forEach(({ c, s }, i) => {
    if (again[i].ok) { s._probe = again[i]; c.ok = true; }
  });
}
// Wichtige Sender (PRIORITY) bleiben bei vorübergehender Störung drin; die App kommt damit klar.
const keptDespite = [];
for (const c of cand.values()) {
  const tried = (c.allowed || []).slice(0, MAX_PROBES_PER_CHANNEL).map((s) => s._probe).filter(Boolean);
  // Nur vorübergehende Fehler (Zeitüberschreitung, Verbindung, 5xx), keine klare Absage (401/403/404)
  const transient = tried.length > 0 && tried.every((r) => !(r.status >= 400 && r.status < 500));
  if (!c.drop && !c.ok && transient && [...c.groups].some((g) => PRIORITY[g]?.includes(c.id))) {
    c.ok = true;
    keptDespite.push(c);
  } else if (!c.drop && !c.ok && c.allowed?.length && [...c.groups].some((g) => KEEP_ALL_GROUPS.includes(g))) {
    c.ok = true;
    c.failing = true; // ans Ende der Gruppe
    keptDespite.push(c);
  }
}

// ---- 3. Logos ----
const IMG_OK = new Set(['PNG', 'JPEG', 'WebP']);
function pickLogo(c) {
  const opts = logos.filter((l) => l.channel === c.id && IMG_OK.has(l.format) && l.in_use !== false);
  opts.sort((a, b) => (a.feed === null) - (b.feed === null) || 0);
  opts.sort((a, b) => Math.abs((a.width || 300) - 256) - Math.abs((b.width || 300) - 256));
  let url = (opts.find((l) => l.feed === null) || opts[0])?.url || c.m3uLogo || null;
  // Wikimedia-Vorschaubilder klein anfordern (spart Speicher auf dem Stick)
  if (url) url = url.replace(/\/(\d{3,4})px-([^/]+)$/, (m, w, rest) => (Number(w) > 250 ? `/250px-${rest}` : m));
  return url;
}

// ---- 4. Reihenfolge und Nummern ----
const kept = [...cand.values()].filter((c) => !c.drop && c.ok);
for (const c of kept) {
  const order = GROUPS.map((g) => g.id).filter((g) => c.groups.has(g));
  c.primary = c.kurdish && c.groups.has('ku') ? 'ku' : order[0];
  c.groupList = [c.primary, ...order.filter((g) => g !== c.primary)];
}
const catRank = (cat) => {
  const i = CATEGORY_ORDER.indexOf((cat || '').split(';')[0]);
  return i === -1 ? CATEGORY_ORDER.length : i;
};
function sortForGroup(gid, list) {
  const pr = PRIORITY[gid] || [];
  const rank = (c) => (pr.includes(c.id) ? pr.indexOf(c.id) : 1000);
  return [...list].sort((a, b) =>
    (a.failing ? 1 : 0) - (b.failing ? 1 : 0) || rank(a) - rank(b) || a.not247 - b.not247 || catRank(a.category) - catRank(b.category) ||
    a.name.localeCompare(b.name, 'tr'));
}
for (const g of GROUPS) {
  sortForGroup(g.id, kept.filter((c) => c.primary === g.id)).forEach((c, i) => { c.num = g.firstNum + i; });
}

const out = {
  note: 'Senderauswahl für Oma-TV. Von Hand änderbar: name, num, groups, enabled. allowHosts = erlaubte Server.',
  groups: GROUPS.map(({ id, name }) => ({ id, name })),
  channels: GROUPS.flatMap((g) => sortForGroup(g.id, kept.filter((c) => c.primary === g.id))).map((c) => ({
    id: c.id,
    num: c.num,
    name: c.name,
    groups: c.groupList,
    enabled: true,
    feed: mainFeed.get(c.id) || null,
    logo: pickLogo(c),
    allowHosts: [...new Set(c.allowed.map((s) => hostOf(s.url)))],
    ...(c.static ? { static: c.allowed.filter((s) => s._static).map((s) => (s.referrer ? { url: s.url, ref: s.referrer } : s.url)) } : {}),
    types: Object.fromEntries(c.allowed.filter((s) => s._probe?.type).map((s) => [s.url, s._probe.type])),
  })),
};

// ---- 5. Bericht ----
const dropped = [...cand.values()].filter((c) => c.drop || !c.ok);
const section = (title, items) =>
  items.length ? `\n## ${title} (${items.length})\n\n${items.join('\n')}\n` : '';
const fmtHosts = (c) => [...new Set(c.denied.map((d) => d.host))].join(', ');
const grenz = dropped.filter((c) => c.drop === 'GRENZFALL')
  .map((c) => `- **${c.name}** (\`${c.id}\`): nur über ${fmtHosts(c)}`);
const fremd = dropped.filter((c) => c.drop === 'nur über fremde Server')
  .map((c) => `- ${c.name}: ${fmtHosts(c)}`);
const pay = dropped.filter((c) => c.drop && !['GRENZFALL', 'nur über fremde Server'].includes(c.drop))
  .map((c) => `- ${c.name}: ${c.drop}`);
const dead = dropped.filter((c) => !c.drop && !c.ok).map((c) => {
  const p = c.allowed.slice(0, MAX_PROBES_PER_CHANNEL).map((s) => s._probe);
  const why = p.map((r) => r?.error || (r?.status ? `HTTP ${r.status} (${r.stage})` : r?.stage)).join(' / ');
  return `- ${c.name}: ${why}`;
});
const lang = excluded.map((e) => `- ${e.name}: ${e.reason}`);
const despite = keptDespite.map((c) => {
  const p = c.allowed.slice(0, MAX_PROBES_PER_CHANNEL).map((s) => s._probe);
  return `- ${c.name}: ${p.map((r) => r?.error || (r?.status ? `HTTP ${r.status} (${r.stage})` : r?.stage)).join(' / ')}`;
});

const report = `# Nicht in Omas Liste

Stand: ${new Date().toISOString().slice(0, 16).replace('T', ' ')} UTC, getestet von einem deutschen Anschluss.
In der Liste: **${out.channels.length} Sender**.
${section('Grenzfälle: nur über eine nackte IP-Adresse', grenz)}${grenz.length ? '\nOb der Server dem Sender selbst gehört, ist nicht erkennbar. Zum Freischalten die ID in `rules.mjs` unter `ALLOW_BARE_IP` eintragen und `node playlist/curate.mjs --force` laufen lassen.\n' : ''}${section('Nur über fremde Server (Weiterverbreitung, nicht der Sender selbst)', fremd)}${section('Bezahlsender, eingestellt oder ohne Adresse', pay)}${section('Trotz Störung im Test behalten (wichtige Sender oder kurdische Gruppe)', despite)}${section('Gerade nicht erreichbar (kommt beim nächsten Lauf evtl. dazu)', dead)}${section('Nicht türkischsprachig (aus der Türkei-Liste)', lang)}`;

const existing = await readJsonIfExists(OUT);
if (existing && !force) {
  const oldIds = new Set(existing.channels.map((c) => c.id));
  const newIds = new Set(out.channels.map((c) => c.id));
  console.log('channels.json existiert schon und wird nicht überschrieben (mit --force schon).');
  console.log('Neu verfügbar:', out.channels.filter((c) => !oldIds.has(c.id)).map((c) => c.name).join(', ') || '-');
  console.log('Nicht mehr verfügbar:', existing.channels.filter((c) => !newIds.has(c.id)).map((c) => c.name).join(', ') || '-');
} else {
  await writeFile(OUT, JSON.stringify(out, null, 2) + '\n');
  log(`channels.json geschrieben: ${out.channels.length} Sender`);
}
await writeFile(REPORT, report);
const per = Object.fromEntries(GROUPS.map((g) => [g.id, out.channels.filter((c) => c.groups.includes(g.id)).length]));
log('Pro Gruppe:', JSON.stringify(per), `| Grenzfälle ${grenz.length}, fremd ${fremd.length}, tot ${dead.length}, trotz Störung behalten ${despite.length}`);
