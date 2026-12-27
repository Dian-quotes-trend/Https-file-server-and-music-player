'use strict';
const assert = require('assert');
const EventEmitter = require('events');
const fs = require('fs');
const os = require('os');
const path = require('path');

const { WhatsApp } = require('../app/src/main/assets/wa-toolkit/src/client');
const { EVENTS } = require('../app/src/main/assets/wa-toolkit/src/server');
const { validEmoji } = require('../app/src/main/assets/wa-toolkit/src/send');

function makeTmpCfg(overrides = {}) {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'wa-hardening-'));
  return {
    root,
    dataDir: root,
    authDir: path.join(root, 'auth'),
    mediaDir: path.join(root, 'media'),
    uploadsDir: path.join(root, 'uploads'),
    storeDir: path.join(root, 'store'),
    host: '127.0.0.1',
    port: 38411,
    maxBodyBytes: 10 * 1024 * 1024,
    allowPrivateUrls: false,
    webhookUrl: '',
    webhookSecret: '',
    pairNumber: '',
    printQr: false,
    syncFullHistory: true,
    autoDownloadMedia: false,
    saveViewOnce: false,
    autoDownloadStatus: false,
    autoViewStatus: false,
    maxMessagesPerChat: 50,
    logLevel: 'silent',
    apiKey: 'test-key',
    ...overrides,
  };
}

function makeFakePino() {
  const logger = {
    level: 'silent',
    trace() {}, debug() {}, info() {}, warn() {}, error() {}, fatal() {},
    child() { return logger; },
  };
  return () => logger;
}

function makeFakeBaileys(opts = {}) {
  const sockets = [];
  let saveCredsCalls = 0;
  let lastSocketOpts = null;
  let resyncCalls = 0;
  const Browsers = {
    macOS: (name) => ['Mac OS', name, '14.4'],
    ubuntu: (name) => ['Ubuntu', name, '22.04'],
  };
  const DisconnectReason = {
    loggedOut: 401,
    restartRequired: 515,
    connectionReplaced: 440,
    connectionClosed: 428,
  };
  const baileys = {
    Browsers,
    DisconnectReason,
    ALL_WA_PATCH_NAMES: ['regular', 'critical_block'],
    BufferJSON: JSON,
    makeCacheableSignalKeyStore: (keys) => keys,
    fetchLatestWaWebVersion: opts.fetchLatestWaWebVersion,
    fetchLatestBaileysVersion: opts.fetchLatestBaileysVersion,
    downloadMediaMessage: async () => Buffer.alloc(0),
    useMultiFileAuthState: async () => {
      if (opts.onUseAuthState) await opts.onUseAuthState();
      return {
        state: { creds: { registered: !!opts.registered }, keys: {} },
        saveCreds: async () => {
          saveCredsCalls += 1;
          if (opts.onSaveCreds) await opts.onSaveCreds(saveCredsCalls);
        },
      };
    },
    makeWASocket: (sockOpts) => {
      lastSocketOpts = sockOpts;
      const ev = new EventEmitter();
      const sock = {
        ev,
        user: sockOpts.auth?.creds?.registered ? { id: '256700000001:1@s.whatsapp.net' } : undefined,
        authState: sockOpts.auth,
        ended: false,
        loggedOut: false,
        end() { sock.ended = true; },
        logout: async () => { sock.loggedOut = true; },
        sendPresenceUpdate: async () => {},
        resyncAppState: async () => {
          resyncCalls += 1;
          if (opts.onResyncAppState) return opts.onResyncAppState();
        },
        requestPairingCode: async (num) => {
          if (opts.onRequestPairingCode) return opts.onRequestPairingCode(num);
          return 'ABCD-1234';
        },
        onWhatsApp: async () => [],
      };
      sockets.push({ sock, opts: sockOpts });
      return sock;
    },
  };
  return {
    baileys,
    sockets,
    getSaveCredsCalls: () => saveCredsCalls,
    getLastSocketOpts: () => lastSocketOpts,
    getResyncCalls: () => resyncCalls,
  };
}

const wait = (ms) => new Promise((r) => setTimeout(r, ms));
const tests = [];
const test = (name, fn) => tests.push({ name, fn });

test('prefers fetchLatestWaWebVersion when isLatest is true and no error', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => ({ version: [2, 3000, 999], isLatest: true }),
    fetchLatestBaileysVersion: async () => ({ version: [2, 3000, 111], isLatest: true }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    assert.deepStrictEqual(fake.getLastSocketOpts().version, [2, 3000, 999]);
    assert.deepStrictEqual(wa.status().version, { version: [2, 3000, 999], source: 'waWeb', isLatest: true });
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('skips stale fetchLatestWaWebVersion (isLatest:false / error) and falls back to fetchLatestBaileysVersion', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => ({ version: [2, 3000, 100], isLatest: false, error: new Error('blocked') }),
    fetchLatestBaileysVersion: async () => ({ version: [2, 3000, 222], isLatest: true }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    assert.deepStrictEqual(fake.getLastSocketOpts().version, [2, 3000, 222]);
    assert.strictEqual(wa.status().version.source, 'baileys');
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('falls back to undefined (Baileys default) when both version lookups fail', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => { throw new Error('offline'); },
    fetchLatestBaileysVersion: async () => ({ version: null, error: new Error('down') }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    assert.strictEqual(fake.getLastSocketOpts().version, undefined);
    assert.strictEqual(wa.status().version.source, 'default');
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('HTTP 405 retries twice through fallback version chain and then stops (no endless loop)', async () => {
  const cfg = makeTmpCfg();
  const closeEvents = [];
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => ({ version: [2, 3000, 999], isLatest: true }),
    fetchLatestBaileysVersion: async () => ({ version: [2, 3000, 222], isLatest: true }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  wa.on('close', (e) => closeEvents.push(e));
  try {
    await wa.start();
    assert.strictEqual(fake.sockets.length, 1);
    assert.deepStrictEqual(fake.sockets[0].opts.version, [2, 3000, 999]);

    // First 405 triggers fallback 1/2 skipping waWeb -> uses baileys version.
    fake.sockets[0].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 405 } } },
    });
    assert.strictEqual(closeEvents[0].fatal, false);
    assert.strictEqual(closeEvents[0].retryingFallback, true);
    await wait(700);
    assert.strictEqual(fake.sockets.length, 2);
    assert.deepStrictEqual(fake.sockets[1].opts.version, [2, 3000, 222]);

    // Second 405 triggers fallback 2/2 skipping both -> uses Baileys built-in default (undefined).
    fake.sockets[1].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 405 } } },
    });
    assert.strictEqual(closeEvents[1].fatal, false);
    assert.strictEqual(closeEvents[1].retryingFallback, true);
    await wait(700);
    assert.strictEqual(fake.sockets.length, 3);
    assert.strictEqual(fake.sockets[2].opts.version, undefined);

    // Third 405 stops reconnecting completely.
    fake.sockets[2].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 405 } } },
    });
    assert.strictEqual(closeEvents[2].fatal, true);
    assert.strictEqual(closeEvents[2].reason, 'VERSION_OUTDATED');
    assert.strictEqual(wa._reconnectTimer, null);
    assert.ok(wa.status().lastError.includes('405'));
    await wait(700);
    assert.strictEqual(fake.sockets.length, 3);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('HTTP 515 restartRequired reconnects cleanly without wiping auth or failing', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => ({ version: [2, 3000, 999], isLatest: true }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    fake.sockets[0].sock.ev.emit('connection.update', { qr: 'QR-DATA' });
    assert.strictEqual(wa.state, 'qr');
    fake.sockets[0].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 515 } } },
    });
    assert.strictEqual(wa.qr, null);
    await wait(700);
    assert.strictEqual(fake.sockets.length, 2);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('loggedOut (401) emits logged-out and performs bounded auto-recovery (max 2) without infinite loop', async () => {
  const cfg = makeTmpCfg();
  fs.mkdirSync(cfg.authDir, { recursive: true });
  const sentinel = path.join(cfg.authDir, 'creds.json');
  fs.writeFileSync(sentinel, '{"stale":true}');
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  let loggedOutCount = 0;
  wa.on('logged-out', () => { loggedOutCount += 1; });
  try {
    await wa.start();
    assert.strictEqual(fake.sockets.length, 1);

    // 1st 401 triggers recovery attempt 1/2 (clears stale authDir and reconnects).
    fake.sockets[0].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 401 } } },
    });
    assert.strictEqual(loggedOutCount, 1);
    assert.strictEqual(wa.state, 'logged_out');
    assert.strictEqual(wa.qr, null);
    assert.ok(wa.status().recentDiag.some((d) => d.stage === 'auto_recover_401'));
    await wait(1350);
    assert.strictEqual(fake.sockets.length, 2);
    assert.strictEqual(fs.existsSync(sentinel), false, 'stale creds.json should be cleared on 401 recovery');

    // Reaching QR resets the auto-recovery counter back to 0.
    fake.sockets[1].sock.ev.emit('connection.update', { qr: 'FRESH-QR' });
    assert.strictEqual(wa._autoRecover401Count, 0);

    // 2 consecutive 401s after QR trigger recovery 1/2 and 2/2.
    fake.sockets[1].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 401 } } },
    });
    assert.strictEqual(loggedOutCount, 2);
    await wait(1350);
    assert.strictEqual(fake.sockets.length, 3);

    fake.sockets[2].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 401 } } },
    });
    assert.strictEqual(loggedOutCount, 3);
    await wait(1350);
    assert.strictEqual(fake.sockets.length, 4);

    // 3rd consecutive 401 stops automatic recovery cleanly (no infinite loop).
    fake.sockets[3].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 401 } } },
    });
    assert.strictEqual(loggedOutCount, 4);
    assert.strictEqual(wa._reconnectTimer, null);
    await wait(1350);
    assert.strictEqual(fake.sockets.length, 4);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('loggedOut (401) respects autoRecoverLoggedOut:false', async () => {
  const cfg = makeTmpCfg({ autoRecoverLoggedOut: false });
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  let loggedOut = false;
  wa.on('logged-out', () => { loggedOut = true; });
  try {
    await wa.start();
    fake.sockets[0].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: { error: { output: { statusCode: 401 } } },
    });
    assert.strictEqual(loggedOut, true);
    assert.strictEqual(wa._reconnectTimer, null);
    await wait(1350);
    assert.strictEqual(fake.sockets.length, 1);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('stop() during pending auth lookup prevents leaked duplicate socket and double start() is safe', async () => {
  let releaseAuth;
  const authGate = new Promise((r) => { releaseAuth = r; });
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({ onUseAuthState: () => authGate });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    const p1 = wa.start();
    await wait(20);
    await wa.start(); // second call while running must be ignored
    await wa.stop();
    releaseAuth();
    await p1;
    assert.strictEqual(fake.sockets.length, 0);
    assert.strictEqual(wa.sock, null);
  } finally {
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('stale creds.update after logout() never overwrites reset auth state', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    const sock0 = fake.sockets[0].sock;
    sock0.ev.emit('creds.update', {});
    await wait(10);
    assert.strictEqual(fake.getSaveCredsCalls(), 1);
    await wa.logout();
    sock0.ev.emit('creds.update', {});
    await wait(10);
    assert.strictEqual(fake.getSaveCredsCalls(), 1);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('empty sock.user.id on open does not wipe existing owner metadata or contacts', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    wa.store.meta.owner = '256700000099@s.whatsapp.net';
    wa.store.upsertContact({ id: '256711111111@s.whatsapp.net', name: 'Alice' });
    fake.sockets[0].sock.user = {};
    fake.sockets[0].sock.ev.emit('connection.update', { connection: 'open' });
    assert.strictEqual(wa.store.meta.owner, '256700000099@s.whatsapp.net');
    assert.strictEqual(wa.store.listContacts({ limit: 10 }).total, 1);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('requestPairing returns pending_confirmation on success, fails clearly on rejection/empty code, and never claims authenticated', async () => {
  const cfg = makeTmpCfg();
  let mode = 'ok';
  const fake = makeFakeBaileys({
    onRequestPairingCode: async () => {
      if (mode === 'empty') return '';
      if (mode === 'fail') throw new Error('400 bad-request');
      return 'WXYZ-5678';
    },
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  const errors = [];
  wa.on('pairing-error', (e) => errors.push(e));
  try {
    await wa.start();
    fake.sockets[0].sock.ev.emit('connection.update', { qr: 'QR-1' });

    const ok = await wa.requestPairing('256700000123');
    assert.strictEqual(ok.code, 'WXYZ-5678');
    assert.strictEqual(ok.status, 'pending_confirmation');
    assert.strictEqual(wa.state, 'qr'); // NOT 'open'

    mode = 'empty';
    await assert.rejects(() => wa.requestPairing('256700000123'), /did not return a pairing code/);
    assert.strictEqual(wa.pairing, null);

    mode = 'fail';
    await assert.rejects(() => wa.requestPairing('256700000123'), /400 bad-request/);
    assert.strictEqual(wa.pairing, null);
    assert.strictEqual(errors.length, 2);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('pairNumber uses web browser descriptor instead of macOS Desktop', async () => {
  const cfg = makeTmpCfg({ pairNumber: '256700000123', syncFullHistory: true });
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    assert.deepStrictEqual(fake.getLastSocketOpts().browser, ['Mac OS', 'Chrome', '14.4']);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('browser selection prefers macOS Chrome, falls back to ubuntu Chrome, and never uses macOS Desktop', async () => {
  const desktopCalls = [];
  const makeTrackedBrowsers = (macOsImpl, ubuntuImpl) => ({
    macOS: (name) => {
      if (name === 'Desktop') desktopCalls.push(name);
      return macOsImpl ? macOsImpl(name) : undefined;
    },
    ubuntu: (name) => (ubuntuImpl ? ubuntuImpl(name) : undefined),
  });

  // 1. Default syncFullHistory=true without pairNumber selects macOS('Chrome'), never macOS('Desktop').
  const cfg1 = makeTmpCfg({ syncFullHistory: true });
  const fake1 = makeFakeBaileys({});
  fake1.baileys.Browsers = makeTrackedBrowsers(
    (name) => ['Mac OS', name, '14.4'],
    (name) => ['Ubuntu', name, '22.04'],
  );
  const wa1 = new WhatsApp(cfg1, { baileys: fake1.baileys, pino: makeFakePino() });
  try {
    await wa1.start();
    assert.deepStrictEqual(fake1.getLastSocketOpts().browser, ['Mac OS', 'Chrome', '14.4']);
    assert.ok(wa1.status().recentDiag.some((d) => d.stage === 'socket_created' && d.detail.includes('browser=Mac OS/Chrome/14.4')));
  } finally {
    await wa1.stop();
    fs.rmSync(cfg1.root, { recursive: true, force: true });
  }

  // 2. syncFullHistory=false also selects macOS('Chrome').
  const cfg2 = makeTmpCfg({ syncFullHistory: false });
  const fake2 = makeFakeBaileys({});
  fake2.baileys.Browsers = makeTrackedBrowsers(
    (name) => ['Mac OS', name, '14.4'],
    (name) => ['Ubuntu', name, '22.04'],
  );
  const wa2 = new WhatsApp(cfg2, { baileys: fake2.baileys, pino: makeFakePino() });
  try {
    await wa2.start();
    assert.deepStrictEqual(fake2.getLastSocketOpts().browser, ['Mac OS', 'Chrome', '14.4']);
  } finally {
    await wa2.stop();
    fs.rmSync(cfg2.root, { recursive: true, force: true });
  }

  // 3. When macOS() is unavailable, falls back to ubuntu('Chrome') — never macOS('Desktop').
  const cfg3 = makeTmpCfg({ syncFullHistory: true });
  const fake3 = makeFakeBaileys({});
  fake3.baileys.Browsers = makeTrackedBrowsers(
    () => null,
    (name) => ['Ubuntu', name, '22.04'],
  );
  const wa3 = new WhatsApp(cfg3, { baileys: fake3.baileys, pino: makeFakePino() });
  try {
    await wa3.start();
    assert.deepStrictEqual(fake3.getLastSocketOpts().browser, ['Ubuntu', 'Chrome', '22.04']);
    assert.ok(wa3.status().recentDiag.some((d) => d.stage === 'socket_created' && d.detail.includes('browser=Ubuntu/Chrome/22.04')));
  } finally {
    await wa3.stop();
    fs.rmSync(cfg3.root, { recursive: true, force: true });
  }

  assert.strictEqual(desktopCalls.length, 0, 'Browsers.macOS("Desktop") must never be called');
});

test('contact sync failure is isolated and keeps connection open', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    onResyncAppState: async () => { throw new Error('AppStateProcessingError'); },
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    fake.sockets[0].sock.user = { id: '256700000001:1@s.whatsapp.net' };
    fake.sockets[0].sock.ev.emit('connection.update', { connection: 'open' });
    await assert.rejects(() => wa.syncContacts(), /AppStateProcessingError/);
    assert.strictEqual(wa.state, 'open');
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('SSE EVENTS includes pairing-error and excludes qr and pairing-code', async () => {
  assert.ok(EVENTS.includes('pairing-error'));
  assert.ok(!EVENTS.includes('qr'));
  assert.ok(!EVENTS.includes('pairing-code'));
});

test('owner switch preserves new own<->ownLid mapping after store reset', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    wa.store.meta.owner = '256700000099@s.whatsapp.net';
    wa.store.upsertContact({ id: '256711111111@s.whatsapp.net', name: 'Old Contact' });
    fake.sockets[0].sock.user = { id: '256700000002:1@s.whatsapp.net', lid: '999888777:0@lid' };
    fake.sockets[0].sock.ev.emit('connection.update', { connection: 'open' });
    assert.strictEqual(wa.store.meta.owner, '256700000002@s.whatsapp.net');
    assert.strictEqual(wa.store.canonical('999888777@lid'), '256700000002@s.whatsapp.net');
    assert.strictEqual(wa.store.listContacts({ limit: 10 }).total, 0);
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('logout() before start() does not throw on null store', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.logout();
    assert.strictEqual(wa.state, 'logged_out');
  } finally {
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

function assertValidEmojiCases(label) {
  // Empty reaction accepted
  assert.strictEqual(validEmoji(''), true, `${label}: empty string`);
  assert.strictEqual(validEmoji(null), true, `${label}: null`);
  assert.strictEqual(validEmoji(undefined), true, `${label}: undefined`);

  // ASCII-only text rejected
  assert.strictEqual(validEmoji('a'), false, `${label}: single ASCII char`);
  assert.strictEqual(validEmoji('ok'), false, `${label}: ASCII word`);
  assert.strictEqual(validEmoji('!'), false, `${label}: ASCII punctuation`);
  assert.strictEqual(validEmoji(' '), false, `${label}: ASCII space`);
  assert.strictEqual(validEmoji(':)'), false, `${label}: ASCII emoticon`);

  // Single emoji accepted
  assert.strictEqual(validEmoji('👍'), true, `${label}: thumbs up`);
  assert.strictEqual(validEmoji('😂'), true, `${label}: joy`);
  assert.strictEqual(validEmoji('❤️'), true, `${label}: heart with variation selector`);

  // Multi-codepoint single-grapheme emoji sequences accepted
  assert.strictEqual(validEmoji('👍🏽'), true, `${label}: skin tone modifier`);
  assert.strictEqual(validEmoji('👩‍💻'), true, `${label}: ZWJ technologist`);
  assert.strictEqual(validEmoji('👨‍👩‍👧'), true, `${label}: ZWJ family`);
  assert.strictEqual(validEmoji('🇺🇬'), true, `${label}: regional indicator flag`);
  assert.strictEqual(validEmoji('1️⃣'), true, `${label}: keycap 1`);

  // Multiple separate graphemes rejected
  assert.strictEqual(validEmoji('👍👍'), false, `${label}: two emojis`);
  assert.strictEqual(validEmoji('❤️🔥'), false, `${label}: heart and fire`);
  assert.strictEqual(validEmoji('😀a'), false, `${label}: emoji + ASCII`);
  assert.strictEqual(validEmoji('🇺🇬🇺🇸'), false, `${label}: two flags`);
  assert.strictEqual(validEmoji('👍'.repeat(11)), false, `${label}: too long`);
}

test('validEmoji works with Intl.Segmenter enabled', async () => {
  assertValidEmojiCases('with-intl');
});

test('validEmoji works without Intl.Segmenter (Android --without-intl Node.js)', async () => {
  const origSegmenter = Intl.Segmenter;
  try {
    Intl.Segmenter = undefined;
    assertValidEmojiCases('without-intl');
  } finally {
    Intl.Segmenter = origSegmenter;
  }
});

test('wa-toolkit JS source contains no Unicode property escapes (\\p{} or \\P{})', async () => {
  const root = path.resolve(__dirname, '../app/src/main/assets/wa-toolkit');
  const stack = [root];
  while (stack.length) {
    const cur = stack.pop();
    for (const ent of fs.readdirSync(cur, { withFileTypes: true })) {
      const p = path.join(cur, ent.name);
      if (ent.isDirectory()) stack.push(p);
      else if (ent.name.endsWith('.js')) {
        const src = fs.readFileSync(p, 'utf8');
        assert.ok(!/\\[pP]\{/.test(src), `Found Unicode property escape in ${p}`);
      }
    }
  }
});

test('runtime supports exact failing regex /[\\p{Cc}\\p{Zl}\\p{Zp}]/gu', async () => {
  const re = new RegExp('[\\p{Cc}\\p{Zl}\\p{Zp}]', 'gu');
  assert.strictEqual('a\u0000b\u001fc\u007fd\u2028e\u2029f'.replace(re, ''), 'abcdef');
  assert.deepStrictEqual('\u0000\u2028\u2029'.match(re), ['\u0000', '\u2028', '\u2029']);
  assert.strictEqual('Hello WhatsApp 123'.match(re), null);
});

test('runtime supports Unicode property escapes and Intl.Segmenter independently', async () => {
  assert.strictEqual(/\p{ASCII}/u.test('A'), true);
  assert.strictEqual(/\p{ASCII}/u.test('👍'), false);
  assert.strictEqual(/\P{ASCII}/u.test('👍'), true);
  assert.strictEqual(/\P{ASCII}/u.test('A'), false);
  assert.deepStrictEqual('café 日本語 123'.match(/\p{L}+/gu), ['café', '日本語']);

  assert.strictEqual(typeof Intl.Segmenter, 'function', 'Intl.Segmenter must be available');
  const seg = new Intl.Segmenter('en', { granularity: 'grapheme' });
  const parts = (s) => Array.from(seg.segment(s), (p) => p.segment);
  assert.deepStrictEqual(parts('👍'), ['👍']);
  assert.deepStrictEqual(parts('👍🏽'), ['👍🏽']);
  assert.deepStrictEqual(parts('👩‍💻'), ['👩‍💻']);
  assert.deepStrictEqual(parts('🇺🇬'), ['🇺🇬']);
  assert.deepStrictEqual(parts('1️⃣'), ['1️⃣']);
  assert.deepStrictEqual(parts('👍👍'), ['👍', '👍']);
});

test('non-401/405 close events populate lastError, lastDisconnect, recentDiag, and emit error details', async () => {
  const cfg = makeTmpCfg();
  const closeEvents = [];
  const diagEvents = [];
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, {
    baileys: fake.baileys,
    pino: makeFakePino(),
    onDiag: (evt) => diagEvents.push(evt),
  });
  wa.on('close', (e) => closeEvents.push(e));
  try {
    await wa.start();
    fake.sockets[0].sock.ev.emit('connection.update', {
      connection: 'close',
      lastDisconnect: {
        error: Object.assign(new Error('unable to get local issuer certificate'), {
          code: 'UNABLE_TO_GET_ISSUER_CERT_LOCALLY',
        }),
      },
    });
    const st = wa.status();
    assert.strictEqual(st.state, 'closed');
    assert.strictEqual(st.pairingState, 'not_ready');
    assert.ok(st.lastError && st.lastError.includes('UNABLE_TO_GET_ISSUER_CERT_LOCALLY'));
    assert.ok(st.lastError.includes('unable to get local issuer certificate'));
    assert.strictEqual(st.lastDisconnect.errCode, 'UNABLE_TO_GET_ISSUER_CERT_LOCALLY');
    assert.ok(st.lastDisconnect.message.includes('local issuer certificate'));
    assert.strictEqual(closeEvents[0].errCode, 'UNABLE_TO_GET_ISSUER_CERT_LOCALLY');
    assert.ok(st.recentDiag.some((d) => d.stage === 'close'));
    assert.ok(diagEvents.some((d) => d.stage === 'close'));

    // Empty lastDisconnect on an active socket still reports a clear closed reason instead of null.
    const cfg2 = makeTmpCfg();
    const fake2 = makeFakeBaileys({});
    const wa2 = new WhatsApp(cfg2, { baileys: fake2.baileys, pino: makeFakePino() });
    try {
      await wa2.start();
      fake2.sockets[0].sock.ev.emit('connection.update', { connection: 'close' });
      assert.ok(wa2.status().lastError.includes('no error message provided by Baileys'));
    } finally {
      await wa2.stop();
      fs.rmSync(cfg2.root, { recursive: true, force: true });
    }
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('version lookup errors are recorded instead of silently swallowed', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({
    fetchLatestWaWebVersion: async () => { throw Object.assign(new Error('ENOTFOUND web.whatsapp.com'), { code: 'ENOTFOUND' }); },
    fetchLatestBaileysVersion: async () => ({ version: null, error: new Error('GitHub unreachable') }),
  });
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    const st = wa.status();
    assert.strictEqual(st.version.source, 'default');
    assert.strictEqual(st.versionErrors.length, 2);
    assert.strictEqual(st.versionErrors[0].source, 'waWeb');
    assert.strictEqual(st.versionErrors[0].code, 'ENOTFOUND');
    assert.ok(st.versionErrors[1].message.includes('GitHub unreachable'));
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('start() records missing Baileys exports and status() works safely before store init', async () => {
  const cfg = makeTmpCfg({ apiKey: 'SUPER_SECRET_API_KEY' });
  const wa = new WhatsApp(cfg, { baileys: { makeWASocket: () => ({}) }, pino: makeFakePino() });
  try {
    const preStatus = wa.status();
    assert.strictEqual(preStatus.state, 'idle');
    assert.strictEqual(preStatus.pairingState, 'not_ready');
    assert.strictEqual(preStatus.contacts.total, 0);

    await assert.rejects(() => wa.start(), /missing required exports/i);
    const st = wa.status();
    assert.strictEqual(st.lastPhase, 'baileys_exports');
    assert.ok(st.initError && st.initError.includes('useMultiFileAuthState'));
    assert.ok(st.lastError && st.lastError.includes('baileys_exports'));
    assert.strictEqual(st.moduleInfo.makeWASocket, true);
    assert.strictEqual(st.moduleInfo.useMultiFileAuthState, false);
    assert.ok(!JSON.stringify(st).includes('SUPER_SECRET_API_KEY'));
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('makeWASocket errors record failing phase and error message', async () => {
  const cfg = makeTmpCfg();
  const fake = makeFakeBaileys({});
  fake.baileys.makeWASocket = () => {
    const err = new Error('Socket boom');
    err.code = 'ESOCKFAIL';
    throw err;
  };
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  try {
    await wa.start();
    const st = wa.status();
    assert.strictEqual(st.lastPhase, 'socket_create');
    assert.ok(st.lastError.includes('socket_create'));
    assert.ok(st.lastError.includes('ESOCKFAIL'));
    assert.ok(st.lastError.includes('Socket boom'));
  } finally {
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

test('store tracks lastMessage previews and unread counts and resets on markChatRead', async () => {
  const { Store } = require('../app/src/main/assets/wa-toolkit/src/store');
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wa-store-'));
  try {
    const store = new Store({ dir });
    const jid = '256712345678@s.whatsapp.net';
    const r1 = store.addMessage({
      key: { id: 'm1', remoteJid: jid, fromMe: false },
      messageTimestamp: 1700000010,
      message: { imageMessage: { caption: 'Sunset photo', mimetype: 'image/jpeg' } },
    }, { incrementUnread: true });
    assert.ok(r1);
    store.addMessage({
      key: { id: 'm2', remoteJid: jid, fromMe: true },
      messageTimestamp: 1700000020,
      message: { audioMessage: { ptt: true, mimetype: 'audio/ogg; codecs=opus', seconds: 12 } },
    }, { incrementUnread: true });
    store.addMessage({
      key: { id: 'm3', remoteJid: jid, fromMe: false },
      messageTimestamp: 1700000030,
      message: { documentMessage: { fileName: 'report.pdf', mimetype: 'application/pdf' } },
    }, { incrementUnread: true });

    const { chats } = store.listChats({ limit: 10 });
    assert.strictEqual(chats.length, 1);
    assert.strictEqual(chats[0].unreadCount, 2, 'only non-fromMe messages should increment unread');
    assert.strictEqual(chats[0].lastMessage.type, 'document');
    assert.strictEqual(chats[0].lastMessage.text, 'report.pdf');

    store.updateMessage(jid, 'm3', (m) => { m._deleted = true; });
    assert.strictEqual(store.listChats({ limit: 10 }).chats[0].lastMessage.deleted, true);

    assert.strictEqual(store.markChatRead(jid), true);
    assert.strictEqual(store.listChats({ limit: 10 }).chats[0].unreadCount, 0);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('messages.normalize exposes media url, ptt, gif, status string, and reactions', async () => {
  const { Store } = require('../app/src/main/assets/wa-toolkit/src/store');
  const { normalize } = require('../app/src/main/assets/wa-toolkit/src/messages');
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wa-msg-'));
  try {
    const store = new Store({ dir });
    const raw = {
      key: { id: 'voice1', remoteJid: '256711223344@s.whatsapp.net', fromMe: true },
      messageTimestamp: 1700000100,
      status: 4,
      _mediaPath: 'chat media/voice note 1.ogg',
      _reactions: { '256711223344@s.whatsapp.net': { emoji: '👍', from: '256711223344@s.whatsapp.net', fromMe: false } },
      message: { audioMessage: { ptt: true, mimetype: 'audio/ogg; codecs=opus', seconds: 8 } },
    };
    const norm = normalize(raw, store, '256700000000@s.whatsapp.net');
    assert.strictEqual(norm.type, 'voice');
    assert.strictEqual(norm.status, 'read');
    assert.strictEqual(norm.media.ptt, true);
    assert.strictEqual(norm.media.url, '/v1/media/chat%20media/voice%20note%201.ogg');
    assert.deepStrictEqual(norm.reactions, [{ emoji: '👍', from: '256711223344@s.whatsapp.net', fromMe: false }]);

    const gifNorm = normalize({
      key: { id: 'gif1', remoteJid: '256711223344@s.whatsapp.net', fromMe: false },
      messageTimestamp: 1700000105,
      message: { videoMessage: { gifPlayback: true, mimetype: 'video/mp4' } },
    }, store, '256700000000@s.whatsapp.net');
    assert.strictEqual(gifNorm.type, 'gif');
    assert.strictEqual(gifNorm.media.gif, true);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('server GET /v1/media/* supports HTTP Range 206 Partial Content and 416', async () => {
  const http = require('http');
  const { createServer } = require('../app/src/main/assets/wa-toolkit/src/server');
  const cfg = makeTmpCfg({ port: 0 });
  fs.mkdirSync(cfg.mediaDir, { recursive: true });
  fs.writeFileSync(path.join(cfg.mediaDir, 'clip.mp3'), '0123456789ABCDEF');
  const fake = makeFakeBaileys({});
  const wa = new WhatsApp(cfg, { baileys: fake.baileys, pino: makeFakePino() });
  const srv = createServer({ wa, cfg, apiKey: 'test-key', log: () => {} });
  const reqRaw = (headers) => new Promise((resolve, reject) => {
    const req = http.request({
      host: '127.0.0.1',
      port: srv.server.address().port,
      path: '/v1/media/clip.mp3',
      headers: { Authorization: 'Bearer test-key', ...headers },
    }, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => resolve({ status: res.statusCode, headers: res.headers, body: Buffer.concat(chunks).toString('utf8') }));
    });
    req.on('error', reject);
    req.end();
  });
  try {
    await srv.listen();
    const full = await reqRaw({});
    assert.strictEqual(full.status, 200);
    assert.strictEqual(full.headers['accept-ranges'], 'bytes');
    assert.strictEqual(full.body, '0123456789ABCDEF');

    const part = await reqRaw({ Range: 'bytes=2-5' });
    assert.strictEqual(part.status, 206);
    assert.strictEqual(part.headers['content-range'], 'bytes 2-5/16');
    assert.strictEqual(part.headers['content-length'], '4');
    assert.strictEqual(part.body, '2345');

    const oob = await reqRaw({ Range: 'bytes=99-120' });
    assert.strictEqual(oob.status, 416);
    assert.strictEqual(oob.headers['content-range'], 'bytes */16');
  } finally {
    await srv.close();
    await wa.stop();
    fs.rmSync(cfg.root, { recursive: true, force: true });
  }
});

(async () => {
  let passed = 0;
  for (const t of tests) {
    try {
      await t.fn();
      console.log(`PASS: ${t.name}`);
      passed += 1;
    } catch (err) {
      console.error(`FAIL: ${t.name}\n  ${err.stack || err.message}`);
      process.exitCode = 1;
    }
  }
  console.log(`\n${passed}/${tests.length} wa-toolkit hardening tests passed.`);
})();
