// Testet die fertige Liste (site/channels.json) von diesem Anschluss aus.
// Aufruf: node playlist/check.mjs [--all]   (--all: auch alle Ersatz-Adressen)
import { writeFile } from 'node:fs/promises';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';
import { readJsonIfExists, probe, mapLimit, hostOf, hostMatches } from './lib.mjs';

const here = dirname(fileURLToPath(import.meta.url));
const all = process.argv.includes('--all');
const list = await readJsonIfExists(join(here, '..', 'site', 'channels.json'));
const curation = await readJsonIfExists(join(here, 'channels.json'));
if (!list || !curation) throw new Error('Erst curate.mjs und build.mjs laufen lassen.');

// 1. Nur erlaubte Server?
const allowById = new Map(curation.channels.map((c) => [c.id, c.allowHosts || []]));
const foreign = [];
for (const c of list.channels) {
  for (const s of c.streams) {
    const host = hostOf(s.url);
    if (!(allowById.get(c.id) || []).some((p) => hostMatches(host, p))) foreign.push(`${c.name}: ${host}`);
  }
}

// 2. Streams bis zum ersten Videosegment testen
const jobs = list.channels.flatMap((c) => (all ? c.streams : c.streams.slice(0, 1)).map((s, i) => ({ c, s, i })));
const t0 = Date.now();
const res = await mapLimit(jobs, 20, ({ s }) => probe(s, { timeoutMs: 10000 }));
const okChannels = new Set();
jobs.forEach((j, k) => { if (res[k].ok) okChannels.add(j.c.id); });

const groups = list.groups.map((g) => {
  const members = list.channels.filter((c) => c.groups[0] === g.id);
  const bad = members.filter((c) => !okChannels.has(c.id));
  return { g, members, bad };
});
const total = list.channels.length;
const ok = okChannels.size;
const lines = [
  `# Sendertest`,
  ``,
  `Stand: ${new Date().toISOString().slice(0, 16).replace('T', ' ')} UTC, Dauer ${((Date.now() - t0) / 1000).toFixed(0)} s`,
  ``,
  `**${ok} von ${total} Sendern liefern Video (${((100 * ok) / total).toFixed(0)} %).**`,
  ``,
  `| Gruppe | gut | gesamt | gerade gestört |`,
  `|---|---|---|---|`,
  ...groups.map(({ g, members, bad }) =>
    `| ${g.name.de} | ${members.length - bad.length} | ${members.length} | ${bad.map((c) => c.name).join(', ') || '-'} |`),
  ``,
  foreign.length ? `**Fremde Server gefunden:**\n${foreign.map((f) => `- ${f}`).join('\n')}` : 'Fremde Server: keine.',
  ``,
];
await writeFile(join(here, 'sendertest.md'), lines.join('\n'));
console.log(lines.join('\n'));
if (foreign.length) process.exitCode = 2;
