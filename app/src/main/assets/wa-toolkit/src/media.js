'use strict';
// Getting media in (base64 / URL / uploaded file), converting it to what WhatsApp
// wants (ffmpeg, optional) and saving what arrives.

const fs = require('fs');
const path = require('path');
const dns = require('dns').promises;
const net = require('net');
const { spawn } = require('child_process');
const { UserError } = require('./jid');

const MAX_MEDIA_BYTES = 100 * 1024 * 1024;

const MIME_BY_EXT = {
  jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png', gif: 'image/gif', webp: 'image/webp',
  mp4: 'video/mp4', mov: 'video/quicktime', mkv: 'video/x-matroska', webm: 'video/webm', '3gp': 'video/3gpp', avi: 'video/x-msvideo',
  mp3: 'audio/mpeg', ogg: 'audio/ogg; codecs=opus', opus: 'audio/ogg; codecs=opus', m4a: 'audio/mp4', aac: 'audio/aac', wav: 'audio/wav', amr: 'audio/amr',
  pdf: 'application/pdf', doc: 'application/msword', docx: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  xls: 'application/vnd.ms-excel', xlsx: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  ppt: 'application/vnd.ms-powerpoint', pptx: 'application/vnd.openxmlformats-officedocument.presentationml.presentation',
  txt: 'text/plain', csv: 'text/csv', json: 'application/json', zip: 'application/zip', apk: 'application/vnd.android.package-archive', vcf: 'text/vcard',
};
const EXT_BY_MIME = {};
for (const [e, m] of Object.entries(MIME_BY_EXT)) { const b = m.split(';')[0]; if (!EXT_BY_MIME[b] || ['jpg', 'mp4', 'mp3', 'ogg', 'm4a'].includes(e)) EXT_BY_MIME[b] = e; }

const extOf = (name) => path.extname(String(name || '')).slice(1).toLowerCase();
const mimeFromName = (name) => MIME_BY_EXT[extOf(name)] || null;
const extFromMime = (mime) => EXT_BY_MIME[String(mime || '').split(';')[0].trim().toLowerCase()] || 'bin';

function sniff(buf) {
  if (!buf || buf.length < 12) return null;
  const h = buf.subarray(0, 12);
  if (h[0] === 0xff && h[1] === 0xd8) return 'image/jpeg';
  if (h.toString('latin1', 1, 4) === 'PNG') return 'image/png';
  if (h.toString('latin1', 0, 3) === 'GIF') return 'image/gif';
  if (h.toString('latin1', 0, 4) === 'RIFF') {
    const k = h.toString('latin1', 8, 12);
    if (k === 'WEBP') return 'image/webp';
    if (k === 'WAVE') return 'audio/wav';
    if (k === 'AVI ') return 'video/x-msvideo';
  }
  if (h[0] === 0x1a && h[1] === 0x45 && h[2] === 0xdf && h[3] === 0xa3) return 'video/webm';
  if (h.toString('latin1', 0, 4) === 'fLaC') return 'audio/flac';
  if (h.toString('latin1', 0, 5) === '#!AMR') return 'audio/amr';
  if (h.toString('latin1', 0, 4) === 'OggS') return 'audio/ogg; codecs=opus';
  if (h.toString('latin1', 4, 8) === 'ftyp') {
    const brand = h.toString('latin1', 8, 12);
    if (brand === 'M4A ' || brand === 'M4B ') return 'audio/mp4';
    if (brand === 'qt  ') return 'video/quicktime';
    return 'video/mp4';
  }
  if (h.toString('latin1', 0, 4) === '%PDF') return 'application/pdf';
  if (h.toString('latin1', 0, 3) === 'ID3' || (h[0] === 0xff && (h[1] & 0xe0) === 0xe0)) return 'audio/mpeg';
  return null;
}

// ── SSRF guard for URL inputs ───────────────────────────────────────
function ipv4Private(a) {
  const [p, q] = a;
  return p === 0 || p === 10 || p === 127 || (p === 100 && q >= 64 && q <= 127) || (p === 169 && q === 254) ||
    (p === 172 && q >= 16 && q <= 31) || (p === 192 && q === 168) || (p === 192 && q === 0) || (p === 198 && (q === 18 || q === 19)) || p >= 224;
}
function ipPrivate(ip) {
  if (net.isIPv4(ip)) return ipv4Private(ip.split('.').map(Number));
  let s = ip.toLowerCase().split('%')[0];
  if (s === '::' || s === '::1') return true;
  const mapped = /^::ffff:(.+)$/.exec(s);
  if (mapped) {
    const rest = mapped[1];
    if (net.isIPv4(rest)) return ipv4Private(rest.split('.').map(Number));
    const g = rest.split(':').map((x) => parseInt(x, 16));
    if (g.length === 2 && g.every(Number.isFinite)) return ipv4Private([g[0] >> 8, g[0] & 255, g[1] >> 8, g[1] & 255]);
    return true;
  }
  if (/^(fc|fd)/.test(s) || /^fe[89ab]/.test(s) || s.startsWith('ff') || s.startsWith('64:ff9b:') || s.startsWith('2002:')) return true;
  return false;
}

async function assertPublicHost(hostname, allowPrivate) {
  if (allowPrivate) return;
  const host = hostname.replace(/^\[|\]$/g, '');
  if (host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.internal')) throw new UserError('That URL points at an internal address.', 'URL_BLOCKED');
  const addrs = net.isIP(host) ? [{ address: host }] : await dns.lookup(host, { all: true }).catch(() => { throw new UserError('Could not resolve the media URL.', 'URL_UNRESOLVABLE'); });
  if (!addrs.length || addrs.some((a) => ipPrivate(a.address))) throw new UserError('That URL points at an internal address.', 'URL_BLOCKED');
}

async function fetchBuffer(urlStr, { allowPrivate = false, maxBytes = MAX_MEDIA_BYTES, timeoutMs = 45000 } = {}) {
  let url;
  for (let hop = 0; hop < 4; hop++) {
    try { url = new URL(urlStr); } catch { throw new UserError('Invalid media URL.'); }
    if (!/^https?:$/.test(url.protocol)) throw new UserError('Media URL must be http or https.');
    await assertPublicHost(url.hostname, allowPrivate);
    const res = await fetch(url, { redirect: 'manual', signal: AbortSignal.timeout(timeoutMs) }).catch((e) => { throw new UserError(`Could not download the media: ${e.message}`, 'URL_FETCH_FAILED', 502); });
    if (res.status >= 300 && res.status < 400 && res.headers.get('location')) { urlStr = new URL(res.headers.get('location'), url).toString(); continue; }
    if (!res.ok) throw new UserError(`Media URL answered ${res.status}.`, 'URL_FETCH_FAILED', 502);
    const len = Number(res.headers.get('content-length') || 0);
    if (len > maxBytes) throw new UserError('Media is too large.', 'MEDIA_TOO_LARGE', 413);
    const chunks = []; let total = 0;
    for await (const c of res.body) { total += c.length; if (total > maxBytes) throw new UserError('Media is too large.', 'MEDIA_TOO_LARGE', 413); chunks.push(c); }
    return { buffer: Buffer.concat(chunks), mimetype: (res.headers.get('content-type') || '').split(';')[0] || null, fileName: path.basename(url.pathname) || null };
  }
  throw new UserError('Too many redirects.', 'URL_FETCH_FAILED', 502);
}

/** spec: { base64 | dataUrl | url | path (inside data/uploads), mimetype?, fileName? } */
async function resolveInput(spec, cfg) {
  if (!spec || typeof spec !== 'object') throw new UserError('"media" must be an object: { url } | { base64 } | { path }.');
  let buffer, mimetype = spec.mimetype || null, fileName = spec.fileName || null;
  if (spec.base64 || spec.dataUrl) {
    let b64 = spec.base64 || spec.dataUrl;
    const m = /^data:([^;,]+)[^,]*;base64,/i.exec(b64);
    if (m) { mimetype = mimetype || m[1]; b64 = b64.slice(m[0].length); }
    buffer = Buffer.from(b64, 'base64');
  } else if (spec.url) {
    const r = await fetchBuffer(spec.url, { allowPrivate: cfg.allowPrivateUrls });
    buffer = r.buffer; mimetype = mimetype || r.mimetype; fileName = fileName || r.fileName;
  } else if (spec.path) {
    fs.mkdirSync(cfg.uploadsDir, { recursive: true });
    const base = fs.realpathSync(cfg.uploadsDir);
    let real;
    try { real = fs.realpathSync(path.resolve(base, String(spec.path))); } catch { throw new UserError('File not found in the uploads folder.', 'FILE_NOT_FOUND', 404); }
    if (real !== base && !real.startsWith(base + path.sep)) throw new UserError('Files can only be read from the uploads folder.', 'PATH_BLOCKED', 403);
    if (fs.statSync(real).size > MAX_MEDIA_BYTES) throw new UserError('Media is too large.', 'MEDIA_TOO_LARGE', 413);
    buffer = fs.readFileSync(real); fileName = fileName || path.basename(real);
  } else throw new UserError('"media" needs one of: url, base64, dataUrl, path.');
  if (!buffer.length) throw new UserError('Media is empty.');
  if (buffer.length > MAX_MEDIA_BYTES) throw new UserError('Media is too large.', 'MEDIA_TOO_LARGE', 413);
  mimetype = (mimetype && mimetype !== 'application/octet-stream' ? mimetype : null) || sniff(buffer) || mimeFromName(fileName) || 'application/octet-stream';
  return { buffer, mimetype, fileName };
}

// ── ffmpeg conversions (used only when installed) ───────────────────
let ffmpegOk;
function hasFfmpeg() {
  if (ffmpegOk === undefined) { try { ffmpegOk = require('child_process').spawnSync('ffmpeg', ['-version']).status === 0; } catch { ffmpegOk = false; } }
  return ffmpegOk;
}
function ffmpeg(input, args, timeoutMs = 120000) {
  return new Promise((resolve, reject) => {
    const p = spawn('ffmpeg', ['-hide_banner', '-loglevel', 'error', '-i', 'pipe:0', ...args, 'pipe:1'], { stdio: ['pipe', 'pipe', 'pipe'] });
    const out = []; let err = '';
    const timer = setTimeout(() => { p.kill('SIGKILL'); reject(new UserError('Media conversion timed out.', 'CONVERT_FAILED', 422)); }, timeoutMs);
    p.stdout.on('data', (d) => out.push(d)); p.stderr.on('data', (d) => { err += d; });
    p.on('error', (e) => { clearTimeout(timer); reject(new UserError(`ffmpeg failed: ${e.message}`, 'CONVERT_FAILED', 422)); });
    p.on('close', (code) => { clearTimeout(timer); code === 0 && out.length ? resolve(Buffer.concat(out)) : reject(new UserError(`Could not convert the media (${err.trim().split('\n').pop() || 'ffmpeg error'}).`, 'CONVERT_FAILED', 422)); });
    p.stdin.on('error', () => {}); p.stdin.end(input);
  });
}

/** Voice notes must be Opus-in-Ogg to play (and show a waveform) on every device. */
const toVoiceNote = (buf) => ffmpeg(buf, ['-vn', '-ac', '1', '-ar', '48000', '-c:a', 'libopus', '-b:a', '32k', '-application', 'voip', '-f', 'ogg']);
/** Normal audio WhatsApp can't play as-is (wav, flac, ...): AAC, which streams through a pipe on every ffmpeg build. */
const toAudioAac = (buf) => ffmpeg(buf, ['-vn', '-c:a', 'aac', '-b:a', '128k', '-f', 'adts']);
/** WhatsApp stickers are 512x512 WebP. */
const toSticker = (buf) => ffmpeg(buf, ['-vf', 'scale=512:512:force_original_aspect_ratio=decrease,pad=512:512:(ow-iw)/2:(oh-ih)/2:color=0x00000000,format=rgba', '-vcodec', 'libwebp', '-lossless', '0', '-q:v', '70', '-f', 'webp']);
/** Videos that WhatsApp can't play natively (webm/mkv/avi/mov) -> H.264/AAC MP4. */
const toMp4 = (buf) => ffmpeg(buf, ['-vf', 'scale=trunc(iw/2)*2:trunc(ih/2)*2', '-c:v', 'libx264', '-pix_fmt', 'yuv420p', '-preset', 'veryfast', '-crf', '28', '-c:a', 'aac', '-movflags', 'frag_keyframe+empty_moov', '-f', 'mp4'], 300000);

// ── saving what arrives ─────────────────────────────────────────────
function saveIncoming(cfg, chat, id, mimetype, fileName, buffer) {
  const dirName = chat.replace(/[^a-z0-9@._-]/gi, '_');
  const dir = path.join(cfg.mediaDir, dirName);
  fs.mkdirSync(dir, { recursive: true, mode: 0o700 });
  let ext = fileName ? extOf(fileName) : '';
  ext = ext && /^[a-z0-9]{1,8}$/.test(ext) ? ext : extFromMime(mimetype);
  const file = `${String(id).replace(/[^a-z0-9_-]/gi, '_')}.${ext}`;
  fs.writeFileSync(path.join(dir, file), buffer, { mode: 0o600 });
  return `${dirName}/${file}`;       // relative to mediaDir
}

function resolveMediaPath(cfg, rel) {
  fs.mkdirSync(cfg.mediaDir, { recursive: true });
  const base = fs.realpathSync(cfg.mediaDir);
  let real;
  try { real = fs.realpathSync(path.resolve(base, rel)); } catch { return null; }
  return real.startsWith(base + path.sep) ? real : null;
}

module.exports = { resolveInput, fetchBuffer, ipPrivate, hasFfmpeg, toVoiceNote, toAudioAac, toSticker, toMp4, saveIncoming, resolveMediaPath, mimeFromName, extFromMime, sniff, MAX_MEDIA_BYTES };
