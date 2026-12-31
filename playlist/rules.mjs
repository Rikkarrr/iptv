// Auswahlregeln. Hier wird entschieden, was in Omas Liste darf.

export const GROUPS = [
  // Reihenfolge = Reihenfolge in der Senderliste (Kurdisch zuerst, Omas Wunsch)
  { id: 'ku', name: { de: 'Kurdisch', tr: 'Kürtçe', ku: 'Kurdî' }, firstNum: 201 },
  { id: 'tr', name: { de: 'Türkisch', tr: 'Türkçe', ku: 'Tirkî' }, firstNum: 1 },
  { id: 'sy', name: { de: 'Syrien', tr: 'Suriye', ku: 'Sûriye' }, firstNum: 301 },
  { id: 'de', name: { de: 'Deutsch', tr: 'Almanca', ku: 'Almanî' }, firstNum: 401 },
];

// Woher die Kandidaten kommen (die Listen aus github.com/iptv-org/iptv)
export const SOURCES = [
  { list: 'countries/tr', group: 'tr' },
  { list: 'languages/kur', group: 'ku' },
  { list: 'countries/sy', group: 'sy' },
];

// Deutsch: nur diese Sender, über die Server der Sender selbst.
export const DE_CHANNELS = [
  'DasErste.de', 'ZDF.de', '3sat.de', 'arte.de', 'phoenix.de', 'tagesschau24.de',
  'ZDFneo.de', 'ZDFinfo.de', 'KiKA.de', 'ARDalpha.de', 'WDRFernsehen.de', 'NDRFernsehen.de',
  'BRFernsehen.de', 'hrfernsehen.de', 'MDRFernsehen.de', 'rbbFernsehen.de',
  'SWRFernsehenBadenWurttemberg.de', 'SWRFernsehenRheinlandPfalz.de', 'SRFernsehen.de',
  'RadioBremenFernsehen.de', 'WeltderWunderTV.de', 'BibelTV.de', 'VolksmusikTV.de',
  'DeluxeMusic.de', 'Parlamentsfernsehen1.de',
];

// Reihenfolge: diese Sender stehen in ihrer Gruppe vorne (in dieser Reihenfolge).
export const PRIORITY = {
  tr: [
    'TRT1.tr', 'KanalD.tr', 'ATV.tr', 'ShowTV.tr', 'StarTV.tr', 'NOW.tr', 'TV8.tr', 'Kanal7.tr',
    'BeyazTV.tr', '360.tr', 'ShowTurk.tr', 'EuroD.tr', 'EuroStar.tr', 'Kanal7Avrupa.tr', 'TRTTurk.tr',
    'TRTHaber.tr', 'AHaber.tr', 'NTV.tr', 'CNNTurk.tr', 'HaberturkTV.tr', 'HaberGlobal.tr', 'HalkTV.tr',
    'SozcuTV.tr', 'Tele1.tr', 'TGRTHaber.tr', '24TV.tr', 'TV4.tr', 'BloombergHT.tr',
    'TRT2.tr', 'TRTBelgesel.tr', 'TRTAvaz.tr', 'TRTCocuk.tr', 'TRTDiyanetCocuk.tr', 'MinikaCocuk.tr',
    'MinikaGo.tr', 'TRTMuzik.tr', 'KralPopTV.tr', 'PowerTurkTV.tr', 'Number1TV.tr', 'DreamTurk.tr',
    'DiyanetTV.tr', 'SemerkandTV.tr', 'LalegulTV.tr', 'TRTSpor.tr', 'TRTSporYildiz.tr', 'ASpor.tr',
    'HTSporTV.tr', 'TJKTV.tr', 'TBMMTV.tr',
  ],
  ku: [
    'MedyaHaber.tr', // Omas Wunsch: ganz vorne
    'RudawTV.iq', 'Kurdistan24.iq', 'ZagrosTV.iq', 'Kurdsat.iq', 'KurdsatNews.iq', 'RonahiTV.sy', 'SterkTV.be',
    'RojavaTV.sy', 'TRTKurdi.tr', 'ZarokTV.tr', 'x.ZarokTVSorani', 'WaarTV.iq', 'Channel8.iq', 'NRTTV.iq',
    'KurdistanTV.iq', 'MedMuzik.tr', 'CiraTV.de', 'JinTV.nl', 'KomalaTV.se', 'PayamTV.iq', 'WelatTV.sy',
    'KurdMaxSorani.iq', 'KurdMaxKurmanci.iq', 'x.KurdMaxBadini', 'KurdMaxShow.iq', 'KurdMaxMusic.iq',
    'GaliKurdistan.iq', 'SpedaTV.iq', 'KNNChannel.iq', 'KirkukTV.iq', 'x.KhakTV',
    'x.Kurd7TV', 'x.SoranEntertainment', 'x.RanyaTV', 'x.SharTV', 'x.REDTV', 'x.KidCoTV',
    'x.AshtiQuranTV', 'x.IMKQuranTV',
  ],
  sy: [
    'SyriaTV.sy', 'AlSouriyaTV.sy', 'HalabTodayTV.sy', 'AlikhbariaSyria.sy', 'Althania.sy', 'Prime.sy',
    'RojavaTV.sy', 'RonahiTV.sy', 'WelatTV.sy',
  ],
  de: DE_CHANNELS,
};

// Kategorie-Reihenfolge für alle übrigen Sender einer Gruppe
export const CATEGORY_ORDER = ['General', 'Entertainment', 'News', 'Kids', 'Music', 'Religious'];

// Server, die nur weiterverbreiten oder umleiten (nicht der Sender selbst)
export const DENY_HOSTS = [
  '*.antik.sk', '*.hopslan.com', '*.omxx.net', '*.alwaysdata.net', '*.mangeinde4.lat',
  '*.ayakkabiparti.lol', '*.onrender.com', 'raw.githubusercontent.com', '*.workers.dev',
  'jmp2.uk', '*.cdn-redge.media', '*.anixa.tv',
];

// Bezahlsender oder nicht frei empfangbar
export const DENY_CHANNELS = {
  'BabyTV.uk': 'Bezahlsender',
  'DisneyJr.tr': 'Bezahlsender',
  'FX.tr': 'Bezahlsender',
  'CartoonNetwork.tr': 'Bezahlsender',
  'BBCFirst.uk': 'Bezahlsender',
  'Eurosport1.fr': 'Bezahlsender',
  'Eurosport2.fr': 'Bezahlsender',
  'TivibuSpor.tr': 'Bezahlsender',
};

// Nackte IP-Adressen: standardmäßig gesperrt. Hier eintragen, was du trotzdem willst:
// z. B. 'CNNTurk.tr': true
export const ALLOW_BARE_IP = {
  'MedMuzik.tr': true, // ausdrücklich gewünscht (kurdische Liste komplett)
};

// In diesen Gruppen bleiben alle Sender drin, auch wenn sie im Test gerade gestört sind
// (sie stehen dann am Ende der Gruppe). Gewünscht: "alle kurdischen Sender".
export const KEEP_ALL_GROUPS = ['ku'];

// iptv-org-Sender, die in keiner der Quell-Listen stehen (z. B. falsche Sprachangabe)
export const EXTRA_IDS = {
  'ZagrosTV.iq': 'ku', // kurdisch (KDP), bei iptv-org als arabisch markiert
};

// Zusätzliche Adressen, die nicht in iptv-org stehen. Nur eigene Domains der Sender oder
// deren Streaming-Anbieter (keine Weiterverbreiter). Gefunden in kurdischen Community-Listen,
// geprüft am 31.12.2026. Mit bestehender iptv-org-ID: Ersatz-Adressen; mit "x."-ID: neuer Sender.
export const EXTRA_STREAMS = [
  { id: 'x.ZarokTVSorani', name: 'Zarok TV Soranî', group: 'ku', logo: 'https://i.imgur.com/o0eevnb.png',
    urls: ['https://zindisorani.zaroktv.com.tr/hls/stream.m3u8', 'https://zindisorani.zaroktv.com.tr/hls/0/stream.m3u8'] },
  { id: 'x.Kurd7TV', name: 'Kurd7 TV', group: 'ku', urls: ['http://avrstream.com:1935/live/Kurd7HD/playlist.m3u8'] },
  { id: 'x.SoranEntertainment', name: 'Soran Entertainment', group: 'ku',
    urls: ['http://avrstream.com:1935/live/SoranEntertainment/playlist.m3u8'] },
  { id: 'x.RanyaTV', name: 'Ranya TV', group: 'ku', urls: ['https://ranyatv.avrstream.com/RanyaTV/tracks-v1a1/playlist.m3u8'] },
  { id: 'x.SharTV', name: 'Shar TV', group: 'ku', urls: ['http://avrstream.com:1935/live/SHARTV/playlist.m3u8'] },
  { id: 'x.REDTV', name: 'RED TV', group: 'ku', urls: ['http://avrstream.com:1935/live/REDTV/playlist.m3u8'] },
  { id: 'x.KidCoTV', name: 'KidCo TV', group: 'ku', urls: ['http://avrstream.com:1935/live/kidcohd/playlist.m3u8'] },
  { id: 'x.AshtiQuranTV', name: 'Ashti Quran TV', group: 'ku', urls: ['http://avrstream.com:1935/live/AshtiTV/playlist.m3u8'] },
  { id: 'x.IMKQuranTV', name: 'IMK Quran TV', group: 'ku', urls: ['http://avrstream.com:1935/live/IMKQURANHD/playlist.m3u8'] },
  { id: 'AfarinTV.iq', urls: ['http://afarintv.flashmediacast.com:1935/afarinTV/livestream/playlist.m3u8',
    'http://afarintv2.flashmediacast.com:1935/afarinTV/livestream/playlist.m3u8'] },
  { id: 'EmanTv.iq', urls: ['http://avrstream.com:1935/live/emantv/playlist.m3u8'] },
  { id: 'WaarTV.iq', urls: ['https://live.kwikmotion.com/waarmedialive/waarmedia.smil/playlist.m3u8'] },
  { id: 'KirkukTV.iq', group: 'ku', urls: ['https://live.kirkuklive.live/hls/stream/index.m3u8'] },
  { id: 'x.KhakTV', name: 'Khak TV', group: 'ku', urls: ['http://bblserver.ddns.net:1935/stream/khakhd/playlist.m3u8'] },

  // --- Auf ausdrücklichen Wunsch (31.12.2026): Speda, KurdMax, GK, KNN, NRT ---
  // Quellen: kurdtvs.net/iptv.php und die Player von kurdin.net. KurdMax verlangt die eigene Webseite als Referer.
  // Nicht alle Adressen gehören sicher dem Sender (Speda: ettehadlive/spedanet, NRT: bozztv, KNN: kurdlive.xyz).
  { id: 'KurdMaxSorani.iq', group: 'ku', ref: 'https://kurdmax.tv/',
    urls: ['https://stream.kurdmax.tv/app/kurdmax-sorani1/ts:playlist.m3u8'] },
  { id: 'KurdMaxKurmanci.iq', group: 'ku', ref: 'https://kurdmax.tv/',
    urls: ['https://stream.kurdmax.tv/app/kurdmax-kurmanji2/ts:playlist.m3u8'] },
  { id: 'x.KurdMaxBadini', name: 'KurdMax Badînî', group: 'ku', ref: 'https://kurdmax.tv/',
    urls: ['https://6476e46b58f91.streamlock.net/liveTrans/KurdmaxBadine0!/playlist.m3u8'] },
  { id: 'KurdMaxShow.iq', group: 'ku', ref: 'https://kurdmax.tv/',
    urls: ['https://stream.kurdmaxshow.tv/app/kurdmaxshow-sorani/llhls.m3u8',
      'https://6476e46b58f91.streamlock.net/liveTrans/SHOW2/playlist.m3u8'] },
  { id: 'KurdMaxMusic.iq', group: 'ku', ref: 'https://kurdmax.tv/',
    urls: ['https://6476e46b58f91.streamlock.net/music/livestream/playlist.m3u8'] },
  { id: 'GaliKurdistan.iq', group: 'ku', urls: ['https://live.host247.net/gk/gksat/playlist.m3u8'] },
  { id: 'SpedaTV.iq', group: 'ku',
    urls: ['https://s1.ettehadlive.com/live/79/playlist.m3u8', 'https://spedanet.store/upload/images/spedahd.m3u8'] },
  { id: 'KNNChannel.iq', group: 'ku', urls: ['https://silicon.kurdlive.xyz/live/knnHD/playlist.m3u8'] },
  { id: 'NRTTV.iq', urls: ['https://live20.bozztv.com/giatv/giatv-nrt/nrt/chunks.m3u8'] },
  // Omas Wunsch (31.12.2026). Offizielle Seite zeigt YouTube; derselbe Verteiler wie Stêrk/Ronahi.
  { id: 'MedyaHaber.tr', group: 'ku', urls: ['https://hlspackager.akamaized.net/live/DB/MEDYA_HABER/HLS/MEDYA_HABER.m3u8'] },
];

// Sprachen, die in die türkische Gruppe dürfen (iptv-org-Sprachcodes)
export const TR_LANGUAGES = ['tur'];
export const KU_LANGUAGES = ['kur', 'kmr', 'ckb', 'sdh', 'lki'];
