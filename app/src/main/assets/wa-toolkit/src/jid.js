'use strict';
// JID helpers. This toolkit handles PERSONAL chats only: <number>@s.whatsapp.net
// and the privacy-address form <id>@lid. Groups, channels and broadcast lists are
// refused everywhere except the status feed (status@broadcast).

const STATUS_JID = 'status@broadcast';

class UserError extends Error {
  constructor(message, code = 'BAD_REQUEST', status = 400) { super(message); this.code = code; this.status = status; }
}

function decode(jid) {
  const m = /^([^@:]+)(?::(\d+))?@([a-z.]+)$/i.exec(String(jid || ''));
  return m ? { user: m[1], device: m[2], server: m[3].toLowerCase() } : null;
}

/** Strip the device suffix: 123:4@s.whatsapp.net -> 123@s.whatsapp.net */
function normalize(jid) {
  const d = decode(jid);
  return d ? `${d.user}@${d.server}` : null;
}

const isPn = (jid) => decode(jid)?.server === 's.whatsapp.net';
const isLid = (jid) => decode(jid)?.server === 'lid';
const isPersonal = (jid) => isPn(jid) || isLid(jid);
const isStatus = (jid) => jid === STATUS_JID;
const phoneOf = (jid) => (isPn(jid) ? decode(jid).user : null);

/** Anything that must be ignored: groups, channels, broadcast lists, bots, communities. */
function isExcluded(jid) {
  if (!jid || isStatus(jid)) return false;
  return !isPersonal(jid);
}

/** Accept "+256 700 000 000", "256700000000" or a full personal JID. */
function toJid(input) {
  const s = String(input ?? '').trim();
  if (!s) throw new UserError('Recipient is required.');
  if (s.includes('@')) {
    const n = normalize(s);
    if (!n || !isPersonal(n)) throw new UserError('Only personal chats are supported (groups, channels and broadcast lists are disabled).', 'PERSONAL_ONLY');
    return n;
  }
  const digits = s.replace(/\D/g, '');
  if (digits.length < 7 || digits.length > 15) throw new UserError('Recipient must be a phone number with country code, e.g. 256700000000.');
  return `${digits}@s.whatsapp.net`;
}

module.exports = { STATUS_JID, UserError, decode, normalize, isPn, isLid, isPersonal, isStatus, isExcluded, phoneOf, toJid };
