'use strict';
// Persistent store for contacts, chats, messages and statuses.
// Baileys keeps none of this itself. Everything is keyed by a CANONICAL id: the
// phone-number JID when it is known, otherwise the @lid, so a person who shows up
// under both forms is one contact, one chat, one thread.

const fs = require('fs');
const path = require('path');
const J = require('./jid');

const DAY_S = 24 * 3600;

function num(x) {              // protobuf Long / {low,high} / number / string -> number
  if (x == null) return 0;
  if (typeof x === 'number') return x;
  if (typeof x === 'string') return Number(x) || 0;
  if (typeof x.toNumber === 'function') return x.toNumber();
  if (typeof x.low === 'number') return (x.high || 0) * 4294967296 + (x.low >>> 0);
  return 0;
}
const tsOf = (raw) => {
  const n = num(raw?.messageTimestamp);
  return n > 1e12 ? Math.floor(n / 1000) : n;
};
const clean = (s) => (typeof s === 'string' ? s.trim() : '');

class Store {
  constructor({ dir, maxPerChat = 300, json = JSON, now = () => Date.now() }) {
    this.dir = dir;
    this.maxPerChat = maxPerChat;
    this.json = json;                 // { replacer, reviver } — Baileys' BufferJSON so raw messages survive disk
    this.now = now;
    this.contacts = new Map();        // canonical id -> record
    this.lidToPn = new Map();
    this.pnToLid = new Map();
    this.chats = new Map();           // canonical id -> { id, lastMessageAt, name? }
    this.messages = new Map();        // canonical chat -> raw WAMessage[] (loaded lazily)
    this.statuses = new Map();        // `${poster}|${id}` -> { poster, raw }
    this.meta = { contactsSyncedAt: 0 };
    this.dirty = new Set();
    this.timer = null;
    fs.mkdirSync(path.join(dir, 'messages'), { recursive: true, mode: 0o700 });
    this._loadAll();
  }

  // ── identity ────────────────────────────────────────────────────────
  canonical(jid) {
    const n = J.normalize(jid);
    if (!n) return null;
    return J.isLid(n) && this.lidToPn.has(n) ? this.lidToPn.get(n) : n;
  }

  /** Learn that this phone JID and this LID are the same person. Merges anything stored under the LID. */
  link(a, b) {
    const ns = [a, b].map(J.normalize).filter(Boolean);
    const pn = ns.find(J.isPn);
    const lid = ns.find(J.isLid);
    if (!pn || !lid || this.lidToPn.get(lid) === pn) return false;
    this.lidToPn.set(lid, pn);
    this.pnToLid.set(pn, lid);
    const old = this.contacts.get(lid);
    if (old) { this.contacts.delete(lid); this._apply(this._rec(pn), old, false); }
    const rec = this._rec(pn);
    rec.pn = pn; rec.lid = lid;
    this._moveChat(lid, pn);
    this._touch('contacts');
    return true;
  }

  _rec(key) {
    let r = this.contacts.get(key);
    if (!r) { r = { id: key }; if (J.isPn(key)) r.pn = key; else r.lid = key; this.contacts.set(key, r); }
    return r;
  }

  _apply(rec, p, overwrite = true) {
    for (const f of ['name', 'notify', 'verifiedName']) {
      const v = clean(p[f]);
      if (v && (overwrite || !rec[f])) rec[f] = v;
    }
    if (typeof p.imgUrl === 'string' && /^https?:/i.test(p.imgUrl) && (overwrite || !rec.imgUrl)) rec.imgUrl = p.imgUrl;
    rec.updatedAt = this.now();
  }

  upsertContact(c) {
    if (!c) return null;
    const ids = [c.id, c.lid, c.phoneNumber, c.jid].map(J.normalize).filter((x) => x && J.isPersonal(x));
    if (!ids.length) return null;
    const pn = ids.find(J.isPn);
    const lid = ids.find(J.isLid);
    if (pn && lid) this.link(pn, lid);
    const key = this.canonical(pn || lid);
    const rec = this._rec(key);
    if (pn) rec.pn = pn;
    if (lid) rec.lid = lid;
    this._apply(rec, c);
    this._touch('contacts');
    return rec;
  }

  /** Push names ride along on every incoming message; they never replace a saved name. */
  notePushName(jid, pushName) {
    if (!clean(pushName)) return;
    const key = this.canonical(jid);
    if (!key || !J.isPersonal(key)) return;
    const rec = this._rec(key);
    if (rec.notify !== clean(pushName)) { rec.notify = clean(pushName); rec.updatedAt = this.now(); this._touch('contacts'); }
  }

  describe(jid) {
    const key = this.canonical(jid);
    if (!key) return null;
    const r = this.contacts.get(key) || { id: key };
    const pn = r.pn || (J.isPn(key) ? key : null);
    const phone = pn ? J.phoneOf(pn) : null;
    const saved = clean(r.name) || null;
    return {
      jid: key, phone, lid: r.lid || (J.isLid(key) ? key : null),
      name: saved || clean(r.verifiedName) || clean(r.notify) || (phone ? `+${phone}` : null),
      savedName: saved, pushName: clean(r.notify) || null, verifiedName: clean(r.verifiedName) || null,
      saved: !!saved, imgUrl: r.imgUrl || null,
    };
  }
  displayName(jid) { return this.describe(jid)?.name || null; }

  listContacts({ search = '', saved, limit = 100, offset = 0 } = {}) {
    const q = String(search).trim().toLowerCase();
    const qd = q.replace(/\D/g, '');
    const own = this.meta.owner ? this.canonical(this.meta.owner) : null;
    let out = [...this.contacts.keys()].filter((k) => k !== own).map((k) => this.describe(k));
    if (saved !== undefined) out = out.filter((c) => c.saved === saved);
    if (q) out = out.filter((c) => (c.name || '').toLowerCase().includes(q) || (c.pushName || '').toLowerCase().includes(q) || (qd && (c.phone || '').includes(qd)));
    out.sort((a, b) => (a.name || '~').localeCompare(b.name || '~', undefined, { sensitivity: 'base' }));
    return { total: out.length, contacts: out.slice(offset, offset + limit) };
  }

  /** Phone JIDs a status can be shown to. 'saved' = contacts in your address book. */
  audience(mode = 'saved') {
    const out = [];
    for (const [key, r] of this.contacts) {
      if (!J.isPn(key)) continue;
      if (mode === 'saved' && !clean(r.name)) continue;
      out.push(key);
    }
    return out;
  }
  unresolvedCount() { return [...this.contacts.keys()].filter((k) => J.isLid(k)).length; }

  // ── chats / messages ────────────────────────────────────────────────
  _file(chat) { return path.join(this.dir, 'messages', chat.replace(/[^a-z0-9@._-]/gi, '_') + '.json'); }

  _load(chat) {
    let list = this.messages.get(chat);
    if (list) return list;
    list = [];
    try { list = this.json.reviver ? JSON.parse(fs.readFileSync(this._file(chat), 'utf8'), this.json.reviver) : JSON.parse(fs.readFileSync(this._file(chat), 'utf8')); } catch {}
    this.messages.set(chat, list);
    return list;
  }

  _moveChat(from, to) {
    const a = this.chats.get(from);
    const list = this._load(from);
    if (!a && !list.length) return;
    const dest = this._load(to);
    const ids = new Set(dest.map((m) => m.key.id));
    for (const m of list) if (!ids.has(m.key.id)) dest.push(m);
    dest.sort((x, y) => tsOf(x) - tsOf(y));
    if (dest.length > this.maxPerChat) dest.splice(0, dest.length - this.maxPerChat);
    this.messages.delete(from);
    try { fs.rmSync(this._file(from), { force: true }); } catch {}
    this.chats.delete(from);
    const c = this.chats.get(to) || { id: to, lastMessageAt: 0 };
    c.lastMessageAt = Math.max(c.lastMessageAt, a?.lastMessageAt || 0, dest.length ? tsOf(dest[dest.length - 1]) : 0);
    this.chats.set(to, c);
    this._touch('chats'); this._touch(`m:${to}`);
  }

  noteChat(jid, patch = {}) {
    const chat = this.canonical(jid);
    if (!chat || !J.isPersonal(chat)) return null;
    const c = this.chats.get(chat) || { id: chat, lastMessageAt: 0, unread: 0 };
    if (patch.lastMessageAt) c.lastMessageAt = Math.max(c.lastMessageAt, patch.lastMessageAt);
    if (typeof patch.unread === 'number') c.unread = Math.max(0, patch.unread);
    if (patch.lastMessage) c.lastMessage = patch.lastMessage;
    this.chats.set(chat, c);
    this._touch('chats');
    return c;
  }

  _previewOf(raw) {
    if (!raw || !raw.message) return null;
    let m = raw.message;
    let viewOnce = false;
    const voKeys = ['viewOnceMessage', 'viewOnceMessageV2', 'viewOnceMessageV2Extension'];
    const plainKeys = ['ephemeralMessage', 'documentWithCaptionMessage', 'editedMessage', 'botInvokeMessage', 'lottieStickerMessage', 'deviceSentMessage', 'associatedChildMessage', 'groupStatusMessage', 'groupStatusMessageV2', 'questionMessage'];
    for (let i = 0; i < 10; i++) {
      const vo = voKeys.find((k) => m[k]?.message);
      if (vo) { viewOnce = true; m = m[vo].message; continue; }
      const pw = plainKeys.find((k) => m[k]?.message);
      if (pw) { m = m[pw].message; continue; }
      if (m.futureProofMessage?.message) { m = m.futureProofMessage.message; continue; }
      break;
    }
    if (m.imageMessage?.viewOnce || m.videoMessage?.viewOnce || m.audioMessage?.viewOnce) viewOnce = true;
    let type = 'unknown';
    let text = '';
    if (raw._deleted) { type = 'deleted'; text = 'This message was deleted'; }
    else if (m.conversation != null) { type = 'text'; text = String(m.conversation); }
    else if (m.extendedTextMessage) { type = 'text'; text = String(m.extendedTextMessage.text || ''); }
    else if (m.imageMessage) { type = 'image'; text = String(m.imageMessage.caption || ''); }
    else if (m.videoMessage) { type = m.videoMessage.gifPlayback ? 'gif' : 'video'; text = String(m.videoMessage.caption || ''); }
    else if (m.audioMessage) { type = m.audioMessage.ptt ? 'voice' : 'audio'; text = ''; }
    else if (m.stickerMessage) { type = 'sticker'; text = ''; }
    else if (m.documentMessage) { type = 'document'; text = String(m.documentMessage.caption || m.documentMessage.fileName || ''); }
    else if (m.ptvMessage) { type = 'video_note'; text = ''; }
    else if (m.locationMessage || m.liveLocationMessage) { const l = m.locationMessage || m.liveLocationMessage; type = 'location'; text = String(l.name || l.address || ''); }
    else if (m.contactMessage) { type = 'contact'; text = String(m.contactMessage.displayName || ''); }
    else if (m.contactsArrayMessage) { type = 'contact'; text = `${(m.contactsArrayMessage.contacts || []).length} contacts`; }
    else if (m.pollCreationMessage || m.pollCreationMessageV2 || m.pollCreationMessageV3 || m.pollCreationMessageV4) { const p = m.pollCreationMessage || m.pollCreationMessageV2 || m.pollCreationMessageV3 || m.pollCreationMessageV4; type = 'poll'; text = String(p.name || ''); }
    else if (m.buttonsMessage) { type = 'text'; text = String(m.buttonsMessage.contentText || m.buttonsMessage.text || ''); }
    else if (m.templateMessage?.hydratedTemplate) { type = 'text'; text = String(m.templateMessage.hydratedTemplate.hydratedContentText || m.templateMessage.hydratedTemplate.hydratedTitleText || ''); }
    else if (m.listMessage) { type = 'text'; text = String(m.listMessage.description || m.listMessage.title || ''); }
    else if (m.interactiveMessage?.body?.text) { type = 'text'; text = String(m.interactiveMessage.body.text); }
    else if (m.eventMessage?.name) { type = 'text'; text = String(m.eventMessage.name); }
    return {
      id: raw.key?.id || '',
      fromMe: !!raw.key?.fromMe,
      type,
      text: text.slice(0, 140),
      timestamp: tsOf(raw) || Math.floor(this.now() / 1000),
      viewOnce,
      deleted: !!raw._deleted,
      edited: !!raw._edited,
    };
  }

  /** Returns { chat, raw } when new; null for duplicates and non-personal chats. */
  addMessage(raw, opts = {}) {
    const jid = raw?.key?.remoteJid;
    if (!raw?.key?.id || !J.isPersonal(jid)) return null;
    if (raw.key.remoteJidAlt) this.link(jid, raw.key.remoteJidAlt);
    const chat = this.canonical(jid);
    const list = this._load(chat);
    if (list.some((m) => m.key.id === raw.key.id)) return null;
    const rawTs = tsOf(raw);
    if (!rawTs) {
      raw.messageTimestamp = Math.floor(this.now() / 1000);
    }
    list.push(raw);
    if (list.length > 1 && tsOf(list[list.length - 2]) > tsOf(raw)) list.sort((a, b) => tsOf(a) - tsOf(b));
    if (list.length > this.maxPerChat) list.splice(0, list.length - this.maxPerChat);
    const existing = this.chats.get(chat);
    const ts = tsOf(raw) || Math.floor(this.now() / 1000);
    const isLatest = !existing?.lastMessageAt || ts >= existing.lastMessageAt;
    const patch = { lastMessageAt: ts };
    if (isLatest) patch.lastMessage = this._previewOf(raw);
    if (opts.incrementUnread && !raw.key.fromMe) {
      patch.unread = (existing?.unread || 0) + 1;
    }
    this.noteChat(chat, patch);
    this._touch(`m:${chat}`);
    return { chat, raw };
  }

  markChatRead(chat) {
    const c = this.canonical(chat);
    const entry = c ? this.chats.get(c) : null;
    if (!entry) return false;
    if (entry.unread) {
      entry.unread = 0;
      this._touch('chats');
    }
    return true;
  }

  findMessage(chat, id) {
    const c = this.canonical(chat);
    return this._load(c).find((m) => m.key.id === id) || null;
  }
  findMessageAnywhere(id) {
    for (const chat of this.messages.keys()) { const m = this.messages.get(chat).find((x) => x.key.id === id); if (m) return { chat, raw: m }; }
    return null;
  }
  getMessages(chat, { limit = 50, before } = {}) {
    let list = this._load(this.canonical(chat));
    if (before) { const i = list.findIndex((m) => m.key.id === before); if (i >= 0) list = list.slice(0, i); }
    return list.slice(-limit);
  }
  updateMessage(chat, id, fn) {
    const c = this.canonical(chat);
    const m = this._load(c).find((x) => x.key.id === id);
    if (!m) return null;
    fn(m);
    const entry = this.chats.get(c);
    if (entry && entry.lastMessage && entry.lastMessage.id === id) {
      entry.lastMessage = this._previewOf(m);
      this._touch('chats');
    }
    this._touch(`m:${c}`);
    return m;
  }
  listChats({ limit = 100, offset = 0 } = {}) {
    const all = [...this.chats.values()].sort((a, b) => (b.lastMessageAt || 0) - (a.lastMessageAt || 0));
    const slice = all.slice(offset, offset + limit).map((c) => {
      let lastMessage = c.lastMessage || null;
      if (!lastMessage) {
        const list = this.messages.get(c.id) || this._load(c.id);
        if (list.length) {
          lastMessage = this._previewOf(list[list.length - 1]);
          c.lastMessage = lastMessage;
        }
      }
      const unreadCount = Number.isFinite(c.unread) ? c.unread : 0;
      return {
        ...c,
        unread: unreadCount,
        unreadCount,
        lastMessage,
        contact: this.describe(c.id),
      };
    });
    return { total: all.length, chats: slice };
  }

  /** Raw message lookup for Baileys' getMessage (retries, poll votes). */
  getProto(key) {
    const jid = key?.remoteJid;
    if (!J.isPersonal(jid)) return undefined;
    return this.findMessage(jid, key.id)?.message || undefined;
  }

  // ── statuses ────────────────────────────────────────────────────────
  addStatus(raw, poster) {
    const p = this.canonical(poster);
    if (!p || !raw?.key?.id) return null;
    const k = `${p}|${raw.key.id}`;
    if (this.statuses.has(k)) return null;
    const entry = { poster: p, raw, receivedAt: Math.floor(this.now() / 1000) };
    this.statuses.set(k, entry);
    this.pruneStatuses();
    this._touch('statuses');
    return entry;
  }
  pruneStatuses() {
    const cut = this.now() / 1000 - DAY_S;
    for (const [k, s] of this.statuses) {
      const ts = tsOf(s.raw) || s.receivedAt || 0;
      if (ts && ts < cut) this.statuses.delete(k);
    }
  }
  findStatus(id, poster) {
    const p = poster ? this.canonical(poster) : null;
    for (const s of this.statuses.values()) {
      const sp = this.canonical(s.poster) || s.poster;
      if (s.raw.key.id === id && (!p || sp === p || s.poster === poster)) {
        return sp === s.poster ? s : { ...s, poster: sp };
      }
    }
    return null;
  }
  listStatuses({ poster } = {}) {
    this.pruneStatuses();
    const p = poster ? this.canonical(poster) : null;
    const out = [];
    for (const s of this.statuses.values()) {
      const sp = this.canonical(s.poster) || s.poster;
      if (p && sp !== p) continue;
      out.push(sp === s.poster ? s : { ...s, poster: sp });
    }
    return out.sort((a, b) => (tsOf(b.raw) || b.receivedAt || 0) - (tsOf(a.raw) || a.receivedAt || 0));
  }
  removeStatus(id, poster) {
    const s = this.findStatus(id, poster);
    if (s) {
      for (const [k, v] of this.statuses) {
        if (v.raw?.key?.id === id && (this.canonical(v.poster) === s.poster || v.poster === s.poster)) {
          this.statuses.delete(k);
        }
      }
      this._touch('statuses');
    }
    return !!s;
  }

  /** Forget everything (used when a different WhatsApp number is linked). */
  reset() {
    this.contacts.clear(); this.lidToPn.clear(); this.pnToLid.clear(); this.chats.clear(); this.messages.clear(); this.statuses.clear();
    this.meta = { contactsSyncedAt: 0 }; this.dirty.clear();
    if (this.timer) { clearTimeout(this.timer); this.timer = null; }
    fs.rmSync(this.dir, { recursive: true, force: true });
    fs.mkdirSync(path.join(this.dir, 'messages'), { recursive: true, mode: 0o700 });
  }

  // ── persistence ─────────────────────────────────────────────────────
  _touch(what) {
    this.dirty.add(what);
    if (!this.timer) { this.timer = setTimeout(() => { this.timer = null; this.flush(); }, 500); this.timer.unref?.(); }
  }
  _write(file, data) {
    const tmp = `${file}.${process.pid}.tmp`;
    fs.writeFileSync(tmp, typeof data === 'string' ? data : JSON.stringify(data, this.json.replacer), { mode: 0o600 });
    fs.renameSync(tmp, file);
  }
  flush() {
    const d = this.dirty; this.dirty = new Set();
    try {
      if (d.has('contacts')) this._write(path.join(this.dir, 'contacts.json'), { contacts: [...this.contacts.values()], lidToPn: [...this.lidToPn], meta: this.meta });
      if (d.has('chats')) this._write(path.join(this.dir, 'chats.json'), [...this.chats.values()]);
      if (d.has('statuses')) this._write(path.join(this.dir, 'statuses.json'), [...this.statuses.values()]);
      for (const w of d) if (w.startsWith('m:')) { const chat = w.slice(2); if (this.messages.has(chat)) this._write(this._file(chat), this.messages.get(chat)); }
    } catch (err) { for (const w of d) this.dirty.add(w); console.error(`[store] save failed: ${err.message}`); }
    if (this.messages.size > 200) for (const k of [...this.messages.keys()]) { if (this.messages.size <= 150) break; if (!this.dirty.has(`m:${k}`)) this.messages.delete(k); }
  }

  _read(file) {
    try { const t = fs.readFileSync(file, 'utf8'); return this.json.reviver ? JSON.parse(t, this.json.reviver) : JSON.parse(t); } catch { return null; }
  }
  _loadAll() {
    const c = this._read(path.join(this.dir, 'contacts.json'));
    if (c) {
      for (const r of c.contacts || []) this.contacts.set(r.id, r);
      for (const [l, p] of c.lidToPn || []) { this.lidToPn.set(l, p); this.pnToLid.set(p, l); }
      Object.assign(this.meta, c.meta || {});
    }
    for (const c2 of this._read(path.join(this.dir, 'chats.json')) || []) this.chats.set(c2.id, c2);
    for (const s of this._read(path.join(this.dir, 'statuses.json')) || []) this.statuses.set(`${s.poster}|${s.raw.key.id}`, s);
    this.pruneStatuses();
  }
}

module.exports = { Store, num, tsOf };
