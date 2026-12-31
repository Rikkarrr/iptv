// Gemeinsame Bausteine: iptv-org-Daten laden, M3U lesen, Server-Regeln, Stream-Test.
import { readFile } from 'node:fs/promises';
import { spawn } from 'node:child_process';

export const API = 'https://iptv-org.github.io/api';
export const LISTS = 'https://iptv-org.github.io/iptv';
export const DEFAULT_UA =
  'Mozilla/5.0 (Linux; Android 14; Google TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Safari/537.36';

export async function fetchJson(url, { timeoutMs = 60000 } = {}) {
  const res = await fetch(url, { signal: AbortSignal.timeout(timeoutMs) });
  if (!res.ok) throw new Error(`${url}: HTTP ${res.status}`);
  return res.json();
}

export async function fetchText(url, { timeoutMs = 60000 } = {}) {
  const res = await fetch(url, { signal: AbortSignal.timeout(timeoutMs) });
  if (!res.ok) throw new Error(`${url}: HTTP ${res.status}`);
  return res.text();
}

export async function readJsonIfExists(path) {
  try {
    return JSON.parse(await readFile(path, 'utf8'));
  } catch (e) {
    if (e.code === 'ENOENT') return null;
    throw e;
  }
}

/** Liest eine iptv-org-M3U: [{id, channel, feed, name, logo, category, url, ua, ref}] */
export function parseM3u(text) {
  const out = [];
  let cur = null;
  for (const raw of text.split('\n')) {
    const line = raw.trim();
    if (line.startsWith('#EXTINF')) {
      const attrs = {};
      for (const m of line.matchAll(/([a-z-]+)="([^"]*)"/g)) attrs[m[1]] = m[2];
      const id = attrs['tvg-id'] || '';
      const [channel, feed = null] = id.split('@');
      cur = {
        id,
        channel: channel || null,
        feed,
        name: line.slice(line.lastIndexOf(',') + 1).trim(),
        logo: attrs['tvg-logo'] || null,
        category: attrs['group-title'] || null,
        ua: attrs['http-user-agent'] || null,
        ref: attrs['http-referrer'] || null,
      };
    } else if (cur && /^https?:\/\//i.test(line)) {
      out.push({ ...cur, url: line });
      cur = null;
    }
  }
  return out;
}

/** "TRT 1 (1440p) [Geo-blocked]" -> "TRT 1" */
export function cleanName(name) {
  return name
    .replace(/\s*\[[^\]]*\]/g, '')
    .replace(/\s*\((\d{3,4}[pi]|SD|HD)\)/gi, '')
    .replace(/\s+/g, ' ')
    .trim();
}

export function hostOf(url) {
  try {
    return new URL(url).hostname.toLowerCase();
  } catch {
    return '';
  }
}

/** Passt ein Host auf ein Muster? "*.akamaized.net" erlaubt Unterdomains. */
export function hostMatches(host, pattern) {
  host = host.toLowerCase();
  pattern = pattern.toLowerCase();
  if (pattern.startsWith('*.')) {
    const base = pattern.slice(2);
    return host === base || host.endsWith('.' + base);
  }
  return host === pattern;
}

export function isBareIp(host) {
  return /^\d{1,3}(\.\d{1,3}){3}$/.test(host) || host.includes(':');
}

const QUALITY_RE = /(\d{3,4})[pi]/;
export function qualityRank(q) {
  const m = QUALITY_RE.exec(q || '');
  if (!m) return 720; // unbekannt: in der Mitte einsortieren
  const v = Number(m[1]);
  return v > 1080 ? 1080 : v; // Stick zeigt max. 1080p, mehr bringt nichts
}

/** Läuft fn für alle Elemente mit höchstens `limit` gleichzeitig. */
export async function mapLimit(items, limit, fn) {
  const results = new Array(items.length);
  let next = 0;
  async function worker() {
    while (next < items.length) {
      const i = next++;
      results[i] = await fn(items[i], i);
    }
  }
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, worker));
  return results;
}

const CURL_ERRORS = {
  6: 'Server unbekannt', 7: 'keine Verbindung', 28: 'Zeitüberschreitung', 35: 'TLS-Fehler',
  52: 'leere Antwort', 56: 'Verbindung abgebrochen', 60: 'Zertifikat ungültig',
};

/**
 * Holt den Anfang einer Adresse mit curl. Manche Sender-Server blocken den
 * HTTP-Client von Node.js, curl verhält sich eher wie ein Player.
 */
function getStart(url, stream, timeoutMs, maxBytes, { range = false } = {}) {
  const marker = '\n__CURL__';
  const args = [
    '-s', '-L', '--compressed', '--max-time', String(Math.ceil(timeoutMs / 1000)),
    '-A', stream.ua || DEFAULT_UA, '-o', '-', '-w', `${marker}%{http_code} %{url_effective}`,
  ];
  if (stream.ref) args.push('-e', stream.ref);
  if (range) args.push('-r', `0-${maxBytes - 1}`);
  args.push(url);
  return new Promise((resolve, reject) => {
    const p = spawn('curl', args, { windowsHide: true });
    const chunks = [];
    p.stdout.on('data', (d) => chunks.push(d));
    p.on('error', reject);
    p.on('close', (code) => {
      const all = Buffer.concat(chunks);
      const at = all.lastIndexOf(marker);
      const tail = at >= 0 ? all.subarray(at + marker.length).toString() : '000 ' + url;
      const [status, finalUrl] = [Number(tail.slice(0, 3)), tail.slice(4) || url];
      const buf = (at >= 0 ? all.subarray(0, at) : all).subarray(0, maxBytes);
      if (code && !(status >= 200 && status < 300 && buf.length)) {
        const err = new Error(CURL_ERRORS[code] || `curl ${code}`);
        err.curl = true;
        return reject(err);
      }
      resolve({ res: { ok: status >= 200 && status < 300, status }, buf, finalUrl });
    });
  });
}

function firstUri(playlist) {
  for (const line of playlist.split('\n')) {
    const l = line.trim();
    if (l && !l.startsWith('#')) return l;
  }
  return null;
}

/**
 * Testet einen Stream bis zum ersten Videosegment.
 * Ergebnis: { ok, type: 'hls'|'ts'|null, stage, status, error }
 */
export async function probe(stream, { timeoutMs = 10000 } = {}) {
  const r = { ok: false, type: null, stage: 'playlist', status: null, error: null };
  try {
    let { res, buf, finalUrl } = await getStart(stream.url, stream, timeoutMs, 256 * 1024);
    r.status = res.status;
    if (!res.ok) return r;
    let text = buf.toString('utf8');
    if (!text.trimStart().startsWith('#EXTM3U')) {
      // Kein HLS: direkter MPEG-TS-Stream (Sync-Byte 0x47)?
      if (buf[0] === 0x47) return { ...r, ok: true, type: 'ts', stage: 'done' };
      return { ...r, error: 'keine Wiedergabeliste' };
    }
    r.type = 'hls';
    // Master-Playlist: eine Variante öffnen
    for (let depth = 0; depth < 2 && text.includes('#EXT-X-STREAM-INF'); depth++) {
      r.stage = 'variante';
      const uri = firstUri(text);
      if (!uri) return { ...r, error: 'keine Variante' };
      ({ res, buf, finalUrl } = await getStart(new URL(uri, finalUrl).href, stream, timeoutMs, 256 * 1024));
      r.status = res.status;
      if (!res.ok) return r;
      text = buf.toString('utf8');
    }
    r.stage = 'segment';
    const seg = firstUri(text);
    if (!seg) return { ...r, error: 'keine Segmente' };
    ({ res } = await getStart(new URL(seg, finalUrl).href, stream, timeoutMs, 32 * 1024, { range: true }));
    r.status = res.status;
    if (!res.ok) return r;
    return { ...r, ok: true, stage: 'done' };
  } catch (e) {
    r.error = e.message;
    return r;
  }
}
