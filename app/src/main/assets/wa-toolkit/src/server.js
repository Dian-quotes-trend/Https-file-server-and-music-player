'use strict';
// HTTP API (no framework). Bearer-token auth, JSON in/out, Server-Sent Events for live updates.

const http = require('http');
const fs = require('fs');
const path = require('path');
const crypto = require('crypto');
const J = require('./jid');
const media = require('./media');
const { Webhook } = require('./webhook');

const { UserError } = J;
const EVENTS = ['message', 'status', 'status-deleted', 'reaction', 'message-status', 'message-deleted', 'message-edited', 'open', 'close', 'logged-out', 'pairing-error', 'contacts-synced', 'contacts-updated', 'history'];
const digest = (s) => crypto.createHash('sha256').update(String(s)).digest();

function createServer({ wa, cfg, apiKey, log = console.log }) {
  const keyDigest = digest(apiKey);
  const sse = new Set();
  const webhook = new Webhook({ url: cfg.webhookUrl, secret: cfg.webhookSecret, log });
  const failures = new Map();   // ip -> { n, reset }

  // Every client event goes to webhook + SSE. QR codes and pairing codes are never forwarded.
  for (const ev of EVENTS) {
    wa.on(ev, (data) => {
      webhook.emit(ev, data ?? {});
      const frame = `event: ${ev}\ndata: ${JSON.stringify(data ?? {})}\n\n`;
      for (const res of Array.from(sse)) {
        try {
          if (res.writableEnded || res.destroyed) { sse.delete(res); continue; }
          res.write(frame);
        } catch {
          sse.delete(res);
          try { res.end(); } catch {}
        }
      }
    });
  }

  const routes = [];
  const route = (method, pattern, handler) => {
    const names = [];
    const rx = new RegExp('^' + pattern.replace(/:([a-z]+)/gi, (_, n) => { names.push(n); return '([^/]+)'; }).replace('*', '(.+)') + '/?$');
    if (pattern.includes('*')) names.push('rest');
    routes.push({ method, rx, names, handler });
  };

  const bool = (v) => (v === undefined ? undefined : /^(1|true|yes)$/i.test(v));
  const num = (v, d, max) => { const n = parseInt(v, 10); return Number.isFinite(n) && n >= 0 ? Math.min(n, max) : d; };
  const need = (body, ...keys) => { for (const k of keys) if (body[k] == null || body[k] === '') throw new UserError(`"${k}" is required.`); };
  const mediaUrl = (rel) => (rel ? `/v1/media/${rel.split('/').map(encodeURIComponent).join('/')}` : null);
  const withUrl = (r) => ({ ...r, url: mediaUrl(r.path) });

  // ── connection ──────────────────────────────────────────────────────
  route('GET', '/v1/status', () => wa.status());
  route('GET', '/v1/qr', () => { if (wa.state !== 'qr' || !wa.qr) throw new UserError('No QR code is waiting.', 'NO_QR', 404); return { qr: wa.qr }; });
  route('POST', '/v1/pair', async ({ body }) => { need(body, 'number'); return wa.requestPairing(body.number); });
  route('POST', '/v1/logout', async ({ body }) => { if (body.confirm !== true) throw new UserError('Send { "confirm": true } to log out and wipe local data.'); await wa.logout(); return { loggedOut: true }; });

  // ── contacts ────────────────────────────────────────────────────────
  route('GET', '/v1/contacts', ({ query }) => wa.store.listContacts({ search: query.get('search') || '', saved: bool(query.get('saved') ?? undefined), limit: num(query.get('limit'), 100, 1000), offset: num(query.get('offset'), 0, 1e9) }));
  route('POST', '/v1/contacts/sync', async () => wa.syncContacts());
  route('POST', '/v1/contacts/check', async ({ body }) => { need(body, 'numbers'); return { results: await wa.checkNumbers([].concat(body.numbers)) }; });
  route('GET', '/v1/contacts/:jid', async ({ params, query }) => {
    const c = wa.store.describe(J.toJid(params.jid));
    if (!c) throw new UserError('Unknown contact.', 'NOT_FOUND', 404);
    if (bool(query.get('picture'))) c.pictureUrl = await wa.profilePicture(c.jid);
    return c;
  });

  // ── chats & messages ────────────────────────────────────────────────
  route('GET', '/v1/chats', ({ query }) => wa.store.listChats({ limit: num(query.get('limit'), 100, 500), offset: num(query.get('offset'), 0, 1e9) }));
  route('GET', '/v1/chats/:jid/messages', ({ params, query }) => ({ messages: wa.history(params.jid, { limit: num(query.get('limit'), 50, 200), before: query.get('before') || undefined }) }));
  route('POST', '/v1/chats/:jid/read', async ({ params, body }) => wa.markRead(params.jid, body.ids));
  route('POST', '/v1/chats/:jid/presence', async ({ params, body }) => { need(body, 'state'); return wa.presence(params.jid, body.state); });
  route('POST', '/v1/messages', async ({ body }) => { need(body, 'to'); const { to, ...spec } = body; return { status: 201, body: await wa.send(to, spec) }; });
  route('POST', '/v1/messages/:id/react', async ({ params, body }) => { need(body, 'chat'); return wa.react(body.chat, params.id, body.emoji ?? ''); });
  route('POST', '/v1/messages/:id/edit', async ({ params, body }) => { need(body, 'chat', 'text'); return wa.edit(body.chat, params.id, body.text); });
  route('POST', '/v1/messages/:id/download', async ({ params, body }) => { need(body, 'chat'); return withUrl(await wa.downloadMessageMedia(body.chat, params.id)); });
  route('DELETE', '/v1/messages/:id', async ({ params, query }) => { const chat = query.get('chat'); if (!chat) throw new UserError('"chat" query parameter is required.'); return wa.deleteMessage(chat, params.id); });

  // ── statuses ────────────────────────────────────────────────────────
  route('GET', '/v1/statuses', ({ query }) => ({ statuses: wa.listStatuses({ poster: query.get('poster') ? J.toJid(query.get('poster')) : undefined }) }));
  route('POST', '/v1/statuses', async ({ body }) => ({ status: 201, body: await wa.postStatus(body) }));
  route('DELETE', '/v1/statuses/:id', async ({ params }) => wa.deleteStatus(params.id));
  route('POST', '/v1/statuses/:id/view', async ({ params, body }) => wa.viewStatus(params.id, body.poster ? J.toJid(body.poster) : undefined));
  route('POST', '/v1/statuses/:id/react', async ({ params, body }) => { need(body, 'emoji'); return wa.reactToStatus(params.id, body.poster ? J.toJid(body.poster) : undefined, body.emoji); });
  route('POST', '/v1/statuses/:id/download', async ({ params, body }) => withUrl(await wa.downloadStatusMedia(params.id, body.poster ? J.toJid(body.poster) : undefined)));

  // ── files & live events ─────────────────────────────────────────────
  route('GET', '/v1/media/*', ({ req, params, res }) => {
    const real = media.resolveMediaPath(cfg, params.rest);
    if (!real) throw new UserError('File not found.', 'NOT_FOUND', 404);
    let stat;
    try { stat = fs.statSync(real); } catch { throw new UserError('File not found.', 'NOT_FOUND', 404); }
    if (!stat.isFile()) throw new UserError('File not found.', 'NOT_FOUND', 404);
    const total = stat.size;
    const ext = path.extname(real).slice(1).toLowerCase();
    const type = (media.mimeFromName(real) || 'application/octet-stream').split(';')[0];
    const baseHeaders = {
      'content-type': type,
      'accept-ranges': 'bytes',
      'x-content-type-options': 'nosniff',
      'content-disposition': `inline; filename="${path.basename(real).replace(/[^\w.-]/g, '_')}"`,
      'cache-control': 'private, max-age=3600',
    };
    const rangeHdr = req.headers.range;
    if (rangeHdr && /^bytes=/.test(rangeHdr)) {
      const m = /^bytes=(\d*)-(\d*)$/.exec(String(rangeHdr).trim());
      if (m && (m[1] !== '' || m[2] !== '')) {
        let start = m[1] === '' ? Math.max(0, total - parseInt(m[2], 10)) : parseInt(m[1], 10);
        let end = m[1] === '' || m[2] === '' ? total - 1 : parseInt(m[2], 10);
        if (!Number.isFinite(start) || !Number.isFinite(end) || start < 0 || start >= total || end < start) {
          res.writeHead(416, { 'content-range': `bytes */${total}`, 'accept-ranges': 'bytes' });
          res.end();
          return { handled: true, ext };
        }
        if (end >= total) end = total - 1;
        res.writeHead(206, { ...baseHeaders, 'content-range': `bytes ${start}-${end}/${total}`, 'content-length': end - start + 1 });
        fs.createReadStream(real, { start, end }).pipe(res);
        return { handled: true, ext };
      }
    }
    res.writeHead(200, { ...baseHeaders, 'content-length': total });
    fs.createReadStream(real).pipe(res);
    return { handled: true, ext };
  });
  route('GET', '/v1/events', ({ req, res }) => {
    try {
      req.socket?.setNoDelay?.(true);
      req.socket?.setKeepAlive?.(true, 15_000);
      res.socket?.setNoDelay?.(true);
    } catch {}
    res.writeHead(200, { 'content-type': 'text/event-stream', 'cache-control': 'no-cache, no-transform', connection: 'keep-alive', 'x-accel-buffering': 'no' });
    if (typeof res.flushHeaders === 'function') res.flushHeaders();
    try { res.write(`: connected\n\nevent: ready\ndata: ${JSON.stringify(wa.status())}\n\n`); } catch { return { handled: true }; }
    sse.add(res);
    let cleaned = false;
    const cleanup = () => {
      if (cleaned) return;
      cleaned = true;
      clearInterval(beat);
      sse.delete(res);
    };
    const beat = setInterval(() => {
      try {
        if (res.writableEnded || res.destroyed) return cleanup();
        res.write(': ping\n\n');
      } catch {
        cleanup();
      }
    }, 15_000);
    beat.unref?.();
    req.on('close', cleanup);
    res.on('close', cleanup);
    res.on('error', cleanup);
    return { handled: true };
  });

  // ── plumbing ────────────────────────────────────────────────────────
  const send = (res, status, body) => {
    const text = JSON.stringify(body);
    res.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'content-length': Buffer.byteLength(text), 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' });
    res.end(text);
  };
  const fail = (res, status, code, message) => send(res, status, { error: { code, message } });

  function readBody(req) {
    return new Promise((resolve, reject) => {
      const chunks = []; let size = 0;
      req.on('data', (c) => { size += c.length; if (size > cfg.maxBodyBytes) { reject(new UserError(`Request is larger than ${Math.round(cfg.maxBodyBytes / 1048576)} MB.`, 'BODY_TOO_LARGE', 413)); req.destroy(); } else chunks.push(c); });
      req.on('end', () => {
        if (!chunks.length) return resolve({});
        try { const v = JSON.parse(Buffer.concat(chunks).toString('utf8')); if (!v || typeof v !== 'object' || Array.isArray(v)) throw 0; resolve(v); } catch { reject(new UserError('Body must be a JSON object.', 'BAD_JSON')); }
      });
      req.on('error', reject);
    });
  }

  function authed(req) {
    const h = req.headers.authorization || '';
    const m = /^Bearer\s+(.+)$/i.exec(h);
    return !!m && crypto.timingSafeEqual(digest(m[1].trim()), keyDigest);
  }

  const server = http.createServer(async (req, res) => {
    try {
      const url = new URL(req.url, 'http://x');
      if (url.pathname === '/health' && req.method === 'GET') return send(res, 200, { ok: true });

      const ip = req.socket.remoteAddress || '?';
      const f = failures.get(ip);
      if (f && f.n >= 20 && Date.now() < f.reset) return fail(res, 429, 'RATE_LIMITED', 'Too many failed attempts. Try again in a minute.');
      if (!authed(req)) {
        const e = f && Date.now() < f.reset ? f : { n: 0, reset: Date.now() + 60_000 };
        e.n += 1; failures.set(ip, e);
        if (failures.size > 5000) failures.clear();
        return fail(res, 401, 'UNAUTHORIZED', 'Missing or invalid API key (Authorization: Bearer <key>).');
      }

      let hit = null, params = {};
      let pathOk = false;
      for (const r of routes) {
        const m = r.rx.exec(url.pathname);
        if (!m) continue;
        pathOk = true;
        if (r.method !== req.method) continue;
        hit = r;
        r.names.forEach((n, i) => { try { params[n] = decodeURIComponent(m[i + 1]); } catch { params = null; } });
        break;
      }
      if (!hit) return pathOk ? fail(res, 405, 'METHOD_NOT_ALLOWED', 'Method not allowed.') : fail(res, 404, 'NOT_FOUND', 'No such endpoint.');
      if (!params) return fail(res, 400, 'BAD_REQUEST', 'Malformed URL encoding.');

      const body = req.method === 'POST' || req.method === 'PUT' ? await readBody(req) : {};
      const out = await hit.handler({ req, res, params, query: url.searchParams, body });
      if (out?.handled) return;
      if (out && typeof out.status === 'number' && 'body' in out) return send(res, out.status, out.body);
      return send(res, 200, out ?? { ok: true });
    } catch (err) {
      if (res.headersSent) { try { res.end(); } catch {} return; }
      if (err instanceof UserError) return fail(res, err.status, err.code, err.message);
      log(`[api] internal error: ${err.stack || err.message}`);
      return fail(res, 500, 'INTERNAL', 'Something went wrong. Check the server console.');
    }
  });
  server.requestTimeout = 5 * 60_000;
  server.headersTimeout = 30_000;

  return {
    server, webhook,
    listen: () => new Promise((resolve, reject) => { server.once('error', reject); server.listen(cfg.port, cfg.host, () => { server.off('error', reject); resolve(server.address()); }); }),
    close: () => new Promise((r) => { for (const s of sse) s.end(); server.close(() => r()); setTimeout(r, 2000).unref?.(); }),
  };
}

module.exports = { createServer, EVENTS };
