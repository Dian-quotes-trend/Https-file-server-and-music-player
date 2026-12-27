'use strict';
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');

const root = path.resolve(__dirname, '..');

// .env loader. Blank real env vars (panels export them) don't hide .env values.
function loadEnv(file) {
  let text;
  try { text = fs.readFileSync(file, 'utf8'); } catch { return; }
  for (const line of text.split(/\r?\n/)) {
    const m = line.match(/^\s*([A-Za-z0-9_]+)\s*=\s*(.*?)\s*$/);
    if (!m || line.trim().startsWith('#')) continue;
    let v = m[2];
    if (/^(["']).*\1$/.test(v)) v = v.slice(1, -1);
    if (process.env[m[1]] === undefined || process.env[m[1]] === '') process.env[m[1]] = v;
  }
}
loadEnv(path.join(root, '.env'));

const bool = (v, d) => (v === undefined || v === '' ? d : /^(1|true|yes|on)$/i.test(String(v)));
const int = (v, d) => { const n = parseInt(v, 10); return Number.isFinite(n) && n >= 0 ? n : d; };
const env = (k) => process.env[k];

function build() {
  const dataDir = path.resolve(root, env('DATA_DIR') || 'data');
  const onPanel = !!env('SERVER_PORT');
  return {
    root,
    dataDir,
    authDir: path.join(dataDir, 'auth'),
    mediaDir: path.join(dataDir, 'media'),
    uploadsDir: path.join(dataDir, 'uploads'),   // the only place the API may read local files from
    storeDir: path.join(dataDir, 'store'),
    port: int(env('SERVER_PORT') || env('PORT'), 3000),
    host: env('HOST') || (onPanel ? '0.0.0.0' : '127.0.0.1'),
    publicHost: env('SERVER_IP') || env('PUBLIC_HOST') || env('PUBLIC_IP') || '',
    maxBodyBytes: int(env('MAX_BODY_MB'), 90) * 1024 * 1024,
    allowPrivateUrls: bool(env('ALLOW_PRIVATE_URLS'), false),
    webhookUrl: env('WEBHOOK_URL') || '',
    webhookSecret: env('WEBHOOK_SECRET') || '',
    pairNumber: (env('PAIR_NUMBER') || '').replace(/\D/g, ''),
    printQr: bool(env('PRINT_QR'), true),
    syncFullHistory: bool(env('SYNC_FULL_HISTORY'), true),
    autoDownloadMedia: bool(env('AUTO_DOWNLOAD_MEDIA'), false),
    saveViewOnce: bool(env('SAVE_VIEW_ONCE'), false),
    autoDownloadStatus: bool(env('AUTO_DOWNLOAD_STATUS'), false),
    autoViewStatus: bool(env('AUTO_VIEW_STATUS'), false),
    maxMessagesPerChat: Math.max(20, int(env('MAX_MESSAGES_PER_CHAT'), 300)),
    logLevel: env('LOG_LEVEL') || 'silent',
    apiKey: env('API_KEY') || '',
  };
}

/** The API key from API_KEY, else data/api-key (created on first run, owner-only). */
function ensureApiKey(cfg) {
  if (cfg.apiKey) return { key: cfg.apiKey, created: false };
  const file = path.join(cfg.dataDir, 'api-key');
  try {
    const k = fs.readFileSync(file, 'utf8').trim();
    if (k) return { key: k, created: false, file };
  } catch {}
  const key = crypto.randomBytes(32).toString('hex');
  fs.mkdirSync(cfg.dataDir, { recursive: true });
  fs.writeFileSync(file, key + '\n', { mode: 0o600 });
  return { key, created: true, file };
}

module.exports = { build, ensureApiKey, loadEnv };
