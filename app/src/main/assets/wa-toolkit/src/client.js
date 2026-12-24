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
const FRESH_APPEND_S = 90;   // a live message can arrive labelled 'append'; only truly old ones are backlog
const CONTACT_RESYNC_MS = 24 * 3600 * 1000;

async function loadBaileys() {
  let mod;
  try { mod = await import('@whiskeysockets/baileys'); }
  catch (e) { throw new Error(`Could not load @whiskeysockets/baileys (${e.code || e.message}). Run "npm install" in this folder first.`); }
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
    this._authDirGen = 0;
    this._lastError = null;
    this._retried405 = false;
    this._skipVersionSource = null;
    this.versionInfo = null;
    this._pairedFor = null;
    this.store = null;
  }

  log(...a) { if (this.cfg.logLevel !== 'silent' || a[0] === '!') console.log('[wa]', ...a.filter((x) => x !== '!')); }

  async start() {
    if (!this.stopped) return;
    if (!this.B) this.B = await loadBaileys();
    const pino = this.deps.pino || require('pino');
    this.logger = pino({ level: this.cfg.logLevel });
    fs.mkdirSync(this.cfg.authDir, { recursive: true, mode: 0o700 });
    if (!this.store) this.store = new Store({ dir: this.cfg.storeDir, maxPerChat: this.cfg.maxMessagesPerChat, json: this.B.BufferJSON || JSON });
    this.stopped = false;
    this.attempt = 0;
    this._lastError = null;
    this._retried405 = false;
    this._skipVersionSource = null;
    this._startWatchdog();
    await this._connect();
  }

  async stop() {
    this.stopped = true;
    this.connecting = false;
    this._clearReconnectTimer();
    for (const t of this.timers) { clearTimeout(t); clearInterval(t); }
    this.timers.clear();
    if (this.sock) { this.intentional.add(this.sock); try { this.sock.end(undefined); } catch {} }
    this.sock = null;
    this.qr = null;
    this.pairing = null;
    this._pairedFor = null;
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

  async _resolveWaVersion(B) {
    const candidates = [];
    if (typeof B.fetchLatestWaWebVersion === 'function' && this._skipVersionSource !== 'waWeb') {
      candidates.push({ source: 'waWeb', fn: () => B.fetchLatestWaWebVersion(), requireLatest: true });
    }
    if (typeof B.fetchLatestBaileysVersion === 'function' && this._skipVersionSource !== 'baileys') {
      candidates.push({ source: 'baileys', fn: () => B.fetchLatestBaileysVersion(), requireLatest: false });
    }
    for (const c of candidates) {
      try {
        const res = await withTimeout(Promise.resolve(c.fn()), 8000, `${c.source} version lookup`);
        if (!res || res.error || !this._isValidVersion(res.version)) continue;
        if (c.requireLatest && res.isLatest === false) continue;
        this.versionInfo = { version: res.version, source: c.source, isLatest: res.isLatest !== false };
        return res.version;
      } catch {}
    }
    this.versionInfo = { version: null, source: 'default', isLatest: null };
    return undefined;
  }

  _selectBrowser(B, desktop) {
    const br = B.Browsers || {};
    if (this.cfg.pairNumber) {
      return br.macOS?.('Chrome') || br.ubuntu?.('Chrome') || br.macOS?.('Desktop');
    }
    return desktop ? (br.macOS?.('Desktop') || br.macOS?.('Chrome')) : (br.ubuntu?.('Chrome') || br.macOS?.('Chrome'));
  }

  // ── connection ──────────────────────────────────────────────────────
  async _connect() {
    if (this.connecting || this.stopped) return;
    this.connecting = true;
    try {
      this._clearReconnectTimer();
      this._setState('connecting');
      const B = this.B;
      const authGen = this._authDirGen;
      const { state, saveCreds } = await B.useMultiFileAuthState(this.cfg.authDir);
      if (this.stopped || authGen !== this._authDirGen) return;
      // Bounded fallback chain: live WA Web sw.js -> Baileys repo version -> Baileys built-in default.
      const version = await this._resolveWaVersion(B);
      if (this.stopped || authGen !== this._authDirGen) return;
      if (this.sock) {
        const prev = this.sock;
        this.intentional.add(prev);
        this.sock = null;
        try { prev.end(undefined); } catch {}
      }
      const desktop = this.cfg.syncFullHistory;
      const sock = B.makeWASocket({
        version,
        logger: this.logger,
        browser: this._selectBrowser(B, desktop),
        auth: { creds: state.creds, keys: B.makeCacheableSignalKeyStore(state.keys, this.logger) },
        markOnlineOnConnect: false,            // keeps push notifications flowing to your phone
        syncFullHistory: desktop,
        generateHighQualityLinkPreview: false,
        keepAliveIntervalMs: 25_000,
        connectTimeoutMs: 60_000,
        defaultQueryTimeoutMs: 60_000,
        retryRequestDelayMs: 500,
        shouldIgnoreJid: (jid) => J.isExcluded(jid),     // groups, channels, broadcast lists: never even processed
        getMessage: async (key) => this.store.getProto(key),
      });
      this.sock = sock;
      this._bind(sock, state, saveCreds, authGen);
    } catch (err) {
      this._lastError = `connect failed: ${err.message}`;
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
    const live = (fn) => (...a) => { if (sock === this.sock && !this.stopped) return fn(...a); };
    const guard = (fn) => live((...a) => { try { const r = fn(...a); if (r && r.catch) r.catch((e) => this.log('!', `handler error: ${e.message}`)); } catch (e) { this.log('!', `handler error: ${e.message}`); } });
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
    sock.ev.on('messages.upsert', live((u) => { this.chain = this.chain.then(() => this._upsert(u)).catch((e) => this.log('!', `message handler: ${e.message}`)); }));
    sock.ev.on('messages.update', guard((u) => this._receipts(u)));
    sock.ev.on('messages.reaction', guard((r) => this._reactionEvents(r)));
  }

  async _onConnection(sock, state, u) {
    if (u.qr) {
      this.qr = u.qr; this._setState('qr');
      if (this.cfg.pairNumber && !state.creds?.registered) await this._autoPair(sock);
      else {
        this.emit('qr', u.qr);
        if (this.cfg.printQr) { try { console.log('\nScan this QR in WhatsApp > Linked devices > Link a device:'); require('qrcode-terminal').generate(u.qr, { small: true }); } catch {} }
      }
    }
    if (u.connection === 'open') {
      this._clearReconnectTimer();
      this.attempt = 0; this.qr = null; this.pairing = null; this._pairedFor = null; this.openedAt = Date.now();
      this._retried405 = false; this._skipVersionSource = null; this._lastError = null;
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
      this.log('!', `connected as ${this.own ? '+' + J.phoneOf(this.own) : '(unknown number)'}`);
      this.emit('open', { jid: this.own });
      sock.sendPresenceUpdate('unavailable').catch(() => {});
      const due = !this.store.meta.contactsSyncedAt || Date.now() - this.store.meta.contactsSyncedAt > CONTACT_RESYNC_MS;
      if (due) this._later(() => this.syncContacts().catch((e) => this.log('!', `contact sync: ${e.message}`)), 8000);
    }
    if (u.connection === 'close') {
      const code = u.lastDisconnect?.error?.output?.statusCode;
      const R = this.B.DisconnectReason || {};
      if (this.intentional.has(sock)) return;
      this.sock = null;
      this.qr = null;
      this.pairing = null;
      this._pairedFor = null;
      if (code === R.loggedOut) {
        this._clearReconnectTimer();
        this._setState('logged_out');
        this._lastError = 'Logged out from the phone. Clear session or log out and link again.';
        this.log('!', this._lastError);
        this.emit('close', { code: code || null, fatal: true, reason: 'LOGGED_OUT', message: this._lastError });
        this.emit('logged-out');
        return;
      }
      if (code === 405) {
        if (!this._retried405) {
          this._retried405 = true;
          this._skipVersionSource = this.versionInfo?.source || 'waWeb';
          this._lastError = `WhatsApp returned HTTP 405 for version source "${this._skipVersionSource}". Retrying once with fallback version.`;
          this.log('!', this._lastError);
          this._setState('closed');
          this.emit('close', { code: 405, fatal: false, retryingFallback: true, message: this._lastError });
          return this._scheduleReconnect(true);
        }
        this._clearReconnectTimer();
        this._setState('closed');
        this._lastError = 'WhatsApp rejected client version (HTTP 405) after fallback retry. Automatic reconnect stopped — restart after checking WhatsApp Web version or Baileys compatibility.';
        this.log('!', this._lastError);
        this.emit('close', { code: 405, fatal: true, reason: 'VERSION_OUTDATED', message: this._lastError });
        return;
      }
      this.emit('close', { code: code || null });
      this._setState('closed');
      if (code === R.restartRequired) return this._scheduleReconnect(true);
      if (code === R.connectionReplaced) { this._lastError = 'Another session replaced this one; retrying with backoff.'; this.log('!', this._lastError); this.attempt = Math.max(this.attempt, 3); }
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
    this._lastError = null; this._retried405 = false; this._skipVersionSource = null;
    this._setState('logged_out');
  }

  _startWatchdog() {
    // Catches a connection that looks open but is dead: ping every 3 minutes, reconnect if it can't answer.
    const t = setInterval(async () => {
      if (this.state !== 'open' || !this.sock) return;
      const sock = this.sock;
      try { await withTimeout(sock.sendPresenceUpdate('unavailable'), 12_000, 'health check'); }
      catch (e) {
        this.log('!', `connection looks dead (${e.message}) — reconnecting`);
        this.intentional.add(sock); try { sock.end(undefined); } catch {}
        this.sock = null; this.qr = null; this.pairing = null; this._pairedFor = null;
        this._setState('closed'); this._scheduleReconnect(true);
      }
    }, 3 * 60 * 1000);
    t.unref?.(); this.timers.add(t);
  }

  _need() {
    if (this.state !== 'open' || !this.sock) throw new UserError(`WhatsApp is not connected (state: ${this.state}).`, 'NOT_CONNECTED', 503);
    return this.sock;
  }

  status() {
    const c = this.store.listContacts({ limit: 0 });
    return {
      state: this.state, jid: this.own, phone: this.own ? J.phoneOf(this.own) : null,
      uptimeSeconds: this.state === 'open' ? Math.floor((Date.now() - this.openedAt) / 1000) : 0,
      waitingForLink: this.state === 'qr', pairingCodeIssued: !!this.pairing,
      pairing: this.pairing ? { number: this.pairing.number, at: this.pairing.at, status: this.pairing.status || 'pending_confirmation' } : null,
      lastError: this._lastError || null,
      reconnectAttempt: this.attempt,
      version: this.versionInfo,
      contacts: { total: c.total, saved: this.store.listContacts({ saved: true, limit: 0 }).total, syncedAt: this.store.meta.contactsSyncedAt || null },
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
    for (const c of h.contacts || []) this.store.upsertContact(c);
    for (const c of h.chats || []) { if (J.isPersonal(c.id)) this.store.noteChat(c.id, { lastMessageAt: Number(c.conversationTimestamp) || 0 }); }
    for (const raw of h.messages || []) {
      if (!raw?.key || !J.isPersonal(raw.key.remoteJid) || !raw.message) continue;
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
      try { await this._one(raw, type); } catch (e) { this.log('!', `message handler: ${e.message}`); }
    }
  }

  async _one(raw, type) {
    const jid = raw?.key?.remoteJid;
    if (!jid || !raw.message) return;
    if (J.isStatus(jid)) return this._status(raw);
    if (!J.isPersonal(jid)) return;                            // groups, channels, lists: ignored
    if (raw.key.remoteJidAlt) this.store.link(jid, raw.key.remoteJidAlt);
    if (!raw.key.fromMe) this.store.notePushName(jid, raw.pushName);
    const { content } = M.unwrap(raw.message);
    if (content.protocolMessage) return this._protocol(raw, content.protocolMessage);
    if (content.reactionMessage) return this._reaction(raw, content.reactionMessage);
    if (Object.keys(content).every((k) => ['senderKeyDistributionMessage', 'messageContextInfo'].includes(k))) return;

    if (!this.store.addMessage(raw)) return;                   // duplicate delivery
    const fresh = type === 'notify' || (type === 'append' && Date.now() / 1000 - tsOf(raw) <= FRESH_APPEND_S);
    if (!fresh) return;                                        // history / offline backlog: stored, not announced
    const n0 = M.normalize(raw, this.store, this.own);
    if (M.hasMedia(content) && this.cfg.autoDownloadMedia && (!n0.viewOnce || this.cfg.saveViewOnce)) {
      try { await this._download(raw); } catch (e) { this.log('!', `media download failed (${raw.key.id}): ${e.message}`); }
    }
    this.emit('message', M.normalize(raw, this.store, this.own));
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
    this.emit('reaction', { chat, messageId: r.key?.id, emoji: r.text || '', removed: !r.text, from: raw.key.fromMe ? this.own : chat, fromName: raw.key.fromMe ? 'me' : this.store.displayName(chat), fromMe: !!raw.key.fromMe, timestamp: tsOf(raw) });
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
    if (raw.key.fromMe) return this.own;
    if (raw.key.participant && raw.key.participantAlt) this.store.link(raw.key.participant, raw.key.participantAlt);
    return raw.key.participant || raw.key.participantAlt || null;
  }

  async _status(raw) {
    const poster = this._poster(raw);
    if (!poster) return;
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
    if (!raw.key.fromMe) this.store.notePushName(poster, raw.pushName);
    const added = this.store.addStatus(raw, poster);
    if (!added) return;
    if (M.hasMedia(content) && this.cfg.autoDownloadStatus) { try { await this._download(raw, { status: true, poster: added.poster }); } catch (e) { this.log('!', `status download failed: ${e.message}`); } }
    if (this.cfg.autoViewStatus && !raw.key.fromMe) await this.viewStatus(raw.key.id, added.poster).catch((e) => this.log('!', `auto-view failed: ${e.message}`));
    this.emit('status', this.statusView(added));
  }

  statusView(s) {
    const { chat, chatName, ...n } = M.normalize(s.raw, this.store, this.own);
    return { ...n, poster: s.poster, from: s.poster, fromName: s.poster === this.own ? 'me' : this.store.displayName(s.poster), fromMe: s.poster === this.own, expiresAt: n.timestamp + 86400 };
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
    return this.sentView(res);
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
    return { id, chat: this.store.canonical(chat), emoji };
  }

  async edit(chat, id, text) {
    const sock = this._need();
    const raw = this._own(chat, id);
    if (!raw.key.fromMe) throw new UserError('You can only edit your own messages.', 'NOT_OWN_MESSAGE', 403);
    if (!String(text || '').trim()) throw new UserError('"text" is required.');
    await sock.sendMessage(raw.key.remoteJid, { text: String(text), edit: raw.key });
    this.store.updateMessage(chat, id, (m) => { m.message = { conversation: String(text) }; m._edited = true; });
    return { id, edited: true };
  }

  async deleteMessage(chat, id) {
    const sock = this._need();
    const raw = this._own(chat, id);
    if (!raw.key.fromMe) throw new UserError('You can only delete your own messages for everyone.', 'NOT_OWN_MESSAGE', 403);
    await sock.sendMessage(raw.key.remoteJid, { delete: raw.key });
    this.store.updateMessage(chat, id, (m) => { m._deleted = true; });
    return { id, deleted: true };
  }

  async markRead(chat, ids) {
    const sock = this._need();
    const c = this.store.canonical(J.toJid(chat));
    const list = this.store.getMessages(c, { limit: 200 }).filter((m) => !m.key.fromMe && (!ids?.length || ids.includes(m.key.id)));
    const keys = list.slice(-50).map((m) => m.key);
    if (keys.length) await sock.readMessages(keys);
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
