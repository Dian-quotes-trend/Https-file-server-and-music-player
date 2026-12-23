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

const config = require('./src/config');
const { WhatsApp } = require('./src/client');
const { createServer } = require('./src/server');

async function main() {
  const cfg = config.build();
  // Hard guard: never bind anything other than loopback inside Android.
  cfg.host = '127.0.0.1';
  const { key } = config.ensureApiKey(cfg);
  const wa = new WhatsApp(cfg);
  const api = createServer({
    wa,
    cfg,
    apiKey: key,
    log: (m) => console.error('[wa-android]', m),
  });

  await api.listen();
  console.log('[wa-android] loopback API ready on 127.0.0.1:' + cfg.port);

  await wa.start();

  let closing = false;
  const shutdown = async () => {
    if (closing) return;
    closing = true;
    await wa.stop().catch(() => {});
    await api.close().catch(() => {});
    process.exit(0);
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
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
