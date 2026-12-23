'use strict';
// Builds the Baileys `sendMessage` content object for every kind of message and status.

const { UserError } = require('./jid');
const media = require('./media');

const AUDIO_OK = /^audio\/(mpeg|mp4|aac|ogg|amr|x-m4a|mp3)/i;
const VIDEO_OK = /^video\/(mp4|3gpp)/i;
const MAX_TEXT = 65000;

function validEmoji(e) {
  if (e === '' || e == null) return true;                       // empty string removes a reaction
  const s = String(e);
  if (s.length > 20) return false;
  const parts = [...new Intl.Segmenter(undefined, { granularity: 'grapheme' }).segment(s)];
  return parts.length === 1 && /\P{ASCII}/u.test(s);
}

function vcard(name, number) {
  const digits = String(number || '').replace(/\D/g, '');
  if (digits.length < 7) throw new UserError('Each contact needs a phone number.');
  const fn = String(name || `+${digits}`).replace(/[\r\n;,\\]/g, ' ').trim();
  return `BEGIN:VCARD\nVERSION:3.0\nFN:${fn}\nTEL;type=CELL;type=VOICE;waid=${digits}:+${digits}\nEND:VCARD`;
}

function inferType(spec, m) {
  if (spec.text != null && !spec.media) return 'text';
  if (spec.latitude != null) return 'location';
  if (spec.contacts) return 'contact';
  if (m) {
    if (/^image\/webp$/i.test(m.mimetype) && !spec.caption) return 'document';
    if (m.mimetype.startsWith('image/')) return 'image';
    if (m.mimetype.startsWith('video/')) return 'video';
    if (m.mimetype.startsWith('audio/')) return 'audio';
    return 'document';
  }
  throw new UserError('Could not tell what to send: give "type" and the matching fields.');
}

const caption = (spec) => (spec.caption != null ? String(spec.caption).slice(0, 3000) : undefined);

async function toVideo(m, wantGif) {
  const ok = VIDEO_OK.test(m.mimetype) && !wantGif;
  if (ok) return { buffer: m.buffer, mimetype: 'video/mp4' };
  if (!media.hasFfmpeg()) throw new UserError(`${wantGif ? 'GIFs' : 'This video format'} needs ffmpeg installed on the server to convert it to MP4.`, 'CONVERT_UNAVAILABLE', 422);
  return { buffer: await media.toMp4(m.buffer), mimetype: 'video/mp4' };
}

/** spec.type: text | image | video | gif | audio | voice | document | sticker | location | contact */
async function buildContent(spec, cfg, { status = false } = {}) {
  if (!spec || typeof spec !== 'object') throw new UserError('Request body must be a JSON object.');
  const m = spec.media ? await media.resolveInput(spec.media, cfg) : null;
  const type = String(spec.type || inferType(spec, m)).toLowerCase();
  const viewOnce = !status && !!spec.viewOnce;

  switch (type) {
    case 'text': {
      const text = String(spec.text ?? '');
      if (!text.trim()) throw new UserError('"text" is required.');
      if (text.length > MAX_TEXT) throw new UserError(`Text is longer than ${MAX_TEXT} characters.`);
      return { type, content: { text } };
    }
    case 'image': {
      if (!m) throw new UserError('"media" is required.');
      if (!m.mimetype.startsWith('image/')) throw new UserError(`That file is ${m.mimetype}, not an image.`);
      return { type, content: { image: m.buffer, mimetype: m.mimetype, caption: caption(spec), viewOnce } };
    }
    case 'video':
    case 'gif': {
      if (!m) throw new UserError('"media" is required.');
      if (!m.mimetype.startsWith('video/') && !(type === 'gif' && m.mimetype === 'image/gif')) throw new UserError(`That file is ${m.mimetype}, not a video.`);
      const v = await toVideo(m, type === 'gif' && m.mimetype === 'image/gif');
      return { type, content: { video: v.buffer, mimetype: v.mimetype, caption: caption(spec), gifPlayback: type === 'gif', viewOnce } };
    }
    case 'audio':
    case 'voice': {
      if (!m) throw new UserError('"media" is required.');
      if (!m.mimetype.startsWith('audio/') && !m.mimetype.startsWith('video/')) throw new UserError(`That file is ${m.mimetype}, not audio.`);
      const ptt = type === 'voice' || (status && spec.voice !== false);
      let buffer = m.buffer; let mimetype = m.mimetype;
      const isOpus = /ogg/i.test(mimetype);
      if (ptt && !isOpus) {
        if (!media.hasFfmpeg()) throw new UserError('Voice notes must be Ogg/Opus. Send an .ogg/.opus file or install ffmpeg on the server.', 'CONVERT_UNAVAILABLE', 422);
        buffer = await media.toVoiceNote(buffer); mimetype = 'audio/ogg; codecs=opus';
      } else if (ptt) mimetype = 'audio/ogg; codecs=opus';
      else if (!AUDIO_OK.test(mimetype)) {
        if (!media.hasFfmpeg()) throw new UserError(`Audio format ${mimetype} needs ffmpeg installed to convert it.`, 'CONVERT_UNAVAILABLE', 422);
        buffer = await media.toAudioAac(buffer); mimetype = 'audio/aac';
      }
      return { type: ptt ? 'voice' : 'audio', content: { audio: buffer, mimetype, ptt, viewOnce } };
    }
    case 'document': {
      if (!m) throw new UserError('"media" is required.');
      const fileName = String(spec.fileName || m.fileName || `file.${media.extFromMime(m.mimetype)}`).replace(/[\\/\r\n]/g, '_');
      return { type, content: { document: m.buffer, mimetype: spec.mimetype || m.mimetype, fileName, caption: caption(spec) } };
    }
    case 'sticker': {
      if (!m) throw new UserError('"media" is required.');
      let buffer = m.buffer;
      if (m.mimetype !== 'image/webp') {
        if (!media.hasFfmpeg()) throw new UserError('Stickers must be WebP. Send a .webp file or install ffmpeg on the server.', 'CONVERT_UNAVAILABLE', 422);
        buffer = await media.toSticker(buffer);
      }
      return { type, content: { sticker: buffer } };
    }
    case 'location': {
      const lat = Number(spec.latitude), lon = Number(spec.longitude);
      if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat) > 90 || Math.abs(lon) > 180) throw new UserError('"latitude" and "longitude" must be valid coordinates.');
      return { type, content: { location: { degreesLatitude: lat, degreesLongitude: lon, name: spec.name, address: spec.address } } };
    }
    case 'contact':
    case 'contacts': {
      const list = Array.isArray(spec.contacts) ? spec.contacts : [];
      if (!list.length || list.length > 10) throw new UserError('"contacts" must be a list of 1-10 { name, number }.');
      return { type: 'contact', content: { contacts: { displayName: String(list[0].name || list[0].number), contacts: list.map((c) => ({ displayName: String(c.name || c.number), vcard: vcard(c.name, c.number) })) } } };
    }
    default:
      throw new UserError(`Unknown message type "${type}". Use text, image, video, gif, audio, voice, document, sticker, location or contact.`);
  }
}

const FONT_MAX = 10;
/** Statuses: text (colour + font), image, video, audio (voice note). */
async function buildStatus(spec, cfg) {
  const type = String(spec?.type || (spec?.media ? '' : 'text')).toLowerCase();
  const built = await buildContent({ ...spec, type: type || undefined, viewOnce: false }, cfg, { status: true });
  if (!['text', 'image', 'video', 'gif', 'voice', 'audio'].includes(built.type)) throw new UserError('Status can be text, image, video or audio.');
  const options = {};
  if (spec.backgroundColor != null) {
    if (!/^#[0-9a-f]{6}$/i.test(String(spec.backgroundColor))) throw new UserError('"backgroundColor" must be a hex colour like #1B8755.');
    options.backgroundColor = String(spec.backgroundColor);
  } else if (built.type === 'text' || built.type === 'voice' || built.type === 'audio') options.backgroundColor = '#1B8755';
  if (spec.font != null) {
    const f = Number(spec.font);
    if (!Number.isInteger(f) || f < 0 || f > FONT_MAX) throw new UserError(`"font" must be a whole number from 0 to ${FONT_MAX}.`);
    options.font = f;
  } else if (built.type === 'text') options.font = 1;
  if (built.type === 'audio') { built.content.ptt = true; built.content.mimetype = built.content.mimetype || 'audio/ogg; codecs=opus'; }
  return { type: built.type, content: built.content, options };
}

module.exports = { buildContent, buildStatus, validEmoji, vcard };
