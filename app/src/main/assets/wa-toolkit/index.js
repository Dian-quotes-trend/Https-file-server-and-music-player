'use strict';
const config = require('./src/config');
const { WhatsApp } = require('./src/client');
const { createServer } = require('./src/server');

async function main() {
  const cfg = config.build();
  const { key, created, file } = config.ensureApiKey(cfg);
  const wa = new WhatsApp(cfg);
  const api = createServer({ wa, cfg, apiKey: key, log: (m) => console.error(m) });

  // Plain console log of what happens (no secrets, no media).
  const who = (n) => `${n.fromName || n.from || '?'}`;
  wa.on('message', (n) => console.log(`${n.fromMe ? '→' : '←'} ${n.chatName || n.chat}: ${n.type}${n.viewOnce ? ' (view once)' : ''}${n.text ? ` "${n.text.slice(0, 80)}"` : ''}`));
  wa.on('status', (s) => { if (!s.fromMe) console.log(`● status from ${who(s)}: ${s.type}${s.text ? ` "${s.text.slice(0, 60)}"` : ''}`); });
  wa.on('reaction', (r) => console.log(`${r.emoji || '(removed)'} reaction from ${r.fromName || r.from}`));
  wa.on('contacts-synced', (s) => console.log(`✓ contacts synced: ${s.total} known, ${s.saved} saved`));

  const addr = await api.listen().catch((err) => { console.error(`✗ API could not start on ${cfg.host}:${cfg.port}: ${err.message}`); return null; });
  if (addr) {
    const shown = cfg.publicHost || (cfg.host === '0.0.0.0' ? 'YOUR_SERVER_IP' : cfg.host);
    console.log(`API: http://${shown}:${addr.port}/v1   (Authorization: Bearer <key>)`);
    if (created) console.log(`API key created and saved to ${file}:\n  ${key}`);
    else console.log(file ? `API key: see ${file}` : 'API key: from API_KEY');
    if (cfg.host === '0.0.0.0') console.log('Note: listening on all interfaces over plain HTTP — put it behind HTTPS (reverse proxy) before exposing it.');
    if (api.webhook.enabled) console.log('Webhook: enabled');
  }

  await wa.start();

  let closing = false;
  const shutdown = async () => {
    if (closing) return; closing = true;
    console.log('\nShutting down…');
    await wa.stop().catch(() => {});
    await api.close().catch(() => {});
    process.exit(0);
  };
  process.on('SIGINT', shutdown);
  process.on('SIGTERM', shutdown);
}

process.on('unhandledRejection', (e) => console.error('Unhandled rejection:', e?.message || e));
process.on('uncaughtException', (e) => console.error('Uncaught exception:', e?.message || e));
main().catch((e) => { console.error('Fatal:', e); process.exit(1); });
