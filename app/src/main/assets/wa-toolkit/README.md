# wa-toolkit

A Node.js WhatsApp backend for **personal chats** (groups are deliberately switched off), built on
[Baileys](https://github.com/WhiskeySockets/Baileys) (`@whiskeysockets/baileys` 7.0.0-rc14).
It gives your app one small HTTP API for:

- sending and receiving **text, images, video, GIFs, audio, voice notes, documents, stickers, locations, contact cards**
- **view-once** images, videos and audio (send, and receive)
- reply / react / edit / delete / read receipts / typing indicators
- **statuses**: post text (colour + font), image, video, audio; view, **react**, download and delete
- **contact sync** so saved contacts show their names (phone-number and `@lid` addresses merged into one person)
- live events over **Server-Sent Events** and **signed webhooks**

## Run it

```bash
npm install
cp .env.example .env     # optional – everything has defaults
npm start
```

First start: scan the QR in the console (WhatsApp → Linked devices → Link a device), or set
`PAIR_NUMBER=2567…` in `.env` to get an 8-character pairing code instead.
An API key is created and saved to `data/api-key` (mode 0600) the first time.

On Pterodactyl/Wings the port comes from `SERVER_PORT` and the server binds `0.0.0.0`; elsewhere it binds
`127.0.0.1` (set `HOST=0.0.0.0` to expose it). It is plain HTTP – put HTTPS in front before exposing it.
`ffmpeg` on the server is optional but recommended: it is what turns WAV/WebM/GIF/PNG into formats WhatsApp
accepts (voice notes, videos, stickers).

**Keep when updating:** `data/` (login, contacts, messages, API key) and `.env`. Deleting `data/auth` logs the bot out.

## API

All routes need `Authorization: Bearer <key>` except `GET /health`. Errors look like
`{ "error": { "code": "NOT_ON_WHATSAPP", "message": "…" } }`. Numbers can be `256700000000`, `+256 700 000 000`
or a JID. Group/channel/broadcast JIDs are refused with `PERSONAL_ONLY`.

Media is passed as `"media": { "url": "https://…" }`, `{ "base64": "…" }` (or a `data:` URL), or
`{ "path": "file.jpg" }` (a file inside `data/uploads` only). URLs pointing at internal addresses are blocked.

| | |
|---|---|
| `GET /v1/status` | connection state, your number, contact counts |
| `GET /v1/qr` · `POST /v1/pair {number}` | link a phone while waiting (QR text / pairing code) |
| `POST /v1/logout {confirm:true}` | log out and wipe local data |
| **Contacts** | |
| `GET /v1/contacts?search=&saved=true&limit=&offset=` | list; `name` is the saved name when you have one |
| `GET /v1/contacts/:jid?picture=true` | one contact (+ profile picture URL) |
| `POST /v1/contacts/sync` | ask WhatsApp to re-send the address book |
| `POST /v1/contacts/check {numbers:[…]}` | which numbers are on WhatsApp |
| **Chats & messages** | |
| `GET /v1/chats` · `GET /v1/chats/:jid/messages?limit=&before=` | conversations / history |
| `POST /v1/messages` | send (below) |
| `POST /v1/messages/:id/react {chat, emoji}` | react (`""` removes) |
| `POST /v1/messages/:id/edit {chat, text}` · `DELETE /v1/messages/:id?chat=` | edit / delete for everyone (own messages) |
| `POST /v1/messages/:id/download {chat}` | save an incoming file; returns `url` under `/v1/media/…` |
| `POST /v1/chats/:jid/read` · `POST /v1/chats/:jid/presence {state}` | read receipts / `composing`, `recording`, `paused` |
| **Statuses** | |
| `POST /v1/statuses` | post (below) |
| `GET /v1/statuses?poster=` | statuses you have received (last 24 h) and your own |
| `POST /v1/statuses/:id/view {poster}` · `…/react {poster, emoji}` · `…/download {poster}` | |
| `DELETE /v1/statuses/:id` | delete your status |
| **Live** | |
| `GET /v1/events` | Server-Sent Events stream |
| `GET /v1/media/<path>` | download a saved file |

### Sending

```jsonc
POST /v1/messages
{ "to": "256700000000", "type": "text", "text": "Hello", "quoted": "<message id to reply to>" }
{ "to": "…", "type": "image",    "media": {"url": "https://…/a.jpg"}, "caption": "hi", "viewOnce": true }
{ "to": "…", "type": "video",    "media": {"base64": "…"}, "caption": "clip" }
{ "to": "…", "type": "gif",      "media": {"url": "https://…/a.gif"} }
{ "to": "…", "type": "audio",    "media": {"url": "…/song.mp3"} }
{ "to": "…", "type": "voice",    "media": {"url": "…/note.ogg"}, "viewOnce": true }
{ "to": "…", "type": "document", "media": {"url": "…/r.pdf"}, "fileName": "Report.pdf", "caption": "FYI" }
{ "to": "…", "type": "sticker",  "media": {"url": "…/s.webp"} }
{ "to": "…", "type": "location", "latitude": 0.3476, "longitude": 32.5825, "name": "Kampala" }
{ "to": "…", "type": "contact",  "contacts": [{ "name": "Jane", "number": "256755000111" }] }
```

`type` can be left out when `media` is given – it is worked out from the file.

### Posting a status

```jsonc
POST /v1/statuses
{ "type": "text",  "text": "Good morning ☀️", "backgroundColor": "#1B8755", "font": 3 }
{ "type": "image", "media": {"url": "…"}, "caption": "sunset" }
{ "type": "video", "media": {"url": "…"}, "caption": "trip" }
{ "type": "audio", "media": {"url": "…"}, "backgroundColor": "#123456" }   // sent as a voice-note status
{ "type": "text",  "text": "…", "audience": "all" | "saved" | ["256700000000", …] }
```

`audience` defaults to `saved` (people saved in your address book). The status is addressed to those phone numbers
plus your own account; if the address book hasn't synced yet you get `NO_AUDIENCE` instead of a status nobody sees.
Reacting (`POST /v1/statuses/:id/react`) goes to the poster only, as in the WhatsApp app.

### Events

Same names over SSE and webhook: `message`, `status`, `status-deleted`, `reaction`, `message-status`
(`sent`/`delivered`/`read`/`played`), `message-deleted`, `message-edited`, `open`, `close`, `logged-out`,
`contacts-synced`, `history`. QR and pairing codes are never sent to webhooks or SSE.

A received message looks like:

```json
{ "id": "3EB0…", "chat": "256711111111@s.whatsapp.net", "chatName": "Alice Saved", "from": "256711111111@s.whatsapp.net",
  "fromName": "Alice Saved", "fromMe": false, "timestamp": 1766400000, "type": "image", "text": "look at this",
  "viewOnce": false, "media": { "mimetype": "image/jpeg", "size": 48211, "path": "256711111111@s.whatsapp.net/3EB0….jpg" } }
```

Webhook requests carry `X-Event`, `X-Event-Id`, `X-Timestamp` and `X-Signature: sha256=<HMAC-SHA256 of "<timestamp>.<body>">`
using `WEBHOOK_SECRET`; verify the signature and reject old timestamps.

## How contact names work

WhatsApp does not hand an app your address book on request – Baileys receives it through *app-state sync* right
after linking, and keeps receiving updates. This toolkit stores whatever arrives (`contacts.upsert`,
`contacts.update`, the history sync, `lid-mapping.update`), keeps a person's phone-number and `@lid` identities as
one contact, and re-requests the sync automatically after linking and once a day (`POST /v1/contacts/sync` forces it).
Display name order: **saved name → verified business name → the name they set for themselves → +number**.
Names appear a short while after the first link; `GET /v1/status` shows how many are known.

## Things to know

- **Unofficial.** Baileys speaks WhatsApp's web protocol; it is not an official API. Automating a personal number can get it
  restricted or banned, especially with bulk or unsolicited messages. Keep volume human-sized and message people who expect it.
- **View-once.** Sending works like the app. Receiving: you always get the event (`viewOnce: true`), but WhatsApp doesn't
  always deliver the media to linked devices, and the file is **not saved automatically** (`SAVE_VIEW_ONCE=false`).
  Fetch it deliberately with `POST /v1/messages/:id/download`. Respect what the sender intended.
- **Statuses.** Viewing a status tells the poster you saw it, so `AUTO_VIEW_STATUS` is off by default.
- **Storage.** `data/` holds your login keys and message history in plain files (owner-readable only). Protect it like a password.
- **Limits.** Only the last `MAX_MESSAGES_PER_CHAT` (300) messages per chat are kept; statuses are kept 24 h.
- Not live-tested against WhatsApp's servers from the build environment; see `test/` for what is covered.

## Using it as a library

```js
const config = require('./src/config'); const { WhatsApp } = require('./src/client');
const wa = new WhatsApp(config.build());
wa.on('message', (m) => console.log(m.fromName, m.text));
await wa.start();
await wa.send('256700000000', { type: 'text', text: 'hi' });
await wa.postStatus({ type: 'text', text: 'hello world' });
```

`npm test` runs the suite against a fake Baileys socket (needs `ffmpeg` for the conversion tests).
