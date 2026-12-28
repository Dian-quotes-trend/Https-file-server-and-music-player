'use strict';
/**
 * Android loopback launcher for the unmodified wa-toolkit engine.
 * Enforces 127.0.0.1 binding, disables panel hosting env vars, records
 * synchronous startup breadcrumbs to DATA_DIR/logs/, and avoids calling
 * process.exit() so embedded errors never kill the host Android process.
 */
const fs = require('fs');
const path = require('path');

delete process.env.SERVER_PORT;
process.env.HOST = '127.0.0.1';
if (!process.env.PORT) process.env.PORT = '38411';
if (!process.env.PRINT_QR) process.env.PRINT_QR = 'false';
if (!process.env.LOG_LEVEL) process.env.LOG_LEVEL = 'silent';
if (process.env.SYNC_FULL_HISTORY === undefined) process.env.SYNC_FULL_HISTORY = 'true';
if (process.env.AUTO_DOWNLOAD_MEDIA === undefined) process.env.AUTO_DOWNLOAD_MEDIA = 'false';
if (process.env.SAVE_VIEW_ONCE === undefined) process.env.SAVE_VIEW_ONCE = 'false';
if (process.env.AUTO_DOWNLOAD_STATUS === undefined) process.env.AUTO_DOWNLOAD_STATUS = 'false';
if (process.env.AUTO_VIEW_STATUS === undefined) process.env.AUTO_VIEW_STATUS = 'false';
if (process.env.MAX_MESSAGES_PER_CHAT === undefined) process.env.MAX_MESSAGES_PER_CHAT = '300';

const logsDir = path.join(path.resolve(__dirname, process.env.DATA_DIR || 'data'), 'logs');
const traceFile = path.join(logsDir, 'wa-entry-trace.log');
const lastErrorFile = path.join(logsDir, 'wa-last-error.json');

const MAX_TRACE_BYTES = 48 * 1024;

function trace(stage, detail) {
  try {
    fs.mkdirSync(logsDir, { recursive: true });
    if (fs.existsSync(traceFile)) {
      const sz = fs.statSync(traceFile).size;
      if (sz > MAX_TRACE_BYTES) {
        const tail = fs.readFileSync(traceFile, 'utf8').slice(-16 * 1024);
        fs.writeFileSync(traceFile, tail, 'utf8');
      }
    }
    const ts = new Date().toISOString();
    const line = detail ? `[${ts}] ${stage}: ${detail}\n` : `[${ts}] ${stage}\n`;
    fs.appendFileSync(traceFile, line, 'utf8');
  } catch (_) {}
}

function writeLastError(stage, err) {
  try {
    fs.mkdirSync(logsDir, { recursive: true });
    const payload = {
      stage,
      timestamp: Date.now(),
      message: err && err.message ? String(err.message) : String(err),
      stack: err && err.stack ? String(err.stack).slice(0, 1600) : '',
    };
    fs.writeFileSync(lastErrorFile, JSON.stringify(payload, null, 2), 'utf8');
  } catch (_) {}
}

function clearLastError() {
  try {
    if (fs.existsSync(lastErrorFile)) fs.unlinkSync(lastErrorFile);
  } catch (_) {}
}

let tlsRootsCount = -1;
try {
  const tls = require('tls');
  if (Array.isArray(tls.rootCertificates)) tlsRootsCount = tls.rootCertificates.length;
} catch (_) {}

trace(
  'JS_ENTRY_LOADED',
  `node=${process.version} arch=${process.arch} platform=${process.platform} pid=${process.pid} tlsRoots=${tlsRootsCount}`
);

function isLoopbackAddr(addr) {
  return addr === '127.0.0.1' || addr === '::1' || addr === '::ffff:127.0.0.1';
}

function bearerMatches(req, expectedDigest, crypto) {
  const h = req.headers.authorization || '';
  const m = /^Bearer\s+(.+)$/i.exec(h);
  if (!m) return false;
  const got = crypto.createHash('sha256').update(m[1].trim()).digest();
  return crypto.timingSafeEqual(got, expectedDigest);
}

let activeApi = null;
let activeRecoverFn = null;
let recoverTimer = null;
let recoverAttempts = 0;

function scheduleAutoRecover(reason) {
  if (!activeRecoverFn || recoverTimer) return;
  recoverAttempts += 1;
  const delayMs = Math.min(60_000, 1500 * Math.pow(2, Math.min(recoverAttempts - 1, 5)));
  trace('JS_RECOVER_SCHEDULED', `${reason} (attempt=${recoverAttempts}, delayMs=${delayMs})`);
  recoverTimer = setTimeout(() => {
    recoverTimer = null;
    if (activeRecoverFn) activeRecoverFn(reason).catch(() => {});
  }, delayMs);
  recoverTimer.unref?.();
}

process.on('unhandledRejection', (e) => {
  const msg = e && e.message ? e.message : String(e);
  trace('JS_UNHANDLED_REJECTION', msg);
  writeLastError('JS_UNHANDLED_REJECTION', e);
  console.error('[wa-android] unhandledRejection:', msg);
  scheduleAutoRecover('unhandledRejection');
});
process.on('uncaughtException', (e) => {
  const msg = e && e.message ? e.message : String(e);
  trace('JS_UNCAUGHT_EXCEPTION', msg);
  writeLastError('JS_UNCAUGHT_EXCEPTION', e);
  console.error('[wa-android] uncaughtException:', msg);
  scheduleAutoRecover('uncaughtException');
});

async function main() {
  trace('JS_REQUIRE_CRYPTO');
  const crypto = require('crypto');

  trace('JS_REQUIRE_CONFIG');
  const config = require('./src/config');

  trace('JS_REQUIRE_CLIENT');
  const { WhatsApp } = require('./src/client');

  trace('JS_REQUIRE_SERVER');
  const { createServer } = require('./src/server');

  const cfg = config.build();
  // Hard guard: never bind anything other than loopback inside Android.
  cfg.host = '127.0.0.1';
  trace('JS_CONFIG_BUILT', `host=${cfg.host} port=${cfg.port}`);

  const { key } = config.ensureApiKey(cfg);
  const keyDigest = crypto.createHash('sha256').update(String(key)).digest();
  const wa = new WhatsApp(cfg, {
    onDiag: (evt) => {
      if (!evt) return;
      const st = String(evt.stage || 'info');
      const det = String(evt.detail || '').slice(0, 320);
      trace(`JS_WA_${st.toUpperCase()}`, det);
      if (st === 'open') {
        recoverAttempts = 0;
        clearLastError();
      } else if (
        st === 'connect_error' ||
        st === 'baileys_import' ||
        st === 'baileys_exports' ||
        st === 'logger_init' ||
        st === 'auth_dir' ||
        st === 'store_init' ||
        st === 'close'
      ) {
        if (evt.lastError || st === 'connect_error' || st === 'close') {
          writeLastError(`JS_WA_${st.toUpperCase()}`, { message: evt.lastError || det });
        }
      }
    },
  });
  const api = createServer({
    wa,
    cfg,
    apiKey: key,
    log: (m) => console.error('[wa-android]', m),
  });
  activeApi = api;
  trace('JS_CREATE_SERVER_OK');

  // Register clean lifecycle handlers BEFORE wa.start() so early SIGTERM never skips cleanup.
  let closing = false;
  let paused = false;
  let recoveringPromise = null;
  let keepAliveTimer = null;
  const recoverWa = async (reason = 'manual') => {
    if (closing) return { recovered: false, reason: 'closing' };
    if (recoveringPromise) return recoveringPromise;
    recoveringPromise = (async () => {
      trace('JS_RECOVER_BEGIN', reason);
      try {
        paused = false;
        await wa.stop().catch(() => {});
        await new Promise((r) => setTimeout(r, 400));
        if (closing) return { recovered: false, reason: 'closing' };
        await wa.start();
        trace('JS_RECOVER_OK', reason);
        return { recovered: true, reason };
      } catch (e) {
        const msg = e && e.message ? e.message : String(e);
        trace('JS_RECOVER_ERROR', `${reason}: ${msg}`);
        writeLastError('JS_RECOVER_ERROR', e);
        if (!closing && !paused) scheduleAutoRecover(`retry:${reason}`);
        return { recovered: false, reason, error: msg };
      } finally {
        recoveringPromise = null;
      }
    })();
    return recoveringPromise;
  };
  activeRecoverFn = recoverWa;

  // Anti-idle safety loop: while the app is live and not explicitly paused/closed,
  // never let wa stay stopped or idle (e.g. after a transient boot/init error).
  keepAliveTimer = setInterval(() => {
    if (closing || paused || recoveringPromise) return;
    if (wa.stopped || wa.state === 'idle') {
      trace('JS_ANTI_IDLE_START', `stopped=${wa.stopped} state=${wa.state}`);
      wa.start().catch((e) => {
        const msg = e && e.message ? e.message : String(e);
        trace('JS_ANTI_IDLE_START_ERROR', msg);
        writeLastError('JS_ANTI_IDLE_START_ERROR', e);
      });
    }
  }, 20_000);
  keepAliveTimer.unref?.();

  const shutdown = async () => {
    if (closing) return;
    closing = true;
    activeRecoverFn = null;
    if (keepAliveTimer) { clearInterval(keepAliveTimer); keepAliveTimer = null; }
    if (recoverTimer) { clearTimeout(recoverTimer); recoverTimer = null; }
    trace('JS_SHUTDOWN_BEGIN');
    await wa.stop().catch(() => {});
    await api.close().catch(() => {});
    trace('JS_SHUTDOWN_DONE');
    // Never call process.exit() inside the embedded Android host process.
    process.exitCode = 0;
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);

  // Wrap HTTP request listener to provide loopback-only pause/resume/recover controls
  // (V8/libuv cannot call node::Start() twice in one Android process).
  const baseListeners = api.server.listeners('request').slice();
  api.server.removeAllListeners('request');
  api.server.on('request', async (req, res) => {
    const pathname = (req.url || '').split('?')[0];
    if (pathname === '/__android/pause' || pathname === '/__android/resume' || pathname === '/__android/recover') {
      if (req.method !== 'POST' || !isLoopbackAddr(req.socket.remoteAddress || '') || !bearerMatches(req, keyDigest, crypto)) {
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
        } else if (pathname === '/__android/recover') {
          const result = await recoverWa('android_api');
          res.writeHead(result.recovered ? 200 : 500, { 'content-type': 'application/json; charset=utf-8' });
          res.end(JSON.stringify(result));
        } else {
          paused = false;
          if (wa.stopped || wa.state === 'idle') {
            wa.start().catch((e) => {
              trace('JS_RESUME_ERROR', e && e.message ? e.message : String(e));
              writeLastError('JS_RESUME_ERROR', e);
              console.error('[wa-android] resume error:', e && e.message ? e.message : e);
              if (!closing && !paused) scheduleAutoRecover('resume_error');
            });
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

  trace('JS_LISTEN_BEGIN', `${cfg.host}:${cfg.port}`);
  await api.listen();
  trace('JS_LISTEN_OK', `${cfg.host}:${cfg.port}`);
  console.log('[wa-android] loopback API ready on 127.0.0.1:' + cfg.port);

  trace('JS_WA_START_BEGIN');
  try {
    await wa.start();
    trace('JS_WA_START_OK');
  } catch (e) {
    const msg = e && e.message ? e.message : String(e);
    trace('JS_WA_START_ERROR', msg);
    writeLastError('JS_WA_START_ERROR', e);
    console.error('[wa-android] wa.start failed (scheduling auto-retry):', msg);
    scheduleAutoRecover('boot_start_error');
  }
}

main().catch(async (e) => {
  const msg = e && e.message ? e.message : String(e);
  trace('JS_FATAL_ERROR', msg);
  writeLastError('JS_FATAL_ERROR', e);
  console.error('[wa-android] fatal:', msg);
  if (activeApi) {
    await activeApi.close().catch(() => {});
  }
  // Do NOT call process.exit(1): in embedded libnode.so it kills the entire Android app process.
  process.exitCode = 1;
});
