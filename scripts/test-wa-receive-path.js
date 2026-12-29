'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const EventEmitter = require('node:events');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');

const { WhatsApp } = require('../app/src/main/assets/wa-toolkit/src/client');
const { Store } = require('../app/src/main/assets/wa-toolkit/src/store');

function makeTempCfg() {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'wa-audit-'));
  return {
    dir,
    cfg: {
      authDir: path.join(dir, 'auth'),
      storeDir: path.join(dir, 'store'),
      mediaDir: path.join(dir, 'media'),
      maxMessagesPerChat: 300,
      syncFullHistory: true,
      autoDownloadMedia: false,
      autoDownloadStatus: false,
      autoViewStatus: false,
      saveViewOnce: false,
      logLevel: 'silent',
    },
  };
}

function makeFakeSocket() {
  const ev = new EventEmitter();
  const ws = new EventEmitter();
  ws.readyState = 1;
  ws.ping = () => {};
  return {
    ev,
    ws,
    user: { id: '256700000001@s.whatsapp.net', lid: '111111@lid' },
    ended: false,
    end() { this.ended = true; },
    sendPresenceUpdate: async () => {},
    sendMessage: async () => ({ key: { id: 'sent-1', fromMe: true } }),
    resyncAppState: async () => {},
  };
}

function createClientWithFakeSocket(t) {
  const { dir, cfg } = makeTempCfg();
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const store = new Store({ dir: cfg.storeDir, maxPerChat: cfg.maxMessagesPerChat });
  const sock = makeFakeSocket();
  const wa = new WhatsApp(cfg, {
    baileys: {
      DisconnectReason: { loggedOut: 401, restartRequired: 515, connectionReplaced: 440 },
    },
  });
  wa.store = store;
  wa.stopped = false;
  wa.sock = sock;
  wa.state = 'open';
  wa.own = '256700000001@s.whatsapp.net';
  wa._bind(sock, { creds: {} }, async () => {}, wa._authDirGen);
  return { wa, sock, store };
}

test('separate WS frames, Baileys events, upserts, store, and emitted counters advance distinctly', async (t) => {
  const { wa, sock, store } = createClientWithFakeSocket(t);
  const emitted = [];
  wa.on('message', (m) => emitted.push(m));

  // 1. Raw WS pong/message should ONLY advance wsFramesSeen/lastWsFrameAt, not Baileys events or upserts.
  sock.ws.emit('pong');
  sock.ws.emit('message', Buffer.from('ping'));
  let st = wa.status();
  assert.equal(st.syncDiag.wsFramesSeen, 2);
  assert.ok(st.lastWsFrameAt > 0);
  assert.equal(st.syncDiag.baileysEventsSeen, 0);
  assert.equal(st.syncDiag.upsertsSeen, 0);
  assert.equal(st.syncDiag.messagesEmitted, 0);

  // 2. connection.update with receivedPendingNotifications advances Baileys event counter, NOT upserts.
  sock.ev.emit('connection.update', { receivedPendingNotifications: true });
  await new Promise((r) => setImmediate(r));
  st = wa.status();
  assert.equal(st.receivedPendingNotifications, true);
  assert.equal(st.syncDiag.receivedPendingNotifications, true);
  assert.equal(st.syncDiag.baileysEventsSeen, 1);
  assert.equal(st.syncDiag.upsertsSeen, 0);

  // 3. New personal notify message advances upsert -> store -> emit.
  const nowS = Math.floor(Date.now() / 1000);
  sock.ev.emit('messages.upsert', {
    type: 'notify',
    messages: [{
      key: { id: 'msg-1', remoteJid: '256700000099@s.whatsapp.net', fromMe: false },
      message: { conversation: 'hello world' },
      messageTimestamp: nowS,
      pushName: 'Alice',
    }],
  });
  await new Promise((r) => setTimeout(r, 40));

  st = wa.status();
  assert.equal(st.syncDiag.upsertBatchesSeen, 1);
  assert.equal(st.syncDiag.upsertBatchesProcessed, 1);
  assert.equal(st.syncDiag.upsertsSeen, 1);
  assert.equal(st.syncDiag.messagesStored, 1);
  assert.equal(st.syncDiag.messagesEmitted, 1);
  assert.ok(st.syncDiag.lastUpsertProcessedAt > 0);
  assert.ok(st.syncDiag.lastMessageEmittedAt > 0);
  assert.equal(st.syncDiag.pendingUpsertBatches, 0);
  assert.equal(emitted.length, 1);
  assert.equal(emitted[0].text, 'hello world');
  assert.ok(store.findMessage('256700000099@s.whatsapp.net', 'msg-1'));
});

test('PN and LID personal JIDs accepted; group, channel, and broadcast excluded', async (t) => {
  const { wa, sock } = createClientWithFakeSocket(t);
  const emitted = [];
  wa.on('message', (m) => emitted.push(m));
  const nowS = Math.floor(Date.now() / 1000);

  sock.ev.emit('messages.upsert', {
    type: 'notify',
    messages: [
      { key: { id: 'pn-1', remoteJid: '256700000010@s.whatsapp.net', fromMe: false }, message: { conversation: 'pn' }, messageTimestamp: nowS },
      { key: { id: 'lid-1', remoteJid: '987654321@lid', fromMe: false }, message: { conversation: 'lid' }, messageTimestamp: nowS },
      { key: { id: 'grp-1', remoteJid: '123456@g.us', fromMe: false }, message: { conversation: 'group' }, messageTimestamp: nowS },
      { key: { id: 'nl-1', remoteJid: '120363000@newsletter', fromMe: false }, message: { conversation: 'channel' }, messageTimestamp: nowS },
      { key: { id: 'bc-1', remoteJid: '12345@broadcast', fromMe: false }, message: { conversation: 'broadcast' }, messageTimestamp: nowS },
    ],
  });
  await new Promise((r) => setTimeout(r, 40));

  const ids = emitted.map((m) => m.id).sort();
  assert.deepEqual(ids, ['lid-1', 'pn-1']);
  assert.equal(wa.status().syncDiag.messagesStored, 2);
  assert.equal(wa.status().syncDiag.messagesSkipped, 3);
});

test('large append backlog does not starve a subsequent live notify message', async (t) => {
  const { wa, sock } = createClientWithFakeSocket(t);
  const order = [];
  const origUpsert = wa._upsert.bind(wa);
  wa._upsert = async (u) => {
    order.push(`${u.type}:${u.messages[0]?.key?.id}`);
    // Simulate slow batch processing for each history append batch.
    if (u.type === 'append') {
      await new Promise((r) => setTimeout(r, 15));
    }
    return origUpsert(u);
  };

  const nowS = Math.floor(Date.now() / 1000);
  // Queue 10 history append batches first (first starts draining immediately, 9 stay queued).
  for (let i = 0; i < 10; i++) {
    sock.ev.emit('messages.upsert', {
      type: 'append',
      messages: [{
        key: { id: `hist-${i}`, remoteJid: '256700000020@s.whatsapp.net', fromMe: false },
        message: { conversation: `old ${i}` },
        messageTimestamp: nowS - 3600 * 48 - i,
      }],
    });
  }
  // Enqueue a fresh live notify message while the append backlog is queued.
  sock.ev.emit('messages.upsert', {
    type: 'notify',
    messages: [{
      key: { id: 'live-now', remoteJid: '256700000020@s.whatsapp.net', fromMe: false },
      message: { conversation: 'urgent live' },
      messageTimestamp: nowS,
    }],
  });

  await new Promise((r) => setTimeout(r, 350));

  const liveIdx = order.indexOf('notify:live-now');
  assert.ok(liveIdx >= 0, 'live notify message must be processed');
  assert.ok(liveIdx <= 1, `live notify should preempt queued append backlog, got order: ${order.join(', ')}`);
  assert.equal(order.length, 11, 'no append or notify message may be dropped');
  assert.equal(wa.status().syncDiag.pendingUpsertBatches, 0);
});

test('stopped engine cannot be restarted by _forceReconnect or stale queued upserts', async (t) => {
  const { wa, sock } = createClientWithFakeSocket(t);
  let reconnectCalls = 0;
  wa._scheduleReconnect = () => { reconnectCalls += 1; };

  await wa.stop();
  assert.equal(wa.stopped, true);
  assert.equal(wa.state, 'idle');

  // Attempt forceReconnect after stop — must be a no-op.
  wa._forceReconnect('stale watchdog trigger');
  assert.equal(reconnectCalls, 0);
  assert.equal(wa.state, 'idle');

  // Emit upsert on old socket after stop — must be ignored.
  sock.ev.emit('messages.upsert', {
    type: 'notify',
    messages: [{
      key: { id: 'after-stop', remoteJid: '256700000099@s.whatsapp.net', fromMe: false },
      message: { conversation: 'should ignore' },
      messageTimestamp: Math.floor(Date.now() / 1000),
    }],
  });
  await new Promise((r) => setTimeout(r, 30));
  assert.equal(wa.status().syncDiag.upsertsSeen, 0);
});
