'use strict';
// Signed webhook delivery. Every request carries:
//   X-Timestamp: unix seconds     X-Event: event name     X-Event-Id: unique id
//   X-Signature: sha256=<hex HMAC-SHA256 of "<timestamp>.<raw body>" with WEBHOOK_SECRET>
// Verify the signature and reject old timestamps (e.g. > 5 minutes) on your side.

const crypto = require('crypto');

class Webhook {
  constructor({ url, secret, log = () => {} }) {
    this.url = url; this.secret = secret; this.log = log;
    this.queue = []; this.running = false; this.seq = 0;
  }
  get enabled() { return !!this.url; }

  emit(event, data) {
    if (!this.enabled) return;
    if (this.queue.length > 1000) this.queue.shift();
    this.queue.push({ event, id: crypto.randomUUID(), seq: ++this.seq, data });
    this._run();
  }

  sign(timestamp, body) { return 'sha256=' + crypto.createHmac('sha256', this.secret).update(`${timestamp}.${body}`).digest('hex'); }

  async _run() {
    if (this.running) return;
    this.running = true;
    while (this.queue.length) {
      const ev = this.queue[0];
      const body = JSON.stringify({ id: ev.id, event: ev.event, sequence: ev.seq, createdAt: new Date().toISOString(), data: ev.data });
      let ok = false;
      for (let attempt = 0; attempt < 4 && !ok; attempt++) {
        if (attempt) await new Promise((r) => setTimeout(r, 1000 * 3 ** attempt));
        const ts = String(Math.floor(Date.now() / 1000));
        try {
          const res = await fetch(this.url, {
            method: 'POST', redirect: 'error', signal: AbortSignal.timeout(10_000), body,
            headers: { 'content-type': 'application/json', 'x-event': ev.event, 'x-event-id': ev.id, 'x-timestamp': ts, ...(this.secret ? { 'x-signature': this.sign(ts, body) } : {}) },
          });
          ok = res.ok || (res.status >= 400 && res.status < 500 && res.status !== 429);   // 4xx = receiver rejected it; don't hammer
        } catch (e) { this.log(`webhook attempt failed: ${e.message}`); }
      }
      if (!ok) this.log(`webhook dropped after retries: ${ev.event}`);
      this.queue.shift();
    }
    this.running = false;
  }
}

module.exports = { Webhook };
