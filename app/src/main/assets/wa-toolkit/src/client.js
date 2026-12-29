'use strict';
// WhatsApp client for personal chats, built on Baileys (WhiskeySockets).
// Emits: message, status, status-deleted, reaction, message-status, message-deleted,
//        message-edited, open, close, logged-out, contacts-synced, history, qr, pairing-code

const EventEmitter = require('events');
const fs = require('fs');
const J = require('./jid');
const { Store, tsOf } = require('./store');
const M = require('./messages');
const media = require('./media');
const { buildContent, buildStatus, validEmoji } = require('./send');

const { UserError, STATUS_JID } = J;
const delay = (ms) => new Promise((r) => setTimeout(r, ms));
const withTimeout = (p, ms, label) => {
  let t;
  return Promise.race([
    Promise.resolve(p).finally(() => clearTimeout(t)),
    new Promise((_, rej) => {
      t = setTimeout(() => rej(new Error(`${label} timed out`)), ms);
      t.unref?.();
    }),
  ]);
};
const RECEIPT = { 0: 'error', 1: 'pending', 2: 'sent', 3: 'delivered', 4: 'read', 5: 'played', ERROR: 'error', PENDING: 'pending', SERVER_ACK: 'sent', DELIVERY_ACK: 'delivered', READ: 'read', PLAYED: 'played' };
const FRESH_APPEND_S = 1800;  // allow live messages arriving as 'append' after sleep/reconnect (30 min)
const LIVE_APPEND_EMIT_S = 24 * 3600; // still push incoming 'append' messages within 24h so UI never misses them
const CONTACT_RESYNC_MS = 24 * 3600 * 1000;
const WATCHDOG_INTERVAL_MS = 25_000;
const WATCHDOG_IDLE_PING_MS = 35_000;
const CONNECT_STUCK_MS = 55_000;
const CLOSED_STUCK_MS = 45_000;

async function loadBaileys() {
  let mod;
  try { mod = await import('@whiskeysockets/baileys'); }
  catch (e) {
    const code = e && e.code ? String(e.code) : '';
    const msg = e && e.message ? String(e.message) : String(e);
    const wrapped = new Error(`Could not load @whiskeysockets/baileys (${code ? code + ': ' : ''}${msg}). Run "npm install" in this folder first.`);
    wrapped.code = code || 'BAILEYS_IMPORT_FAILED';
    wrapped.phase = 'baileys_import';
    wrapped.originalStack = e && e.stack ? String(e.stack).slice(0, 600) : '';
    throw wrapped;
  }
  const d = mod.default && typeof mod.default === 'object' ? mod.default : {};
  const pick = (k) => mod[k] ?? d[k];
  const make = typeof mod.default === 'function' ? mod.default : pick('makeWASocket');
  return {
    makeWASocket: make, useMultiFileAuthState: pick('useMultiFileAuthState'), DisconnectReason: pick('DisconnectReason'),
    fetchLatestBaileysVersion: pick('fetchLatestBaileysVersion'), fetchLatestWaWebVersion: pick('fetchLatestWaWebVersion'),
    makeCacheableSignalKeyStore: pick('makeCacheableSignalKeyStore'),
    Browsers: pick('Browsers'), downloadMediaMessage: pick('downloadMediaMessage'), BufferJSON: pick('BufferJSON'), ALL_WA_PATCH_NAMES: pick('ALL_WA_PATCH_NAMES'),
  };
}

class WhatsApp extends EventEmitter {
  constructor(cfg, deps = {}) {
    super();
    this.cfg = cfg;
    this.deps = deps;
    this.B = deps.baileys || null;
    this.sock = null;
    this.state = 'idle';           // idle connecting qr open closed logged_out
    this.own = null; this.ownLid = null;
    this.qr = null; this.pairing = null;
    this.attempt = 0; this.stopped = true; this.connecting = false;
    this.openedAt = 0;
    this.intentional = new WeakSet();
    this.checked = new Set();
    this.seenReactions = new Set();
    this.chain = Promise.resolve();
    this.timers = new Set();
    this._reconnectTimer = null;
    this._watchdogTimer = null;
    this._lastEventAt = 0;
    this._lastWsFrameAt = 0;
    this._lastBaileysEventAt = 0;
    this._upsertQueue = [];
    this._upsertDraining = false;
    this._upsertQueueGen = 0;
    this._connectingSince = 0;
    this._closedSince = 0;
    this._watchdogFailCount = 0;
    this._authDirGen = 0;
    this._lastError = null;
    this._lastPhase = 'idle';
    this._initError = null;
    this._lastDisconnect = null;
    this._versionErrors = [];
    this._moduleInfo = null;
    this._diagLog = [];
    this._onDiag = typeof deps.onDiag === 'function' ? deps.onDiag : null;
    this._retried405 = false;
    this._retried405Count = 0;
    this._skipVersionSource = null;
    this._autoRecover401Count = 0;
    this.versionInfo = null;
    this._pairedFor = null;
    this.store = null;
    this._syncDiag = this._freshSyncDiag();
  }

  _freshSyncDiag() {
    return {
      upsertsSeen: 0,
      messagesStored: 0,
      messagesSkipped: 0,
      lastMessageSkipReason: null,
      lastUpsertAt: 0,
      lastMessageStoredAt: 0,
      statusesSeen: 0,
      statusesStored: 0,
      statusesSkipped: 0,
      lastStatusSkipReason: null,
      lastStatusStoredAt: 0,
      stubEventsSeen: 0,
      appendWindowDropped: 0,
      wsFramesSeen: 0,
      lastWsFrameAt: 0,
      baileysEventsSeen: 0,
      lastBaileysEventAt: 0,
      upsertBatchesSeen: 0,
      upsertBatchesProcessed: 0,
      lastUpsertBatchAt: 0,
      lastUpsertProcessedAt: 0,
      messagesEmitted: 0,
      lastMessageEmittedAt: 0,
      pendingUpsertBatches: 0,
      pendingUpsertMessages: 0,
      oldestPendingUpsertAt: 0,
      lastUpsertBatchDurationMs: 0,
      maxUpsertBatchDurationMs: 0,
      lastUpsertQueueLagMs: 0,
      maxUpsertQueueLagMs: 0,
      receivedPendingNotifications: null,
      historySyncCount: 0,
      lastHistorySyncAt: 0,
      lastHistorySyncProgress: null,
      historySyncIsLatest: null,
    };
  }

  _updateQueueMetrics() {
    const q = this._upsertQueue;
    this._syncDiag.pendingUpsertBatches = q.length;
    let msgCount = 0;
    let oldest = 0;
    for (let i = 0; i < q.length; i++) {
      msgCount += q[i].msgCount;
      if (oldest === 0 || q[i].queuedAt < oldest) oldest = q[i].queuedAt;
    }
    this._syncDiag.pendingUpsertMessages = msgCount;
    this._syncDiag.oldestPendingUpsertAt = oldest;
  }

  _clearUpsertQueue() {
    this._upsertQueueGen += 1;
    this._upsertQueue.length = 0;
    this._upsertDraining = false;
    this._updateQueueMetrics();
  }

  log(...a) { if (this.cfg.logLevel !== 'silent' || a[0] === '!') console.log('[wa]', ...a.filter((x) => x !== '!')); }

  _recordDiag(stage, detail) {
    const text = detail == null ? '' : (typeof detail === 'string' ? detail : JSON.stringify(detail));
    const entry = { at: Date.now(), stage: String(stage || 'info'), detail: text.slice(0, 400) };
    this._diagLog.push(entry);
    if (this._diagLog.length > 20) this._diagLog.splice(0, this._diagLog.length - 20);
    if (this._onDiag) {
      try { this._onDiag({ ...entry, lastError: this._lastError || null }); } catch {}
    }
  }

  _formatErrorText(err) {
    if (!err) return 'unknown error';
    const name = err.name ? String(err.name) : '';
    const code = err.code ? String(err.code) : (err.output && err.output.statusCode != null ? String(err.output.statusCode) : '');
    const msg = (err.output && err.output.payload && err.output.payload.message) || err.message || String(err);
    const prefix = [name && name !== 'Error' ? name : '', code].filter(Boolean).join('/');
    const full = prefix ? `${prefix}: ${msg}` : String(msg);
    return full.slice(0, 300);
  }

  _inspectModuleExports(B) {
    const safe = B || {};
    const keys = [
      'makeWASocket', 'useMultiFileAuthState', 'DisconnectReason',
      'fetchLatestBaileysVersion', 'fetchLatestWaWebVersion', 'makeCacheableSignalKeyStore',
      'Browsers', 'downloadMediaMessage', 'BufferJSON', 'ALL_WA_PATCH_NAMES',
    ];
    const info = {};
    for (const k of keys) info[k] = safe[k] != null;
    return info;
  }

  _disconnectReasonName(code) {
    const R = (this.B && this.B.DisconnectReason) || {};
    if (code == null) return 'UNKNOWN';
    if (code === R.loggedOut || code === 401) return 'LOGGED_OUT';
    if (code === 405) return 'VERSION_OUTDATED';
    if (code === R.restartRequired || code === 515) return 'RESTART_REQUIRED';
    if (code === R.connectionReplaced || code === 440) return 'CONNECTION_REPLACED';
    if (code === R.connectionClosed || code === 428) return 'CONNECTION_CLOSED';
    if (code === R.timedOut || code === 408) return 'TIMED_OUT';
    if (code === R.connectionLost) return 'CONNECTION_LOST';
    if (code === R.badSession || code === 500) return 'BAD_SESSION';
    if (code === R.multideviceMismatch || code === 411) return 'MULTIDEVICE_MISMATCH';
    if (code === R.unavailableService || code === 503) return 'SERVICE_UNAVAILABLE';
    if (code === R.forbidden || code === 403) return 'FORBIDDEN';
    return 'CODE_' + String(code);
  }

  async start() {
    if (!this.stopped) return;
    this._initError = null;
    this._lastDisconnect = null;
    this._versionErrors = [];
    this._lastError = null;
    let phase = 'baileys_import';
    try {
      this._lastPhase = phase;
      if (!this.B) {
        this._recordDiag('baileys_import', 'Loading @whiskeysockets/baileys');
        this.B = await loadBaileys();
      }
      phase = 'baileys_exports';
      this._lastPhase = phase;
      this._moduleInfo = this._inspectModuleExports(this.B);
      const required = ['makeWASocket', 'useMultiFileAuthState', 'makeCacheableSignalKeyStore'];
      const missing = required.filter((k) => typeof this.B[k] !== 'function');
      if (missing.length) {
        throw new Error(`Baileys module missing required exports: ${missing.join(', ')}`);
      }
      phase = 'logger_init';
      this._lastPhase = phase;
      const pino = this.deps.pino || require('pino');
      this.logger = pino({ level: this.cfg.logLevel });
      phase = 'auth_dir';
      this._lastPhase = phase;
      fs.mkdirSync(this.cfg.authDir, { recursive: true, mode: 0o700 });
      phase = 'store_init';
      this._lastPhase = phase;
      if (!this.store) this.store = new Store({ dir: this.cfg.storeDir, maxPerChat: this.cfg.maxMessagesPerChat, json: this.B.BufferJSON || JSON });
    } catch (err) {
      const effectivePhase = (err && err.phase) || phase;
      const detail = this._formatErrorText(err);
      this._lastPhase = effectivePhase;
      this._initError = `${effectivePhase}: ${detail}`;
      this._lastError = this._initError;
      this._recordDiag(effectivePhase, { error: detail, code: (err && err.code) || null, stack: (err && (err.originalStack || err.stack) ? String(err.originalStack || err.stack).slice(0, 400) : '') });
      throw err;
    }
    this.stopped = false;
    this.attempt = 0;
    this._retried405 = false;
    this._retried405Count = 0;
    this._skipVersionSource = null;
    this._closedSince = 0;
    this._connectingSince = 0;
    this._watchdogFailCount = 0;
    this._lastEventAt = Date.now();
    this._startWatchdog();
    await this._connect();
  }

  async stop() {
    this.stopped = true;
    this.connecting = false;
    this._clearReconnectTimer();
    this._clearUpsertQueue();
    this._watchdogTimer = null;
    for (const t of this.timers) { clearTimeout(t); clearInterval(t); }
    this.timers.clear();
    if (this.sock) { this.intentional.add(this.sock); try { this.sock.end(undefined); } catch {} }
    this.sock = null;
    this.qr = null;
    this.pairing = null;
    this._pairedFor = null;
    this._connectingSince = 0;
    this._closedSince = 0;
    this._watchdogFailCount = 0;
    this.state = 'idle';
    this.store?.flush();
  }

  _clearReconnectTimer() {
    if (this._reconnectTimer) {
      clearTimeout(this._reconnectTimer);
      this.timers.delete(this._reconnectTimer);
      this._reconnectTimer = null;
    }
  }

  _later(fn, ms) { const t = setTimeout(() => { this.timers.delete(t); fn(); }, ms); t.unref?.(); this.timers.add(t); return t; }
  _setState(s) { if (this.state !== s) { this.state = s; } }

  _isValidVersion(v) {
    return Array.isArray(v) && v.length === 3 && v.every((n) => Number.isInteger(n) && n >= 0);
  }

  _recordVersionError(source, message, code = null, isLatest = null) {
    this._versionErrors.push({
      source,
      message: String(message || 'unknown error').slice(0, 240),
      code: code ? String(code) : null,
      isLatest,
      at: Date.now(),
    });
    if (this._versionErrors.length > 8) this._versionErrors.splice(0, this._versionErrors.length - 8);
    this._recordDiag('version_lookup', `${source}: ${String(message || 'failed').slice(0, 200)}`);
  }

  async _resolveWaVersion(B) {
    const candidates = [];
    if (this._skipVersionSource === 'both') {
      this.versionInfo = { version: null, source: 'default', isLatest: null };
      this._recordDiag('version_lookup', 'skipping remote version lookups; using Baileys built-in default version');
      return undefined;
    }
    if (typeof B.fetchLatestWaWebVersion === 'function' && this._skipVersionSource !== 'waWeb') {
      candidates.push({ source: 'waWeb', fn: () => B.fetchLatestWaWebVersion(), requireLatest: true });
    } else if (typeof B.fetchLatestWaWebVersion !== 'function') {
      this._recordVersionError('waWeb', 'fetchLatestWaWebVersion export missing');
    }
    if (typeof B.fetchLatestBaileysVersion === 'function' && this._skipVersionSource !== 'baileys') {
      candidates.push({ source: 'baileys', fn: () => B.fetchLatestBaileysVersion(), requireLatest: false });
    } else if (typeof B.fetchLatestBaileysVersion !== 'function') {
      this._recordVersionError('baileys', 'fetchLatestBaileysVersion export missing');
    }
    for (const c of candidates) {
      try {
        const res = await withTimeout(Promise.resolve(c.fn()), 8000, `${c.source} version lookup`);
        if (!res) {
          this._recordVersionError(c.source, 'empty result');
          continue;
        }
        if (res.error) {
          this._recordVersionError(c.source, this._formatErrorText(res.error), res.error.code || null, res.isLatest ?? null);
          continue;
        }
        if (!this._isValidVersion(res.version)) {
          this._recordVersionError(c.source, `invalid version: ${JSON.stringify(res.version)}`, null, res.isLatest ?? null);
          continue;
        }
        if (c.requireLatest && res.isLatest === false) {
          this._recordVersionError(c.source, `returned stale version ${res.version.join('.')}`, null, false);
          continue;
        }
        this.versionInfo = { version: res.version, source: c.source, isLatest: res.isLatest !== false };
        this._recordDiag('version_lookup', `resolved ${res.version.join('.')} from ${c.source}`);
        return res.version;
      } catch (err) {
        this._recordVersionError(c.source, this._formatErrorText(err), err && err.code ? err.code : null, null);
      }
    }
    this.versionInfo = { version: null, source: 'default', isLatest: null };
    this._recordDiag('version_lookup', 'falling back to Baileys built-in default version');
    return undefined;
  }

  _selectBrowser(B) {
    const br = B.Browsers || {};
    return br.macOS?.('Chrome') || br.ubuntu?.('Chrome') || undefined;
  }

  // ── connection ──────────────────────────────────────────────────────
  async _connect() {
    if (this.connecting || this.stopped) return;
    this.connecting = true;
    this._connectingSince = Date.now();
    this._closedSince = 0;
    let phase = 'auth_state_load';
    try {
      this._clearReconnectTimer();
      this._setState('connecting');
      this._lastPhase = phase;
      const B = this.B;
      const authGen = this._authDirGen;
      const { state, saveCreds } = await B.useMultiFileAuthState(this.cfg.authDir);
      if (this.stopped || authGen !== this._authDirGen) return;
      phase = 'version_lookup';
      this._lastPhase = phase;
      // Bounded fallback chain: live WA Web sw.js -> Baileys repo version -> Baileys built-in default.
      const version = await this._resolveWaVersion(B);
      if (this.stopped || authGen !== this._authDirGen) return;
      if (this.sock) {
        const prev = this.sock;
        this.intentional.add(prev);
        this.sock = null;
        try { prev.end(undefined); } catch {}
      }
      phase = 'socket_create';
      this._lastPhase = phase;
      const desktop = this.cfg.syncFullHistory;
      const browser = this._selectBrowser(B);
      const sock = B.makeWASocket({
        version,
        logger: this.logger,
        browser,
        auth: { creds: state.creds, keys: B.makeCacheableSignalKeyStore(state.keys, this.logger) },
        markOnlineOnConnect: false,            // keeps push notifications flowing to your phone
        syncFullHistory: desktop,
        generateHighQualityLinkPreview: false,
        keepAliveIntervalMs: 15_000,
        connectTimeoutMs: 60_000,
        defaultQueryTimeoutMs: 60_000,
        retryRequestDelayMs: 500,
        shouldIgnoreJid: (jid) => J.isExcluded(jid),     // groups, channels, broadcast lists: never even processed
        getMessage: async (key) => this.store.getProto(key),
      });
      phase = 'event_bind';
      this._lastPhase = phase;
      this.sock = sock;
      this._lastEventAt = Date.now();
      this._bind(sock, state, saveCreds, authGen);
      this._lastPhase = 'awaiting_socket_events';
      const browserLabel = Array.isArray(browser) ? browser.join('/') : 'default';
      this._recordDiag('socket_created', `version=${version ? version.join('.') : 'default'} source=${this.versionInfo ? this.versionInfo.source : 'unknown'} browser=${browserLabel}`);
    } catch (err) {
      const detail = this._formatErrorText(err);
      this._lastPhase = phase;
      this._lastError = `connect failed at ${phase}: ${detail}`;
      this._recordDiag('connect_error', { phase, message: detail, code: (err && err.code) || null, stack: err && err.stack ? String(err.stack).slice(0, 400) : '' });
      this.log('!', this._lastError);
      this._scheduleReconnect();
    } finally { this.connecting = false; }
  }

  _scheduleReconnect(fast = false) {
    if (this.stopped) return;
    this._clearReconnectTimer();
    this.attempt += 1;
    const ms = fast ? 500 : Math.min(30_000, 1000 * 2 ** Math.min(this.attempt, 5)) + Math.floor(Math.random() * 500);
    this._reconnectTimer = this._later(() => { this._reconnectTimer = null; this._connect(); }, ms);
  }

  _bind(sock, state, saveCreds, authGen) {
    const touchWs = () => {
      const now = Date.now();
      this._lastWsFrameAt = now;
      this._lastEventAt = now;
      this._syncDiag.wsFramesSeen += 1;
      this._syncDiag.lastWsFrameAt = now;
      this._watchdogFailCount = 0;
    };
    const touchEvent = () => {
      const now = Date.now();
      this._lastBaileysEventAt = now;
      this._lastEventAt = now;
      this._syncDiag.baileysEventsSeen += 1;
      this._syncDiag.lastBaileysEventAt = now;
      this._watchdogFailCount = 0;
    };
    const live = (fn) => (...a) => {
      if (sock === this.sock && !this.stopped) {
        touchEvent();
        return fn(...a);
      }
    };
    const guard = (fn) => live((...a) => { try { const r = fn(...a); if (r && r.catch) r.catch((e) => this.log('!', `handler error: ${e.message}`)); } catch (e) { this.log('!', `handler error: ${e.message}`); } });
    // Track low-level WebSocket frames separately from Baileys application events and message upserts.
    try {
      const ws = sock.ws;
      if (ws && typeof ws.on === 'function') {
        ws.on('message', () => { if (sock === this.sock && !this.stopped) touchWs(); });
        ws.on('pong', () => { if (sock === this.sock && !this.stopped) touchWs(); });
        ws.on('close', () => {
          if (sock !== this.sock || this.stopped || this.intentional.has(sock)) return;
          if (this.state === 'open') {
            this._closedSince = Date.now();
            this._setState('closed');
            this._scheduleReconnect(false);
          }
        });
      }
    } catch {}
    sock.ev.on('creds.update', live(async () => {
      if (this.intentional.has(sock) || authGen !== this._authDirGen) return;
      try { await saveCreds(); } catch (e) { this.log('!', `could not save credentials: ${e.message}`); }
    }));
    sock.ev.on('connection.update', guard((u) => this._onConnection(sock, state, u)));
    sock.ev.on('contacts.upsert', guard((c) => this._contacts(c)));
    sock.ev.on('contacts.update', guard((c) => this._contacts(c)));
    sock.ev.on('lid-mapping.update', guard((m) => this._lidMap(m)));
    sock.ev.on('messaging-history.set', guard((h) => this._history(h)));
    sock.ev.on('chats.upsert', guard((cs) => { for (const c of cs || []) this.store.noteChat(c.id, { lastMessageAt: Number(c.conversationTimestamp) || 0 }); }));
    sock.ev.on('messages.upsert', live((u) => {
      if (!u || !Array.isArray(u.messages)) return;
      this._enqueueUpsert(u);
    }));
    sock.ev.on('messages.update', guard((u) => this._receipts(u)));
    sock.ev.on('messages.reaction', guard((r) => this._reactionEvents(r)));
  }

  _enqueueUpsert(u) {
    if (this.stopped) return;
    const now = Date.now();
    const type = u.type || 'notify';
    const msgCount = Array.isArray(u.messages) ? u.messages.length : 0;
    const entry = { u, type, msgCount, queuedAt: now };
    this._syncDiag.upsertBatchesSeen += 1;
    this._syncDiag.lastUpsertBatchAt = now;
    if (type === 'notify') {
      // Process live 'notify' batches ahead of unstarted history 'append' backlog batches,
      // while preserving FIFO ordering among 'notify' batches and never dropping any message.
      let insertAt = this._upsertQueue.length;
      for (let i = 0; i < this._upsertQueue.length; i++) {
        if (this._upsertQueue[i].type !== 'notify') {
          insertAt = i;
          break;
        }
      }
      this._upsertQueue.splice(insertAt, 0, entry);
    } else {
      this._upsertQueue.push(entry);
    }
    this._updateQueueMetrics();
    this._drainUpserts();
  }

  _drainUpserts() {
    if (this._upsertDraining || this.stopped || this._upsertQueue.length === 0) return;
    this._upsertDraining = true;
    const queueGen = this._upsertQueueGen;
    Promise.resolve().then(async () => {
      try {
        while (!this.stopped && queueGen === this._upsertQueueGen && this._upsertQueue.length > 0) {
          const entry = this._upsertQueue.shift();
          this._updateQueueMetrics();
          const startedAt = Date.now();
          const lagMs = Math.max(0, startedAt - entry.queuedAt);
          this._syncDiag.lastUpsertQueueLagMs = lagMs;
          if (lagMs > this._syncDiag.maxUpsertQueueLagMs) {
            this._syncDiag.maxUpsertQueueLagMs = lagMs;
          }
          try {
            await this._upsert(entry.u);
          } catch (e) {
            this.log('!', `message handler: ${e.message}`);
          }
          const finishedAt = Date.now();
          const durMs = Math.max(0, finishedAt - startedAt);
          this._syncDiag.upsertBatchesProcessed += 1;
          this._syncDiag.lastUpsertProcessedAt = finishedAt;
          this._syncDiag.lastUpsertBatchDurationMs = durMs;
          if (durMs > this._syncDiag.maxUpsertBatchDurationMs) {
            this._syncDiag.maxUpsertBatchDurationMs = durMs;
          }
        }
      } finally {
        if (queueGen === this._upsertQueueGen) {
          this._upsertDraining = false;
          this._updateQueueMetrics();
          if (!this.stopped && this._upsertQueue.length > 0) {
            this._drainUpserts();
          }
        }
      }
    });
  }

  async _onConnection(sock, state, u) {
    if (typeof u.receivedPendingNotifications === 'boolean') {
      this._syncDiag.receivedPendingNotifications = u.receivedPendingNotifications;
      this._recordDiag('pending_notifications', String(u.receivedPendingNotifications));
    }
    if (u.qr) {
      this._autoRecover401Count = 0;
      this._connectingSince = 0;
      this._closedSince = 0;
      this.qr = u.qr; this._setState('qr');
      this._lastPhase = 'qr_ready';
      this._recordDiag('qr_ready', 'QR available (payload omitted)');
      if (this.cfg.pairNumber && !state.creds?.registered) await this._autoPair(sock);
      else {
        this.emit('qr', u.qr);
        if (this.cfg.printQr) { try { console.log('\nScan this QR in WhatsApp > Linked devices > Link a device:'); require('qrcode-terminal').generate(u.qr, { small: true }); } catch {} }
      }
    }
    if (u.connection === 'open') {
      this._clearReconnectTimer();
      this.attempt = 0; this.qr = null; this.pairing = null; this._pairedFor = null; this.openedAt = Date.now();
      this._connectingSince = 0; this._closedSince = 0; this._watchdogFailCount = 0; this._lastEventAt = Date.now();
      this._retried405 = false; this._retried405Count = 0; this._skipVersionSource = null; this._autoRecover401Count = 0;
      this._lastError = null; this._initError = null; this._lastDisconnect = null;
      this._lastPhase = 'open';
      const user = sock.user || {};
      this.own = J.normalize(user.id); this.ownLid = J.normalize(user.lid);
      if (this.own) {
        if (this.store.meta.owner && this.store.meta.owner !== this.own) {
          this.log('!', 'A different WhatsApp number was linked — clearing the old number\'s contacts and messages.');
          this.store.reset();
        }
        if (this.ownLid) this.store.link(this.own, this.ownLid);
        this.store.meta.owner = this.own; this.store._touch('contacts');
      }
      this._setState('open');
      this._recordDiag('open', 'WhatsApp connection opened');
      this.log('!', `connected as ${this.own ? '+' + J.phoneOf(this.own) : '(unknown number)'}`);
      this.emit('open', { jid: this.own });
      sock.sendPresenceUpdate('unavailable').catch(() => {});
      const due = !this.store.meta.contactsSyncedAt || Date.now() - this.store.meta.contactsSyncedAt > CONTACT_RESYNC_MS;
      if (due) this._later(() => this.syncContacts().catch((e) => this.log('!', `contact sync: ${e.message}`)), 8000);
    }
    if (u.connection === 'close') {
      const err = u.lastDisconnect?.error;
      const code = err?.output?.statusCode ?? err?.statusCode ?? err?.code ?? null;
      const errName = err?.name ? String(err.name) : '';
      const errCode = err?.code ? String(err.code) : '';
      const errMsg = String((err?.output?.payload?.message || err?.message || (err && typeof err !== 'object' ? err : '')) || '').slice(0, 300);
      const dataRaw = err?.output?.payload?.error || (typeof err?.data === 'string' ? err.data : '');
      const R = this.B.DisconnectReason || {};
      if (this.intentional.has(sock)) return;
      this.sock = null;
      this.qr = null;
      this.pairing = null;
      this._pairedFor = null;
      this._connectingSince = 0;
      this._closedSince = Date.now();
      this._lastPhase = 'closed';
      const reasonName = this._disconnectReasonName(code);
      if (code === R.loggedOut) {
        this._clearReconnectTimer();
        this._setState('logged_out');
        const maxAutoRecover = 2;
        const canAutoRecover = this.cfg.autoRecoverLoggedOut !== false && !this.stopped && this._autoRecover401Count < maxAutoRecover;
        const baseErr = 'Logged out from the phone. Clear session or log out and link again.';
        this._lastError = canAutoRecover
          ? `Session rejected (401 LOGGED_OUT) — clearing failed session and restarting for pairing (attempt ${this._autoRecover401Count + 1}/${maxAutoRecover}).`
          : baseErr;
        this._lastDisconnect = { code: code ?? null, reason: 'LOGGED_OUT', errName: errName || null, errCode: errCode || null, message: errMsg || baseErr, data: dataRaw ? String(dataRaw).slice(0, 200) : null, fatal: !canAutoRecover, retryingFallback: canAutoRecover, at: Date.now() };
        this._recordDiag('close', this._lastError);
        this.log('!', this._lastError);
        this.emit('close', { code: code || null, fatal: !canAutoRecover, retryingFallback: canAutoRecover, reason: 'LOGGED_OUT', message: this._lastError, errName: errName || null, errCode: errCode || null });
        this.emit('logged-out');
        if (canAutoRecover) {
          this._autoRecover401Count += 1;
          const recoverAttempt = this._autoRecover401Count;
          this._recordDiag('auto_recover_401', `Clearing invalidated auth directory (attempt ${recoverAttempt}/${maxAutoRecover}) and restarting for pairing`);
          this._reconnectTimer = this._later(() => {
            this._reconnectTimer = null;
            if (this.stopped) return;
            try {
              this._authDirGen += 1;
              fs.rmSync(this.cfg.authDir, { recursive: true, force: true });
              fs.mkdirSync(this.cfg.authDir, { recursive: true, mode: 0o700 });
              this.own = null; this.ownLid = null;
              this.qr = null; this.pairing = null; this._pairedFor = null;
              this._retried405 = false; this._retried405Count = 0; this._skipVersionSource = null;
              this.attempt = 0;
              this._connect();
            } catch (recErr) {
              this._lastError = `Automatic session recovery failed: ${this._formatErrorText(recErr)}`;
              this._recordDiag('auto_recover_401_error', this._lastError);
              this.log('!', this._lastError);
            }
          }, 1200);
        }
        return;
      }
      if (code === 405) {
        const retry405 = this._retried405Count || 0;
        if (retry405 < 2) {
          this._retried405 = true;
          this._retried405Count = retry405 + 1;
          this._skipVersionSource = retry405 === 0 ? (this.versionInfo?.source || 'waWeb') : 'both';
          this._lastError = `WhatsApp returned HTTP 405 for version source "${this.versionInfo?.source || 'unknown'}". Retrying with fallback (${this._retried405Count}/2: skip=${this._skipVersionSource}).`;
          this._lastDisconnect = { code: 405, reason: 'VERSION_OUTDATED', errName: errName || null, errCode: errCode || null, message: errMsg || this._lastError, data: dataRaw ? String(dataRaw).slice(0, 200) : null, fatal: false, retryingFallback: true, at: Date.now() };
          this._recordDiag('close', this._lastError);
          this.log('!', this._lastError);
          this._setState('closed');
          this.emit('close', { code: 405, fatal: false, retryingFallback: true, reason: 'VERSION_OUTDATED', message: this._lastError, errName: errName || null, errCode: errCode || null });
          return this._scheduleReconnect(true);
        }
        this._clearReconnectTimer();
        this._setState('closed');
        this._lastError = 'WhatsApp rejected client version (HTTP 405) after fallback retries. Automatic reconnect stopped — restart after checking WhatsApp Web version or Baileys compatibility.';
        this._lastDisconnect = { code: 405, reason: 'VERSION_OUTDATED', errName: errName || null, errCode: errCode || null, message: errMsg || this._lastError, data: dataRaw ? String(dataRaw).slice(0, 200) : null, fatal: true, retryingFallback: false, at: Date.now() };
        this._recordDiag('close', this._lastError);
        this.log('!', this._lastError);
        this.emit('close', { code: 405, fatal: true, reason: 'VERSION_OUTDATED', message: this._lastError, errName: errName || null, errCode: errCode || null });
        return;
      }
      const isReplaced = code === R.connectionReplaced;
      const detailParts = [`code=${code ?? 'unknown'}`, `reason=${reasonName}`];
      if (errCode && errCode !== String(code)) detailParts.push(`errCode=${errCode}`);
      if (errName && errName !== 'Error') detailParts.push(`errName=${errName}`);
      const closeMsg = isReplaced
        ? 'Another session replaced this one; retrying with backoff.'
        : `Connection closed (${detailParts.join(', ')})${errMsg ? ': ' + errMsg : (dataRaw ? ': ' + String(dataRaw).slice(0, 160) : ' — no error message provided by Baileys')}`;
      this._lastError = closeMsg;
      this._lastDisconnect = {
        code: code ?? null,
        reason: reasonName,
        errName: errName || null,
        errCode: errCode || null,
        message: errMsg || closeMsg,
        data: dataRaw ? String(dataRaw).slice(0, 200) : null,
        fatal: false,
        retryingFallback: false,
        at: Date.now(),
      };
      this._recordDiag('close', closeMsg);
      this.log('!', closeMsg);
      this.emit('close', {
        code: code ?? null,
        fatal: false,
        reason: reasonName,
        message: closeMsg,
        errName: errName || null,
        errCode: errCode || null,
      });
      this._setState('closed');
      if (code === R.restartRequired) return this._scheduleReconnect(true);
      if (isReplaced) { this.attempt = Math.max(this.attempt, 3); }
      this._scheduleReconnect();
    }
  }

  async _autoPair(sock) {
    if (this._pairedFor === sock || sock !== this.sock || this.stopped) return;
    this._pairedFor = sock;
    try {
      await delay(1500);
      if (sock !== this.sock || this.stopped || sock.authState?.creds?.registered) return;
      const code = await withTimeout(Promise.resolve(sock.requestPairingCode(this.cfg.pairNumber)), 20_000, 'pairing code request');
      if (sock !== this.sock || this.stopped) return;
      if (!code || typeof code !== 'string') throw new Error('WhatsApp returned an empty pairing code.');
      this.pairing = { code, number: this.cfg.pairNumber, at: Date.now(), status: 'pending_confirmation' };
      console.log(`\nPairing code for +${this.cfg.pairNumber}: ${code}\nOn the phone: WhatsApp > Linked devices > Link a device > Link with phone number instead.\n`);
      this.emit('pairing-code', { number: this.cfg.pairNumber, status: 'pending_confirmation' });
    } catch (e) {
      if (this._pairedFor === sock) this._pairedFor = null;
      this.pairing = null;
      this._lastError = `could not get a pairing code: ${e.message}`;
      this.log('!', this._lastError);
      this.emit('pairing-error', { number: this.cfg.pairNumber, error: e.message });
    }
  }

  /** Request a pairing code for a number (only while waiting to be linked). */
  async requestPairing(number) {
    const digits = String(number || '').replace(/\D/g, '');
    if (digits.length < 7 || digits.length > 15) throw new UserError('number must be digits with country code.');
    if (this.state === 'open' || this.sock?.authState?.creds?.registered) {
      throw new UserError('Already linked.', 'ALREADY_LINKED', 409);
    }
    if (this.state !== 'qr' || !this.sock) {
      throw new UserError('Not ready to pair yet — wait a few seconds and retry.', 'NOT_PAIRABLE', 409);
    }
    const sock = this.sock;
    try {
      const code = await withTimeout(Promise.resolve(sock.requestPairingCode(digits)), 20_000, 'pairing code request');
      if (sock !== this.sock || this.stopped) {
        throw new UserError('Connection changed before pairing completed. Retry once QR state is ready.', 'NOT_PAIRABLE', 409);
      }
      if (!code || typeof code !== 'string') {
        throw new UserError('WhatsApp did not return a pairing code.', 'PAIRING_FAILED', 502);
      }
      this.pairing = { code, number: digits, at: Date.now(), status: 'pending_confirmation' };
      this._lastError = null;
      return {
        code,
        number: digits,
        status: 'pending_confirmation',
        note: 'Enter this code on your phone to finish linking; authentication is not complete until WhatsApp opens the session.',
      };
    } catch (e) {
      this.pairing = null;
      this._lastError = `Pairing code request failed: ${e.message}`;
      this.emit('pairing-error', { number: digits, error: e.message });
      if (e instanceof UserError) throw e;
      throw new UserError(this._lastError, 'PAIRING_FAILED', 502);
    }
  }

  async logout() {
    this._clearReconnectTimer();
    this._authDirGen += 1;
    const sock = this.sock;
    this.sock = null;
    if (sock) { this.intentional.add(sock); try { await withTimeout(sock.logout(), 10000, 'logout'); } catch {} try { sock.end(undefined); } catch {} }
    fs.rmSync(this.cfg.authDir, { recursive: true, force: true });
    fs.mkdirSync(this.cfg.authDir, { recursive: true, mode: 0o700 });
    this.store?.reset();
    this.own = null; this.ownLid = null;
    this.qr = null; this.pairing = null; this._pairedFor = null;
    this._lastError = null; this._retried405 = false; this._retried405Count = 0; this._skipVersionSource = null; this._autoRecover401Count = 0;
    this._clearUpsertQueue();
    this._syncDiag = this._freshSyncDiag();
    this._setState('logged_out');
  }

  _forceReconnect(reason, err = null) {
    if (this.stopped) return;
    const sock = this.sock;
    this._lastError = reason;
    this._lastDisconnect = {
      code: null,
      reason: 'WATCHDOG_TIMEOUT',
      errName: err?.name || null,
      errCode: err?.code || null,
      message: reason,
      data: null,
      fatal: false,
      retryingFallback: true,
      at: Date.now(),
    };
    this._recordDiag('close', reason);
    this.log('!', reason);
    if (sock) {
      this.intentional.add(sock);
      try { sock.end(undefined); } catch {}
    }
    this.sock = null;
    this.qr = null;
    this.pairing = null;
    this._pairedFor = null;
    this.connecting = false;
    this._connectingSince = 0;
    this._closedSince = Date.now();
    this._watchdogFailCount = 0;
    this._setState('closed');
    this._scheduleReconnect(true);
  }

  _startWatchdog() {
    if (this._watchdogTimer) {
      clearInterval(this._watchdogTimer);
      this.timers.delete(this._watchdogTimer);
      this._watchdogTimer = null;
    }
    // Keeps the socket live: checks every 25s, catches idle/stuck/closed states and dead open sockets.
    const t = setInterval(async () => {
      if (this.stopped) return;
      const now = Date.now();
      if (this.state === 'qr' || this.state === 'logged_out') return;
      if (this.state === 'idle') {
        if (!this.connecting) this._connect().catch(() => {});
        return;
      }
      if (this.state === 'closed') {
        if (!this._reconnectTimer && !this.connecting) {
          const isFatal405 = this._lastDisconnect?.code === 405 && this._lastDisconnect?.fatal;
          if (!isFatal405 || (this._closedSince && now - this._closedSince >= CLOSED_STUCK_MS)) {
            this._scheduleReconnect(false);
          }
        }
        return;
      }
      if (this.state === 'connecting') {
        if (this._connectingSince && now - this._connectingSince >= CONNECT_STUCK_MS) {
          this._forceReconnect(`Connection stuck in connecting for ${Math.round((now - this._connectingSince) / 1000)}s — reconnecting`);
        }
        return;
      }
      if (this.state !== 'open') return;
      if (!this.sock) {
        this._forceReconnect('Socket missing while state was open — reconnecting');
        return;
      }
      const sock = this.sock;
      const wsReady = sock.ws?.readyState;
      if (typeof wsReady === 'number' && wsReady > 1) {
        this._forceReconnect(`WebSocket closed (readyState=${wsReady}) — reconnecting`);
        return;
      }
      // Use Baileys application events (not raw WS ping/pong frames) to decide whether to skip
      // the active socket probe. A quiet chat passes sendPresenceUpdate and is never reconnected.
      if (this._lastBaileysEventAt && now - this._lastBaileysEventAt < WATCHDOG_IDLE_PING_MS) {
        this._watchdogFailCount = 0;
        return;
      }
      try {
        if (sock.ws && typeof sock.ws.ping === 'function' && wsReady === 1) {
          sock.ws.ping();
        }
        await withTimeout(sock.sendPresenceUpdate('unavailable'), 12_000, 'health check');
        if (this.stopped || sock !== this.sock) return;
        this._watchdogFailCount = 0;
      } catch (e) {
        if (this.stopped || sock !== this.sock) return;
        this._watchdogFailCount += 1;
        this.log('!', `watchdog ping failed (${this._watchdogFailCount}/2): ${e.message}`);
        if (this._watchdogFailCount >= 2 || (typeof wsReady === 'number' && wsReady > 1)) {
          this._forceReconnect(`Watchdog closed dead connection: ${e.message}`, e);
        }
      }
    }, WATCHDOG_INTERVAL_MS);
    t.unref?.();
    this._watchdogTimer = t;
    this.timers.add(t);
  }

  _need() {
    if (this.state !== 'open' || !this.sock) throw new UserError(`WhatsApp is not connected (state: ${this.state}).`, 'NOT_CONNECTED', 503);
    return this.sock;
  }

  status() {
    const c = this.store ? this.store.listContacts({ limit: 0 }) : { total: 0 };
    const saved = this.store ? this.store.listContacts({ saved: true, limit: 0 }).total : 0;
    const syncedAt = this.store ? (this.store.meta.contactsSyncedAt || null) : null;
    const pairingState = this.state === 'open'
      ? 'paired'
      : (this.pairing ? 'pending_confirmation' : (this.state === 'qr' ? 'qr_ready' : 'not_ready'));
    return {
      state: this.state, jid: this.own, phone: this.own ? J.phoneOf(this.own) : null,
      uptimeSeconds: this.state === 'open' ? Math.floor((Date.now() - this.openedAt) / 1000) : 0,
      waitingForLink: this.state === 'qr', pairingCodeIssued: !!this.pairing,
      pairingState,
      pairing: this.pairing ? { number: this.pairing.number, at: this.pairing.at, status: this.pairing.status || 'pending_confirmation' } : null,
      lastError: this._lastError || null,
      reconnectAttempt: this.attempt,
      version: this.versionInfo,
      contacts: { total: c.total, saved, syncedAt },
      baileysLoaded: !!this.B,
      lastPhase: this._lastPhase || 'idle',
      initError: this._initError || null,
      lastDisconnect: this._lastDisconnect || null,
      versionErrors: this._versionErrors.slice(),
      moduleInfo: this._moduleInfo || null,
      recentDiag: this._diagLog.slice(-15),
      syncDiag: { ...this._syncDiag },
      lastEventAt: this._lastEventAt || null,
      lastWsFrameAt: this._lastWsFrameAt || null,
      lastBaileysEventAt: this._lastBaileysEventAt || null,
      receivedPendingNotifications: this._syncDiag.receivedPendingNotifications,
      wsReadyState: typeof this.sock?.ws?.readyState === 'number' ? this.sock.ws.readyState : null,
    };
  }

  // ── contacts ────────────────────────────────────────────────────────
  _contacts(list) {
    let n = 0;
    for (const c of list || []) if (this.store.upsertContact(c)) n++;
    if (n && !this._cEmit) this._cEmit = this._later(() => { this._cEmit = null; this.emit('contacts-updated', { total: this.store.listContacts({ limit: 0 }).total }); }, 1500);
  }

  _lidMap(m) {
    for (const x of [].concat(m || [])) {
      const pn = x.pn || x.phoneNumber, lid = x.lid;
      if (pn && lid) this.store.link(pn.includes('@') ? pn : `${pn}@s.whatsapp.net`, lid.includes('@') ? lid : `${lid}@lid`);
    }
  }

  _history(h) {
    this._syncDiag.historySyncCount += 1;
    this._syncDiag.lastHistorySyncAt = Date.now();
    this._syncDiag.lastHistorySyncProgress = h.progress ?? null;
    this._syncDiag.historySyncIsLatest = !!h.isLatest;
    for (const c of h.contacts || []) this.store.upsertContact(c);
    for (const c of h.chats || []) { if (J.isPersonal(c.id)) this.store.noteChat(c.id, { lastMessageAt: Number(c.conversationTimestamp) || 0 }); }
    for (const raw of h.messages || []) {
      if (!raw?.key || !raw.message) continue;
      if (J.isStatus(raw.key.remoteJid)) {
        try { this._status(raw, { fromHistory: true }); } catch {}
        continue;
      }
      if (!J.isPersonal(raw.key.remoteJid)) continue;
      if (!raw.key.fromMe) this.store.notePushName(raw.key.remoteJid, raw.pushName);
      const { content } = M.unwrap(raw.message);
      if (content.protocolMessage || content.reactionMessage) continue;
      this.store.addMessage(raw);
    }
    this.emit('history', { progress: h.progress ?? null, isLatest: !!h.isLatest, contacts: (h.contacts || []).length });
  }

  /** Ask WhatsApp to re-send the address book (and every other app-state collection). Saved names arrive via this. */
  async syncContacts() {
    const sock = this._need();
    const names = this.B.ALL_WA_PATCH_NAMES;
    if (!names) throw new UserError('This Baileys build has no app-state sync.', 'UNSUPPORTED', 501);
    await withTimeout(sock.resyncAppState(names, true), 90_000, 'contact sync');
    this.store.meta.contactsSyncedAt = Date.now(); this.store._touch('contacts');
    const stats = { total: this.store.listContacts({ limit: 0 }).total, saved: this.store.listContacts({ saved: true, limit: 0 }).total, unresolvedLids: this.store.unresolvedCount() };
    this.emit('contacts-synced', stats);
    return stats;
  }

  async checkNumbers(numbers) {
    const sock = this._need();
    const jids = (numbers || []).map((n) => J.toJid(n)).filter(J.isPn);
    if (!jids.length || jids.length > 50) throw new UserError('Give 1-50 phone numbers.');
    const res = await withTimeout(sock.onWhatsApp(...jids), 20_000, 'number check');
    return jids.map((j) => { const r = (res || []).find((x) => J.normalize(x.jid) === j || J.phoneOf(x.jid) === J.phoneOf(j)); if (r?.lid) this.store.link(j, r.lid); return { number: J.phoneOf(j), jid: r?.jid ? J.normalize(r.jid) : null, exists: !!r?.exists }; });
  }

  async profilePicture(jid) {
    const sock = this._need();
    try { return (await withTimeout(sock.profilePictureUrl(J.toJid(jid), 'image'), 15_000, 'profile picture')) || null; } catch { return null; }
  }

  // ── receiving ───────────────────────────────────────────────────────
  async _upsert({ messages, type }) {
    for (const raw of messages || []) {
      this._syncDiag.upsertsSeen += 1;
      this._syncDiag.lastUpsertAt = Date.now();
      try { await this._one(raw, type); } catch (e) {
        this._syncDiag.messagesSkipped += 1;
        this._syncDiag.lastMessageSkipReason = `handler_error:${e.message}`;
        this.log('!', `message handler: ${e.message}`);
      }
    }
  }

  async _one(raw, type) {
    const jid = raw?.key?.remoteJid;
    if (!jid) {
      this._syncDiag.messagesSkipped += 1;
      this._syncDiag.lastMessageSkipReason = 'missing_remote_jid';
      return;
    }
    if (!raw.message) {
      this._syncDiag.stubEventsSeen += 1;
      const stub = raw.messageStubType != null ? String(raw.messageStubType) : 'empty_message';
      if (J.isStatus(jid)) {
        this._syncDiag.statusesSkipped += 1;
        this._syncDiag.lastStatusSkipReason = `stub:${stub}`;
      } else {
        this._syncDiag.messagesSkipped += 1;
        this._syncDiag.lastMessageSkipReason = `stub:${stub}`;
      }
      return;
    }
    if (J.isStatus(jid)) return this._status(raw);
    if (!J.isPersonal(jid)) {
      this._syncDiag.messagesSkipped += 1;
      this._syncDiag.lastMessageSkipReason = `excluded_jid:${String(jid).slice(0, 40)}`;
      return;                            // groups, channels, lists: ignored
    }
    if (raw.key.remoteJidAlt) this.store.link(jid, raw.key.remoteJidAlt);
    if (!raw.key.fromMe) this.store.notePushName(jid, raw.pushName);
    const { content } = M.unwrap(raw.message);
    if (content.protocolMessage) return this._protocol(raw, content.protocolMessage);
    if (content.reactionMessage) return this._reaction(raw, content.reactionMessage);
    const contentKeys = Object.keys(content);
    if (contentKeys.length === 0) {
      this._syncDiag.messagesSkipped += 1;
      this._syncDiag.lastMessageSkipReason = 'empty_after_unwrap';
      return;
    }
    if (contentKeys.every((k) => ['senderKeyDistributionMessage', 'messageContextInfo'].includes(k))) {
      this._syncDiag.messagesSkipped += 1;
      this._syncDiag.lastMessageSkipReason = 'meta_only';
      return;
    }

    const rawTs = tsOf(raw);
    const missingTs = !rawTs;
    const msgAgeS = missingTs ? 0 : Math.max(0, Date.now() / 1000 - rawTs);
    const fresh = type === 'notify' || missingTs || (type === 'append' && msgAgeS <= FRESH_APPEND_S);
    const shouldEmitLive = fresh || (type === 'append' && msgAgeS <= LIVE_APPEND_EMIT_S);
    if (!this.store.addMessage(raw, { incrementUnread: shouldEmitLive && !raw.key.fromMe })) {
      this._syncDiag.messagesSkipped += 1;
      this._syncDiag.lastMessageSkipReason = 'duplicate_or_rejected';
      return;                   // duplicate delivery
    }
    this._syncDiag.messagesStored += 1;
    this._syncDiag.lastMessageStoredAt = Date.now();
    if (!shouldEmitLive) {
      this._syncDiag.appendWindowDropped += 1;
      this._syncDiag.lastMessageSkipReason = `stored_silent_append_age_${Math.round(msgAgeS)}s`;
      this.emit('history', { progress: 100, isLatest: true, contacts: 0 });
      return;                                        // older history backlog: stored & chat list refreshed
    }
    const n0 = M.normalize(raw, this.store, this.own);
    this._syncDiag.messagesEmitted += 1;
    this._syncDiag.lastMessageEmittedAt = Date.now();
    this.emit('message', n0);
    if (M.hasMedia(content) && this.cfg.autoDownloadMedia && (!n0.viewOnce || this.cfg.saveViewOnce)) {
      // Download media asynchronously so slow or failing transfers never block live message delivery.
      this._download(raw)
        .then(() => {
          this.emit('message-edited', M.normalize(raw, this.store, this.own));
        })
        .catch((e) => this.log('!', `media download failed (${raw.key.id}): ${e.message}`));
    }
  }

  _protocol(raw, p) {
    const T = String(p.type);
    const id = p.key?.id;
    const chat = this.store.canonical(raw.key.remoteJid);
    if (!id) return;
    if (T === '0' || T === 'REVOKE') {
      this.store.updateMessage(chat, id, (m) => { m._deleted = true; });
      this.emit('message-deleted', { chat, id, byMe: !!raw.key.fromMe });
    } else if (T === '14' || T === 'MESSAGE_EDIT') {
      const m = this.store.updateMessage(chat, id, (x) => { if (p.editedMessage) { x.message = p.editedMessage; x._edited = true; } });
      if (m) this.emit('message-edited', M.normalize(m, this.store, this.own));
    }
  }

  _reaction(raw, r) {
    const rid = raw.key.id;
    if (this.seenReactions.has(rid)) return;
    this.seenReactions.add(rid); if (this.seenReactions.size > 2000) this.seenReactions.delete(this.seenReactions.values().next().value);
    const chat = this.store.canonical(raw.key.remoteJid);
    const from = raw.key.fromMe ? (this.own || 'me') : chat;
    const fromName = raw.key.fromMe ? 'me' : this.store.displayName(chat);
    const emoji = r.text || '';
    if (r.key?.id) {
      this.store.updateMessage(chat, r.key.id, (m) => {
        if (!m._reactions || typeof m._reactions !== 'object') m._reactions = {};
        if (!emoji) delete m._reactions[from];
        else m._reactions[from] = { emoji, from, fromName: fromName || null, fromMe: !!raw.key.fromMe };
      });
    }
    this.emit('reaction', { chat, messageId: r.key?.id, emoji, removed: !emoji, from, fromName, fromMe: !!raw.key.fromMe, timestamp: tsOf(raw) });
  }
  _reactionEvents(list) {
    for (const x of list || []) {
      const rk = x.reaction?.key; if (!rk?.id || !J.isPersonal(rk.remoteJid || x.key?.remoteJid)) continue;
      this._reaction({ key: { ...rk, remoteJid: rk.remoteJid || x.key.remoteJid }, messageTimestamp: Math.floor((Number(x.reaction.senderTimestampMs) || Date.now()) / 1000) }, { key: x.key, text: x.reaction.text });
    }
  }

  _receipts(updates) {
    for (const u of updates || []) {
      const jid = u.key?.remoteJid;
      if (!J.isPersonal(jid) || !u.key.fromMe || u.update?.status == null) continue;
      const status = RECEIPT[u.update.status]; if (!status) continue;
      const chat = this.store.canonical(jid);
      this.store.updateMessage(chat, u.key.id, (m) => { m.status = u.update.status; });
      this.emit('message-status', { chat, id: u.key.id, status });
    }
  }

  // ── statuses ────────────────────────────────────────────────────────
  _poster(raw) {
    if (raw?.key?.fromMe) return this.own || this.ownLid || null;
    const candidates = [
      raw?.key?.participant,
      raw?.key?.participantPn,
      raw?.key?.participantAlt,
      raw?.participant,
      raw?.key?.remoteJidAlt,
    ].filter((x) => typeof x === 'string' && x.includes('@') && !J.isStatus(x));
    const pn = candidates.find(J.isPn);
    const lid = candidates.find(J.isLid);
    if (pn && lid) this.store.link(pn, lid);
    const chosen = pn || lid || candidates[0] || null;
    return chosen ? (this.store.canonical(chosen) || chosen) : null;
  }

  async _status(raw, opts = {}) {
    this._syncDiag.statusesSeen += 1;
    const poster = this._poster(raw);
    if (!poster) {
      this._syncDiag.statusesSkipped += 1;
      this._syncDiag.lastStatusSkipReason = 'missing_poster';
      this._recordDiag('status_skip', `missing_poster id=${raw?.key?.id || '?'}`);
      return;
    }
    const { content } = M.unwrap(raw.message);
    if (content.protocolMessage) {
      const T = String(content.protocolMessage.type);
      if ((T === '0' || T === 'REVOKE') && content.protocolMessage.key?.id) {
        const id = content.protocolMessage.key.id;
        if (this.store.removeStatus(id, poster)) this.emit('status-deleted', { id, poster: this.store.canonical(poster) });
      }
      return;
    }
    if (content.reactionMessage) return;
    if (Object.keys(content).every((k) => ['senderKeyDistributionMessage', 'messageContextInfo'].includes(k))) {
      this._syncDiag.statusesSkipped += 1;
      this._syncDiag.lastStatusSkipReason = 'meta_only';
      return;
    }
    if (!raw.key.fromMe) {
      const pn = typeof raw.pushName === 'string' ? raw.pushName.trim() : '';
      if (pn) {
        raw._pushName = pn;
        this.store.notePushName(poster, pn);
      }
    }
    const added = this.store.addStatus(raw, poster);
    if (!added) {
      this._syncDiag.statusesSkipped += 1;
      this._syncDiag.lastStatusSkipReason = 'duplicate_or_expired';
      return;
    }
    this._syncDiag.statusesStored += 1;
    this._syncDiag.lastStatusStoredAt = Date.now();
    this.emit('status', this.statusView(added));
    if (!opts.fromHistory) {
      // Never block this.chain (or incoming personal live messages) on status downloads or read receipts.
      if (M.hasMedia(content) && this.cfg.autoDownloadStatus) {
        this._download(raw, { status: true, poster: added.poster })
          .then(() => this.emit('status', this.statusView(added)))
          .catch((e) => this.log('!', `status download failed: ${e.message}`));
      }
      if (this.cfg.autoViewStatus && !raw.key.fromMe) {
        this.viewStatus(raw.key.id, added.poster).catch((e) => this.log('!', `auto-view failed: ${e.message}`));
      }
    }
  }

  statusView(s) {
    const { chat, chatName, ...n } = M.normalize(s.raw, this.store, this.own);
    const rawPoster = s.poster || s.raw?.key?.participant || s.raw?.key?.participantAlt || s.raw?.participant || null;
    const canonicalPoster = rawPoster ? (this.store.canonical(rawPoster) || rawPoster) : null;
    const isMe = !!(s.raw?.key?.fromMe || (this.own && canonicalPoster === this.own));
    const desc = (!isMe && canonicalPoster) ? this.store.describe(canonicalPoster) : null;
    const phone = desc?.phone || (canonicalPoster && J.isPn(canonicalPoster) ? J.phoneOf(canonicalPoster) : null);
    const rawPush = (typeof s.raw?.pushName === 'string' && s.raw.pushName.trim())
      || (typeof s.raw?._pushName === 'string' && s.raw._pushName.trim())
      || null;
    const resolvedName = isMe
      ? 'me'
      : (desc?.savedName || desc?.verifiedName || desc?.pushName || rawPush || (phone ? `+${phone}` : (canonicalPoster || 'Unknown')));
    const ts = n.timestamp || s.receivedAt || Math.floor(Date.now() / 1000);
    return {
      ...n,
      timestamp: ts,
      poster: canonicalPoster,
      posterPhone: phone || null,
      posterName: resolvedName,
      from: canonicalPoster,
      fromName: resolvedName,
      fromMe: isMe,
      expiresAt: ts + 86400,
    };
  }

  listStatuses({ poster } = {}) { return this.store.listStatuses({ poster }).map((s) => this.statusView(s)); }

  _findStatus(id, poster) {
    const s = this.store.findStatus(id, poster);
    if (!s) throw new UserError('Status not found (statuses disappear after 24 hours).', 'STATUS_NOT_FOUND', 404);
    return s;
  }

  async viewStatus(id, poster) {
    const sock = this._need();
    const s = this._findStatus(id, poster);
    await sock.readMessages([{ remoteJid: STATUS_JID, id, participant: s.raw.key.participant, fromMe: false }]);
    return { id, poster: s.poster, viewed: true };
  }

  /** React to someone's status. The reaction goes to the poster only (plus your own devices). */
  async reactToStatus(id, poster, emoji) {
    const sock = this._need();
    if (!validEmoji(emoji) || emoji === '') throw new UserError('"emoji" must be a single emoji.');
    const s = this._findStatus(id, poster);
    if (s.poster === this.own) throw new UserError('You cannot react to your own status.');
    const key = { remoteJid: STATUS_JID, id, participant: s.raw.key.participant, fromMe: false };
    const to = J.isPn(s.poster) ? s.poster : s.raw.key.participant;
    await sock.sendMessage(STATUS_JID, { react: { text: emoji, key } }, { statusJidList: [...new Set([to, this.own].filter(Boolean))] });
    return { id, poster: s.poster, emoji };
  }

  resolveAudience(a) {
    let jids;
    if (Array.isArray(a)) jids = a.map((x) => this.store.canonical(J.toJid(x)));
    else {
      const mode = a || 'saved';
      if (!['saved', 'all'].includes(mode)) throw new UserError('"audience" must be "saved", "all" or a list of numbers.');
      jids = this.store.audience(mode);
    }
    const pn = [...new Set(jids.filter((j) => J.isPn(j) && j !== this.own))];
    const skipped = jids.length - pn.length;
    if (!pn.length) throw new UserError('No contacts to show this status to yet. Wait for the first contact sync (or call POST /v1/contacts/sync), then try again.', 'NO_AUDIENCE', 409);
    return { jids: [...pn, this.own], skipped };
  }

  /** spec: { type: text|image|video|audio, text|caption, media, backgroundColor, font, audience } */
  async postStatus(spec) {
    const sock = this._need();
    const built = await buildStatus(spec || {}, this.cfg);
    const aud = this.resolveAudience(spec?.audience);
    const res = await sock.sendMessage(STATUS_JID, built.content, { ...built.options, statusJidList: aud.jids, broadcast: true });
    if (!res?.key?.id) throw new UserError('WhatsApp did not accept the status.', 'SEND_FAILED', 502);
    res._audience = aud.jids;
    this.store.addStatus(res, this.own);
    return { id: res.key.id, type: built.type, timestamp: tsOf(res) || Math.floor(Date.now() / 1000), audience: aud.jids.length - 1, skippedUnresolved: aud.skipped };
  }

  async deleteStatus(id) {
    const sock = this._need();
    const s = this._findStatus(id, this.own);
    await sock.sendMessage(STATUS_JID, { delete: { remoteJid: STATUS_JID, fromMe: true, id } }, { statusJidList: s.raw._audience || this.store.audience('saved').concat(this.own) });
    this.store.removeStatus(id, this.own);
    return { id, deleted: true };
  }

  // ── media download ──────────────────────────────────────────────────
  async _download(raw, { status = false, poster } = {}) {
    const { content } = M.unwrap(raw.message);
    const key = Object.keys(M.MEDIA_KEYS).find((k) => content[k]);
    if (!key) throw new UserError('That message has no media.', 'NO_MEDIA', 422);
    const info = content[key];
    let buffer;
    try {
      buffer = await withTimeout(
        this.B.downloadMediaMessage(
          { ...raw, message: content },
          'buffer',
          {},
          { logger: this.logger, reuploadRequest: this.sock?.updateMediaMessage ? (msg) => this.sock?.updateMediaMessage?.(msg) : undefined },
        ),
        90_000,
        'media download',
      );
    } catch (e) {
      throw new UserError(`Media is no longer available (${e.message}). Expired or never delivered to linked devices.`, 'MEDIA_UNAVAILABLE', 410);
    }
    const owner = status ? `status_${poster}` : this.store.canonical(raw.key.remoteJid);
    const rel = media.saveIncoming(this.cfg, owner, raw.key.id, info.mimetype, info.fileName, buffer);
    raw._mediaPath = rel;
    if (status) this.store._touch('statuses'); else this.store.updateMessage(raw.key.remoteJid, raw.key.id, (m) => { m._mediaPath = rel; });
    return { path: rel, size: buffer.length, mimetype: info.mimetype || null };
  }

  async downloadMessageMedia(chat, id) {
    this._need();
    const raw = this.store.findMessage(chat, id);
    if (!raw) throw new UserError('Message not found.', 'MESSAGE_NOT_FOUND', 404);
    if (raw._mediaPath && media.resolveMediaPath(this.cfg, raw._mediaPath)) return { path: raw._mediaPath, cached: true };
    return this._download(raw);
  }
  async downloadStatusMedia(id, poster) {
    this._need();
    const s = this._findStatus(id, poster);
    if (s.raw._mediaPath && media.resolveMediaPath(this.cfg, s.raw._mediaPath)) return { path: s.raw._mediaPath, cached: true };
    return this._download(s.raw, { status: true, poster: s.poster });
  }

  // ── sending ─────────────────────────────────────────────────────────
  async _ensureOnWhatsApp(jid) {
    if (!J.isPn(jid) || this.store.contacts.has(jid) || this.store.chats.has(jid) || this.checked.has(jid)) return;
    const r = await withTimeout(this.sock.onWhatsApp(jid), 15_000, 'number check').catch(() => null);
    if (r && !r[0]?.exists) throw new UserError('That number is not on WhatsApp.', 'NOT_ON_WHATSAPP', 422);
    if (r?.[0]?.lid) this.store.link(jid, r[0].lid);
    this.checked.add(jid);
  }

  sentView(raw) { return M.normalize(raw, this.store, this.own); }

  /** spec: { type, text | media, caption, viewOnce, quoted (message id), ... } */
  async send(to, spec) {
    const sock = this._need();
    const chat = this.store.canonical(J.toJid(to));
    await this._ensureOnWhatsApp(chat);
    const built = await buildContent(spec, this.cfg);
    const options = {};
    if (spec.quoted) {
      const q = this.store.findMessage(chat, String(spec.quoted));
      if (!q) throw new UserError('The message to reply to was not found in this chat.', 'MESSAGE_NOT_FOUND', 404);
      options.quoted = q;
    }
    const res = await sock.sendMessage(chat, built.content, options);
    if (!res?.key?.id) throw new UserError('WhatsApp did not accept the message.', 'SEND_FAILED', 502);
    this.store.addMessage(res);
    const view = this.sentView(res);
    this.emit('message', view);
    return view;
  }

  _own(chat, id) {
    const raw = this.store.findMessage(chat, id);
    if (!raw) throw new UserError('Message not found.', 'MESSAGE_NOT_FOUND', 404);
    return raw;
  }

  async react(chat, id, emoji) {
    const sock = this._need();
    if (!validEmoji(emoji)) throw new UserError('"emoji" must be a single emoji (or "" to remove your reaction).');
    const raw = this._own(chat, id);
    await sock.sendMessage(raw.key.remoteJid, { react: { text: emoji, key: raw.key } });
    const c = this.store.canonical(chat);
    const from = this.own || 'me';
    this.store.updateMessage(c, id, (m) => {
      if (!m._reactions || typeof m._reactions !== 'object') m._reactions = {};
      if (!emoji) delete m._reactions[from];
      else m._reactions[from] = { emoji, from, fromName: 'me', fromMe: true };
    });
    this.emit('reaction', { chat: c, messageId: id, emoji, removed: !emoji, from, fromName: 'me', fromMe: true, timestamp: Math.floor(Date.now() / 1000) });
    return { id, chat: c, emoji };
  }

  async edit(chat, id, text) {
    const sock = this._need();
    const raw = this._own(chat, id);
    if (!raw.key.fromMe) throw new UserError('You can only edit your own messages.', 'NOT_OWN_MESSAGE', 403);
    if (!String(text || '').trim()) throw new UserError('"text" is required.');
    await sock.sendMessage(raw.key.remoteJid, { text: String(text), edit: raw.key });
    const updated = this.store.updateMessage(chat, id, (m) => { m.message = { conversation: String(text) }; m._edited = true; });
    if (updated) this.emit('message-edited', M.normalize(updated, this.store, this.own));
    return { id, edited: true };
  }

  async deleteMessage(chat, id) {
    const sock = this._need();
    const raw = this._own(chat, id);
    if (!raw.key.fromMe) throw new UserError('You can only delete your own messages for everyone.', 'NOT_OWN_MESSAGE', 403);
    await sock.sendMessage(raw.key.remoteJid, { delete: raw.key });
    this.store.updateMessage(chat, id, (m) => { m._deleted = true; });
    this.emit('message-deleted', { chat: this.store.canonical(chat), id, byMe: true });
    return { id, deleted: true };
  }

  async markRead(chat, ids) {
    const sock = this._need();
    const c = this.store.canonical(J.toJid(chat));
    const list = this.store.getMessages(c, { limit: 200 }).filter((m) => !m.key.fromMe && (!ids?.length || ids.includes(m.key.id)));
    const keys = list.slice(-50).map((m) => m.key);
    if (keys.length) await sock.readMessages(keys);
    this.store.markChatRead(c);
    return { chat: c, read: keys.length };
  }

  async presence(chat, state) {
    const sock = this._need();
    if (!['composing', 'recording', 'paused', 'available', 'unavailable'].includes(state)) throw new UserError('"state" must be composing, recording, paused, available or unavailable.');
    const jid = this.store.canonical(J.toJid(chat));
    if (state === 'composing' || state === 'recording') await sock.presenceSubscribe(jid).catch(() => {});
    await sock.sendPresenceUpdate(state, jid);
    return { chat: jid, state };
  }

  // ── reading back ────────────────────────────────────────────────────
  history(chat, { limit = 50, before } = {}) {
    const c = this.store.canonical(J.toJid(chat));
    return this.store.getMessages(c, { limit: Math.min(200, Math.max(1, limit)), before }).map((m) => M.normalize(m, this.store, this.own));
  }
}

module.exports = { WhatsApp };
