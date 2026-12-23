'use strict';
/**
 * Android loopback launcher for the unmodified wa-toolkit engine.
 * Enforces 127.0.0.1 binding, disables panel hosting env vars, and preserves
 * all original wa-toolkit privacy and sync defaults.
 */
delete process.env.SERVER_PORT;
process.env.HOST = '127.0.0.1';
if (!process.env.PORT) process.env.PORT = '38411';
if (!process.env.PRINT_QR) process.env.PRINT_QR = 'false';
if (!process.env.LOG_LEVEL) process.env.LOG_LEVEL = 'silent';
if (process.env.SYNC_FULL_HISTORY === undefined) process.env.SYNC_FULL_HISTORY = 'true';
if (process.env.AUTO_DOWNLOAD_MEDIA === undefined) process.env.AUTO_DOWNLOAD_MEDIA = 'true';
if (process.env.SAVE_VIEW_ONCE === undefined) process.env.SAVE_VIEW_ONCE = 'false';
if (process.env.AUTO_DOWNLOAD_STATUS === undefined) process.env.AUTO_DOWNLOAD_STATUS = 'false';
if (process.env.AUTO_VIEW_STATUS === undefined) process.env.AUTO_VIEW_STATUS = 'false';
if (process.env.MAX_MESSAGES_PER_CHAT === undefined) process.env.MAX_MESSAGES_PER_CHAT = '300';

const crypto = require('crypto');
const config = require('./src/config');
const { WhatsApp } = require('./src/client');
const { createServer } = require('./src/server');

function isLoopbackAddr(addr) {
  return addr === '127.0.0.1' || addr === '::1' || addr === '::ffff:127.0.0.1';
}

function bearerMatches(req, expectedDigest) {
  const h = req.headers.authorization || '';
  const m = /^Bearer\s+(.+)$/i.exec(h);
  if (!m) return false;
  const got = crypto.createHash('sha256').update(m[1].trim()).digest();
  return crypto.timingSafeEqual(got, expectedDigest);
}

async function main() {
  const cfg = config.build();
  // Hard guard: never bind anything other than loopback inside Android.
  cfg.host = '127.0.0.1';
  const { key } = config.ensureApiKey(cfg);
  const keyDigest = crypto.createHash('sha256').update(String(key)).digest();
  const wa = new WhatsApp(cfg);
  const api = createServer({
    wa,
    cfg,
    apiKey: key,
    log: (m) => console.error('[wa-android]', m),
  });

  // Register clean lifecycle handlers BEFORE wa.start() so early SIGTERM never skips cleanup.
  let closing = false;
  let paused = false;
  const shutdown = async () => {
    if (closing) return;
    closing = true;
    await wa.stop().catch(() => {});
    await api.close().catch(() => {});
    process.exit(0);
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);

  // Wrap HTTP request listener to provide loopback-only pause/resume controls
  // (V8/libuv cannot call node::Start() twice in one Android process).
  const baseListeners = api.server.listeners('request').slice();
  api.server.removeAllListeners('request');
  api.server.on('request', async (req, res) => {
    const pathname = (req.url || '').split('?')[0];
    if (pathname === '/__android/pause' || pathname === '/__android/resume') {
      if (req.method !== 'POST' || !isLoopbackAddr(req.socket.remoteAddress || '') || !bearerMatches(req, keyDigest)) {
        res.writeHead(401, { 'content-type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify({ error: { code: 'UNAUTHORIZED', message: 'Loopback control unauthorized.' } }));
        return;
      }
      try {
        if (pathname === '/__android/pause') {
          paused = true;
          await wa.stop().catch(() => {});
          res.writeHead(200, { 'content-type': 'application/json; charset=utf-8' });
          res.end(JSON.stringify({ paused: true }));
        } else {
          if (paused) {
            paused = false;
            wa.start().catch((e) => console.error('[wa-android] resume error:', e && e.message ? e.message : e));
          }
          res.writeHead(200, { 'content-type': 'application/json; charset=utf-8' });
          res.end(JSON.stringify({ resumed: true }));
        }
      } catch (e) {
        res.writeHead(500, { 'content-type': 'application/json; charset=utf-8' });
        res.end(JSON.stringify({ error: { code: 'CONTROL_ERROR', message: String(e && e.message ? e.message : e) } }));
      }
      return;
    }
    for (const fn of baseListeners) fn.call(api.server, req, res);
  });

  await api.listen();
  console.log('[wa-android] loopback API ready on 127.0.0.1:' + cfg.port);

  await wa.start();
}

process.on('unhandledRejection', (e) => {
  console.error('[wa-android] unhandledRejection:', e && e.message ? e.message : e);
});
process.on('uncaughtException', (e) => {
  console.error('[wa-android] uncaughtException:', e && e.message ? e.message : e);
});

main().catch((e) => {
  console.error('[wa-android] fatal:', e && e.message ? e.message : e);
  process.exit(1);
});
