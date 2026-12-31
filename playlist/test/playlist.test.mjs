import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseM3u, cleanName, hostMatches, isBareIp, qualityRank, mapLimit } from '../lib.mjs';
import { buildList, toM3u } from '../build.mjs';

test('parseM3u liest Attribute, Kennungen und Adresse', () => {
  const m3u = [
    '#EXTM3U',
    '#EXTINF:-1 tvg-id="TRT1.tr@HD" tvg-logo="https://x/l.png" http-referrer="https://r/" http-user-agent="UA/1" group-title="General",TRT 1 (1440p)',
    '#EXTVLCOPT:http-referrer=https://r/',
    'https://tv-trt1.medya.trt.com.tr/master.m3u8',
    '#EXTINF:-1 tvg-id="" group-title="News",Ohne ID',
    'http://example.com/a.m3u8',
  ].join('\r\n');
  const e = parseM3u(m3u);
  assert.equal(e.length, 2);
  assert.deepEqual(
    { channel: e[0].channel, feed: e[0].feed, ua: e[0].ua, ref: e[0].ref, url: e[0].url, name: e[0].name },
    { channel: 'TRT1.tr', feed: 'HD', ua: 'UA/1', ref: 'https://r/', url: 'https://tv-trt1.medya.trt.com.tr/master.m3u8', name: 'TRT 1 (1440p)' });
  assert.equal(e[1].channel, null);
});

test('cleanName entfernt Qualität und Hinweise', () => {
  assert.equal(cleanName('TRT 1 (1440p) [Geo-blocked]'), 'TRT 1');
  assert.equal(cleanName('Kanal 7 [Not 24/7]'), 'Kanal 7');
  assert.equal(cleanName('Prime (Syria) (1080p)'), 'Prime (Syria)');
});

test('hostMatches mit und ohne Platzhalter', () => {
  assert.ok(hostMatches('dash4.antik.sk', '*.antik.sk'));
  assert.ok(hostMatches('antik.sk', '*.antik.sk'));
  assert.ok(!hostMatches('notantik.sk', '*.antik.sk'));
  assert.ok(hostMatches('Mcdn.NDR.de', 'mcdn.ndr.de'));
  assert.ok(!hostMatches('x.mcdn.ndr.de', 'mcdn.ndr.de'));
});

test('isBareIp erkennt IPv4 und IPv6', () => {
  assert.ok(isBareIp('85.117.61.84'));
  assert.ok(isBareIp('2001:db8::1'));
  assert.ok(!isBareIp('tv-trt1.medya.trt.com.tr'));
});

test('qualityRank deckelt bei 1080p', () => {
  assert.equal(qualityRank('1440p'), 1080);
  assert.equal(qualityRank('720p'), 720);
  assert.equal(qualityRank(null), 720);
});

test('mapLimit hält die Reihenfolge und die Grenze ein', async () => {
  let running = 0, peak = 0;
  const out = await mapLimit([5, 1, 3, 2], 2, async (x) => {
    running++; peak = Math.max(peak, running);
    await new Promise((r) => setTimeout(r, x));
    running--;
    return x * 10;
  });
  assert.deepEqual(out, [50, 10, 30, 20]);
  assert.equal(peak, 2);
});

const curation = {
  groups: [{ id: 'tr', name: { de: 'Türkisch' } }, { id: 'ku', name: { de: 'Kurdisch' } }],
  channels: [
    { id: 'A.tr', num: 1, name: 'A', groups: ['tr'], feed: 'HD', allowHosts: ['a.example', '*.cdn.example'], types: {} },
    { id: 'B.tr', num: 2, name: 'B', groups: ['tr', 'ku'], allowHosts: ['b.example'] },
    { id: 'C.tr', num: 3, name: 'C', groups: ['tr'], allowHosts: ['c.example'], enabled: false },
    { id: 'D.tr', num: 4, name: 'D', groups: ['tr'], allowHosts: ['d.example'] },
  ],
};

test('buildList nimmt nur erlaubte Server und sortiert Haupt-Feed vor Qualität', () => {
  const api = [
    { channel: 'A.tr', feed: 'SD', url: 'https://x.cdn.example/sd.m3u8', quality: '1080p' },
    { channel: 'A.tr', feed: 'HD', url: 'https://a.example/hd.m3u8', quality: '720p', user_agent: 'UA', referrer: 'R' },
    { channel: 'A.tr', feed: 'HD', url: 'https://dash4.antik.sk/a.m3u8', quality: '1080p' },
    { channel: 'A.tr', feed: 'HD', url: 'https://new.example/a.m3u8', quality: '1080p' },
    { channel: 'B.tr', feed: 'SD', url: 'https://b.example/live', quality: null },
    { channel: 'C.tr', feed: 'SD', url: 'https://c.example/c.m3u8' },
  ];
  const { list, warnings } = buildList(curation, api, null);
  assert.deepEqual(list.channels.map((c) => c.id), ['A.tr', 'B.tr']);
  const a = list.channels[0];
  assert.deepEqual(a.streams.map((s) => s.url), ['https://a.example/hd.m3u8', 'https://x.cdn.example/sd.m3u8']);
  assert.deepEqual([a.streams[0].ua, a.streams[0].ref, a.streams[0].type], ['UA', 'R', 'hls']);
  assert.equal(list.channels[1].streams[0].type, 'auto');
  assert.ok(!warnings.some((w) => w.includes('dash4.antik.sk')), 'gesperrte Server nicht melden');
  assert.ok(warnings.some((w) => w.includes('new.example')), 'neue Server melden');
  assert.ok(warnings.some((w) => w.startsWith('D:')));
});

test('buildList behält die letzte Adresse, wenn ein Sender kurz fehlt', () => {
  const previous = { channels: [{ id: 'D.tr', streams: [{ url: 'https://d.example/old.m3u8', type: 'hls' }] }] };
  const { list } = buildList(curation, [], previous);
  const d = list.channels.find((c) => c.id === 'D.tr');
  assert.equal(d.stale, true);
  assert.equal(d.streams[0].url, 'https://d.example/old.m3u8');
  assert.equal(list.channels.length, 1);
});

test('toM3u schreibt Kennungen für VLC', () => {
  const { list } = buildList(curation, [
    { channel: 'A.tr', feed: 'HD', url: 'https://a.example/hd.m3u8', user_agent: 'UA', referrer: 'R' },
  ], null);
  const m3u = toM3u(list);
  assert.match(m3u, /^#EXTM3U\n#EXTINF:-1 tvg-id="A.tr" tvg-chno="1".*group-title="Türkisch",A\n#EXTVLCOPT:http-referrer=R\n#EXTVLCOPT:http-user-agent=UA\nhttps:\/\/a.example\/hd.m3u8\n$/);
});

test('buildList übernimmt Zusatz-Adressen (static) hinter den iptv-org-Adressen', () => {
  const cur = {
    groups: curation.groups,
    channels: [
      { id: 'x.Neu', num: 230, name: 'Neu', groups: ['ku'], allowHosts: ['n.example'], static: ['https://n.example/a.m3u8'] },
      { id: 'A.tr', num: 1, name: 'A', groups: ['tr'], allowHosts: ['a.example', 'z.example'], static: ['http://z.example/live/playlist.m3u8'] },
    ],
  };
  const { list } = buildList(cur, [{ channel: 'A.tr', feed: 'HD', url: 'https://a.example/hd.m3u8' }], null);
  assert.deepEqual(list.channels.map((c) => c.id), ['A.tr', 'x.Neu']);
  assert.deepEqual(list.channels[0].streams.map((s) => s.url), ['https://a.example/hd.m3u8', 'http://z.example/live/playlist.m3u8']);
  assert.equal(list.channels[1].streams[0].type, 'hls');
});

test('buildList gibt den Referer von Zusatz-Adressen weiter', () => {
  const cur = { groups: curation.groups, channels: [
    { id: 'x.R', num: 250, name: 'R', groups: ['ku'], allowHosts: ['r.example'], static: [{ url: 'https://r.example/a.m3u8', ref: 'https://r.example/' }] },
  ] };
  const { list } = buildList(cur, [], null);
  assert.equal(list.channels[0].streams[0].ref, 'https://r.example/');
});
