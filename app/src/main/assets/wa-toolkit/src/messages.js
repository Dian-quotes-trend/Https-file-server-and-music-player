'use strict';
// Turns Baileys' raw WAMessage into one flat, app-friendly object.

const J = require('./jid');
const { num, tsOf } = require('./store');

const VIEW_ONCE_WRAPPERS = ['viewOnceMessage', 'viewOnceMessageV2', 'viewOnceMessageV2Extension'];
const PLAIN_WRAPPERS = [
  'ephemeralMessage',
  'documentWithCaptionMessage',
  'editedMessage',
  'botInvokeMessage',
  'lottieStickerMessage',
  'deviceSentMessage',
  'associatedChildMessage',
  'groupStatusMessage',
  'groupStatusMessageV2',
  'questionMessage',
];

/** Peel wrapper layers. Returns the real content plus whether it was sent view-once. */
function unwrap(message) {
  let m = message || {};
  let viewOnce = false;
  for (let i = 0; i < 10; i++) {
    const vo = VIEW_ONCE_WRAPPERS.find((k) => m[k]?.message);
    if (vo) { viewOnce = true; m = m[vo].message; continue; }
    const pw = PLAIN_WRAPPERS.find((k) => m[k]?.message);
    if (pw) { m = m[pw].message; continue; }
    if (m.futureProofMessage?.message) { m = m.futureProofMessage.message; continue; }
    break;
  }
  const media = m.imageMessage || m.videoMessage || m.audioMessage;
  if (media?.viewOnce) viewOnce = true;
  return { content: m, viewOnce };
}

const MEDIA_KEYS = { imageMessage: 'image', videoMessage: 'video', audioMessage: 'audio', documentMessage: 'document', stickerMessage: 'sticker', ptvMessage: 'video' };

function classify(content, viewOnce) {
  if (content.conversation != null) return { type: 'text', text: content.conversation };
  if (content.extendedTextMessage) return { type: 'text', text: content.extendedTextMessage.text || '' };
  for (const k of Object.keys(MEDIA_KEYS)) {
    const x = content[k];
    if (!x) continue;
    let type = MEDIA_KEYS[k];
    if (k === 'videoMessage' && x.gifPlayback) type = 'gif';
    if (k === 'audioMessage' && x.ptt) type = 'voice';
    if (k === 'ptvMessage') type = 'video_note';
    return {
      type, key: k, text: x.caption || '',
      media: {
        mimetype: x.mimetype || null, size: num(x.fileLength) || null, seconds: x.seconds || null,
        width: x.width || null, height: x.height || null, fileName: x.fileName || null,
        animated: !!x.isAnimated || undefined, ptt: !!x.ptt || undefined, gif: !!x.gifPlayback || undefined,
        viewOnce: viewOnce || undefined, path: null, url: null,
      },
    };
  }
  if (content.locationMessage || content.liveLocationMessage) {
    const l = content.locationMessage || content.liveLocationMessage;
    return { type: 'location', location: { latitude: l.degreesLatitude, longitude: l.degreesLongitude, name: l.name || null, address: l.address || null, live: !!content.liveLocationMessage } };
  }
  if (content.contactMessage) return { type: 'contact', contacts: [{ name: content.contactMessage.displayName, vcard: content.contactMessage.vcard }] };
  if (content.contactsArrayMessage) return { type: 'contact', contacts: (content.contactsArrayMessage.contacts || []).map((c) => ({ name: c.displayName, vcard: c.vcard })) };
  if (content.reactionMessage) return { type: 'reaction', emoji: content.reactionMessage.text || '', target: content.reactionMessage.key };
  if (content.protocolMessage) return { type: 'protocol', protocol: content.protocolMessage };
  if (content.pollCreationMessage || content.pollCreationMessageV2 || content.pollCreationMessageV3 || content.pollCreationMessageV4) {
    const p = content.pollCreationMessage || content.pollCreationMessageV2 || content.pollCreationMessageV3 || content.pollCreationMessageV4;
    return { type: 'poll', text: p.name || '', options: (p.options || []).map((o) => o.optionName) };
  }
  if (content.buttonsMessage) return { type: 'text', text: content.buttonsMessage.contentText || content.buttonsMessage.text || '' };
  if (content.templateMessage?.hydratedTemplate) {
    const h = content.templateMessage.hydratedTemplate;
    return { type: 'text', text: h.hydratedContentText || h.hydratedTitleText || '' };
  }
  if (content.listMessage) return { type: 'text', text: content.listMessage.description || content.listMessage.title || '' };
  if (content.interactiveMessage?.body?.text) return { type: 'text', text: content.interactiveMessage.body.text };
  if (content.eventMessage?.name) return { type: 'text', text: content.eventMessage.name };
  if (content.buttonsResponseMessage) return { type: 'text', text: content.buttonsResponseMessage.selectedDisplayText || content.buttonsResponseMessage.selectedButtonId || '' };
  if (content.listResponseMessage) return { type: 'text', text: content.listResponseMessage.title || '' };
  if (content.templateButtonReplyMessage) return { type: 'text', text: content.templateButtonReplyMessage.selectedDisplayText || '' };
  const first = Object.keys(content).find((k) => k !== 'messageContextInfo');
  return { type: 'unknown', kind: first || null };
}

function contextOf(content) {
  for (const v of Object.values(content)) if (v && typeof v === 'object' && v.contextInfo) return v.contextInfo;
  return null;
}

const STATUS_NAMES = { 0: 'error', 1: 'pending', 2: 'sent', 3: 'delivered', 4: 'read', 5: 'played', ERROR: 'error', PENDING: 'pending', SERVER_ACK: 'sent', DELIVERY_ACK: 'delivered', READ: 'read', PLAYED: 'played' };
const toMediaUrl = (rel) => (rel ? '/v1/media/' + String(rel).split('/').map(encodeURIComponent).join('/') : null);

/** Who sent it. In a personal chat that is the other person, or us. */
function senderOf(raw, own) {
  if (raw.key.fromMe) return own || null;
  return raw.key.participant || raw.key.remoteJid;
}

function normalize(raw, store, own) {
  const { content, viewOnce } = unwrap(raw.message);
  const c = classify(content, viewOnce);
  const chat = store.canonical(raw.key.remoteJid);
  const fromJid = raw.key.fromMe ? (own || null) : chat;
  const ctx = contextOf(content);
  const statusVal = raw.status != null ? (STATUS_NAMES[raw.status] || String(raw.status).toLowerCase()) : '';
  const out = {
    id: raw.key.id,
    chat,
    chatName: store.displayName(chat),
    from: fromJid ? store.canonical(fromJid) : null,
    fromName: raw.key.fromMe ? 'me' : (store.displayName(chat) || raw.pushName || null),
    fromMe: !!raw.key.fromMe,
    timestamp: tsOf(raw),
    type: c.type,
    text: c.text ?? '',
    status: statusVal,
    viewOnce,
    deleted: !!raw._deleted,
    edited: !!raw._edited,
  };
  if (c.media) out.media = c.media;
  if (c.location) out.location = c.location;
  if (c.contacts) out.contacts = c.contacts;
  if (c.options) out.options = c.options;
  if (c.type === 'reaction') { out.emoji = c.emoji; out.target = c.target; }
  if (c.type === 'unknown') out.kind = c.kind;
  if (raw._mediaPath) out.media = { ...(out.media || {}), path: raw._mediaPath, url: toMediaUrl(raw._mediaPath) };
  if (raw._reactions && typeof raw._reactions === 'object') {
    const rx = Object.values(raw._reactions).filter((v) => v && v.emoji);
    if (rx.length) out.reactions = rx;
  }
  if (ctx?.stanzaId) out.quoted = { id: ctx.stanzaId, from: ctx.participant ? store.canonical(ctx.participant) : null };
  return out;
}

const hasMedia = (content) => Object.keys(MEDIA_KEYS).some((k) => content[k]);

module.exports = { unwrap, classify, normalize, senderOf, hasMedia, contextOf, MEDIA_KEYS };
