package com.example.lanfilebox

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale

data class ShareLinkEntry(
  val token: String,
  val driveId: String,
  val relPath: String,
  val isDirectory: Boolean,
  val label: String,
  val createdAtMs: Long,
  val expiresAtMs: Long,
  val maxUses: Int,
  val useCount: Int,
) {
  fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
    return expiresAtMs > 0L && nowMs > expiresAtMs
  }

  fun isExhausted(): Boolean {
    return maxUses > 0 && useCount >= maxUses
  }

  fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean {
    return !isExpired(nowMs) && !isExhausted()
  }
}

object ShareAccessManager {
  private const val PREFS_NAME = "lan_filebox_share_links"
  private const val KEY_SHARES_JSON = "shares_json"
  private const val MAX_STORED_SHARES = 100
  private val lock = Any()
  private val secureRandom = SecureRandom()

  fun generateToken(): String {
    val bytes = ByteArray(24)
    secureRandom.nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
  }

  fun listShares(context: Context): List<ShareLinkEntry> {
    synchronized(lock) {
      return readSharesLocked(context)
    }
  }

  fun createShare(
    context: Context,
    driveId: String,
    relPath: String,
    isDirectory: Boolean,
    label: String = "",
    expiresInMinutes: Int = 60,
    maxUses: Int = 0,
    nowMs: Long = System.currentTimeMillis(),
  ): ShareLinkEntry {
    synchronized(lock) {
      val cleanDrive = driveId.trim().ifBlank { "internal" }
      val cleanRel = normalizeRelPath(relPath)
      val cleanLabel = label.trim().ifBlank {
        if (cleanRel == "/") "Drive Root" else cleanRel.substringAfterLast('/').ifBlank { cleanRel }
      }
      val expiresAt =
        if (expiresInMinutes > 0) nowMs + expiresInMinutes.toLong() * 60_000L else 0L
      val entry = ShareLinkEntry(
        token = generateToken(),
        driveId = cleanDrive,
        relPath = cleanRel,
        isDirectory = isDirectory,
        label = cleanLabel.take(80),
        createdAtMs = nowMs,
        expiresAtMs = expiresAt,
        maxUses = maxUses.coerceAtLeast(0),
        useCount = 0,
      )
      val current = readSharesLocked(context)
        .filter { it.isActive(nowMs) || (nowMs - it.createdAtMs) < 7L * 24L * 3_600_000L }
        .toMutableList()
      current.add(0, entry)
      persistSharesLocked(context, current.take(MAX_STORED_SHARES))
      return entry
    }
  }

  fun revokeShare(context: Context, token: String): Boolean {
    synchronized(lock) {
      val current = readSharesLocked(context)
      val updated = current.filterNot { it.token == token.trim() }
      if (updated.size == current.size) return false
      persistSharesLocked(context, updated)
      return true
    }
  }

  fun clearInactiveShares(context: Context, nowMs: Long = System.currentTimeMillis()): Int {
    synchronized(lock) {
      val current = readSharesLocked(context)
      val active = current.filter { it.isActive(nowMs) }
      persistSharesLocked(context, active)
      return current.size - active.size
    }
  }

  fun resolveActiveShare(
    context: Context,
    token: String,
    nowMs: Long = System.currentTimeMillis(),
  ): ShareLinkEntry? {
    val clean = token.trim()
    if (clean.isEmpty()) return null
    synchronized(lock) {
      val entry = readSharesLocked(context).firstOrNull { it.token == clean } ?: return null
      return if (entry.isActive(nowMs)) entry else null
    }
  }

  fun consumeShareUse(
    context: Context,
    token: String,
    nowMs: Long = System.currentTimeMillis(),
  ): ShareLinkEntry? {
    val clean = token.trim()
    if (clean.isEmpty()) return null
    synchronized(lock) {
      val list = readSharesLocked(context).toMutableList()
      val idx = list.indexOfFirst { it.token == clean }
      if (idx < 0) return null
      val existing = list[idx]
      if (!existing.isActive(nowMs)) return null
      val updated = existing.copy(useCount = existing.useCount + 1)
      list[idx] = updated
      persistSharesLocked(context, list)
      return updated
    }
  }

  /**
   * Resolves a share link target safely inside [rootDir].
   * - Rejects path traversal (`..`, `\`, `\u0000`) and symlink escapes outside the share root.
   * - When the share points to a single file, [subPath] is ignored so callers cannot pivot to siblings.
   */
  fun resolveSafeShareTarget(
    share: ShareLinkEntry,
    rootDir: File,
    subPath: String = "/",
  ): File? {
    val canonRoot = runCatching { rootDir.canonicalFile }.getOrNull() ?: return null
    val base = resolveContainedFile(canonRoot, share.relPath) ?: return null
    if (!base.exists()) return null
    if (!share.isDirectory) {
      return if (base.isFile) base else null
    }
    if (!base.isDirectory) return null
    val target = resolveContainedFile(base, subPath) ?: return null
    val canonTarget = runCatching { target.canonicalFile }.getOrNull() ?: return null
    val canonBase = runCatching { base.canonicalFile }.getOrNull() ?: return null
    val insideShare =
      canonTarget.path == canonBase.path ||
        canonTarget.path.startsWith(canonBase.path + File.separator)
    val insideDrive =
      canonTarget.path == canonRoot.path ||
        canonTarget.path.startsWith(canonRoot.path + File.separator)
    return if (insideShare && insideDrive && canonTarget.exists()) canonTarget else null
  }

  fun resolveSafeShareRelForSaf(share: ShareLinkEntry, subPath: String = "/"): String? {
    val base = normalizeRelPath(share.relPath)
    if (!share.isDirectory) {
      return base
    }
    val cleanSub = sanitizeSubPath(subPath) ?: return null
    return when {
      cleanSub == "/" -> base
      base == "/" -> cleanSub
      else -> base.trimEnd('/') + cleanSub
    }
  }

  fun toJsonArray(shares: List<ShareLinkEntry>, baseUrl: String = "", nowMs: Long = System.currentTimeMillis()): JSONArray {
    val arr = JSONArray()
    val cleanBase = baseUrl.trimEnd('/')
    for (s in shares) {
      val shareUrl = if (cleanBase.isNotEmpty()) "$cleanBase/s/${s.token}" else "/s/${s.token}"
      arr.put(
        JSONObject()
          .put("token", s.token)
          .put("driveId", s.driveId)
          .put("relPath", s.relPath)
          .put("isDirectory", s.isDirectory)
          .put("label", s.label)
          .put("createdAtMs", s.createdAtMs)
          .put("expiresAtMs", s.expiresAtMs)
          .put("maxUses", s.maxUses)
          .put("useCount", s.useCount)
          .put("active", s.isActive(nowMs))
          .put("expired", s.isExpired(nowMs))
          .put("exhausted", s.isExhausted())
          .put("shareUrl", shareUrl),
      )
    }
    return arr
  }

  fun buildShareLandingHtml(
    share: ShareLinkEntry,
    subPath: String,
    targetName: String,
    isTargetDir: Boolean,
    fileSizeBytes: Long,
    children: List<Pair<String, Triple<Boolean, Long, String>>> = emptyList(),
    accentHex: String? = AccentColorBus.accentHex.value,
  ): String {
    val accentStyle = AccentColorEngine.buildWebUiAccentStyleBlock(accentHex)
    val tokenEsc = escapeHtml(share.token)
    val subNorm = sanitizeSubPath(subPath) ?: "/"
    val subEnc = URLEncoder.encode(subNorm, "UTF-8")
    val expiryText =
      if (share.expiresAtMs <= 0L) {
        "No expiry"
      } else {
        val remMin = ((share.expiresAtMs - System.currentTimeMillis()) / 60_000L).coerceAtLeast(0L)
        if (remMin >= 60) "${remMin / 60}h ${remMin % 60}m left" else "${remMin}m left"
      }
    val usesText =
      if (share.maxUses <= 0) "${share.useCount} uses"
      else "${share.useCount}/${share.maxUses} uses"

    val bodyHtml =
      if (isTargetDir) {
        val rowsSb = StringBuilder()
        if (subNorm != "/") {
          val parentSub = subNorm.substringBeforeLast('/').ifBlank { "/" }
          val parentEnc = URLEncoder.encode(parentSub, "UTF-8")
          rowsSb.append(
            "<tr><td><a class='item-link' href='/s/$tokenEsc?sub=$parentEnc'>&#128193; .. (Parent folder)</a></td><td>Folder</td><td><a class='btn' href='/s/$tokenEsc?sub=$parentEnc'>Open</a></td></tr>",
          )
        }
        if (children.isEmpty()) {
          rowsSb.append("<tr><td colspan='3' class='muted'>Folder is empty.</td></tr>")
        } else {
          for ((name, meta) in children) {
            val (childDir, childSize, childSub) = meta
            val childEnc = URLEncoder.encode(childSub, "UTF-8")
            val icon = if (childDir) "&#128193;" else "&#128196;"
            val sizeLabel = if (childDir) "Folder" else formatBytes(childSize)
            val actionHtml =
              if (childDir) {
                "<a class='btn' href='/s/$tokenEsc?sub=$childEnc'>Open</a>"
              } else {
                "<a class='btn' href='/s/$tokenEsc/download?sub=$childEnc'>Download</a>"
              }
            val openHref = if (childDir) "/s/$tokenEsc?sub=$childEnc" else "/s/$tokenEsc/stream?sub=$childEnc"
            rowsSb.append(
              "<tr><td><a class='item-link' href='$openHref'>$icon ${escapeHtml(name)}</a></td><td>$sizeLabel</td><td>$actionHtml</td></tr>",
            )
          }
        }
        """
        <div class='meta-row'>Shared Folder: <strong>${escapeHtml(subNorm)}</strong></div>
        <div class='actions'>
          <a class='btn btn-primary' href='/s/$tokenEsc/zip?sub=$subEnc'>Download Folder ZIP</a>
        </div>
        <table class='tbl'>
          <thead><tr><th>Name</th><th>Size</th><th>Action</th></tr></thead>
          <tbody>$rowsSb</tbody>
        </table>
        """.trimIndent()
      } else {
        val ext = targetName.substringAfterLast('.', "").lowercase(Locale.US)
        val previewHtml =
          when {
            ext in setOf("jpg", "jpeg", "png", "gif", "webp", "bmp") ->
              "<div class='preview-box'><img class='preview-img' src='/s/$tokenEsc/stream?sub=$subEnc' alt='${escapeHtml(targetName)}'></div>"
            ext in setOf("mp4", "m4v", "mov", "webm") ->
              "<div class='preview-box'><video class='preview-video' controls playsinline src='/s/$tokenEsc/stream?sub=$subEnc'></video></div>"
            ext in setOf("mp3", "m4a", "aac", "wav", "ogg", "flac") ->
              "<div class='preview-box'><audio style='width:100%;' controls src='/s/$tokenEsc/stream?sub=$subEnc'></audio></div>"
            else -> ""
          }
        """
        <div class='meta-row'>File size: <strong>${formatBytes(fileSizeBytes)}</strong></div>
        $previewHtml
        <div class='actions'>
          <a class='btn btn-primary' href='/s/$tokenEsc/download?sub=$subEnc'>Download File</a>
          <a class='btn' href='/s/$tokenEsc/stream?sub=$subEnc' target='_blank'>Open Raw</a>
        </div>
        """.trimIndent()
      }

    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Shared: ${escapeHtml(share.label)} - LAN FileBox</title>
<style>
  * { box-sizing: border-box; }
  body { margin: 0; padding: 16px; background: #0b1120; color: #f1f5f9; font-family: -apple-system, Helvetica, Arial, sans-serif; font-size: 14px; }
  .wrap { max-width: 780px; margin: 16px auto; background: #111c2e; border: 1px solid #2b3b52; border-radius: 16px; padding: 18px; }
  .badge { display: inline-block; padding: 3px 9px; border-radius: 99px; font-size: 11px; font-weight: bold; background: #172a45; color: #38bdf8; border: 1px solid #294c7a; }
  h1 { margin: 10px 0 4px 0; font-size: 20px; color: #f8fafc; word-break: break-word; }
  .sub { font-size: 12px; color: #94a3b8; margin-bottom: 14px; }
  .meta-row { font-size: 13px; color: #cbd5e1; margin-bottom: 12px; }
  .actions { margin: 12px 0 16px 0; }
  .btn { display: inline-block; padding: 9px 14px; border-radius: 10px; background: #1e293b; border: 1px solid #334155; color: #f8fafc; text-decoration: none; font-size: 13px; font-weight: bold; margin-right: 8px; }
  .btn-primary { background: #0284c7; border-color: #38bdf8; color: #ffffff; }
  .tbl { width: 100%; border-collapse: collapse; margin-top: 8px; }
  .tbl th, .tbl td { text-align: left; padding: 10px 8px; border-bottom: 1px solid #1e293b; }
  .tbl th { font-size: 12px; color: #94a3b8; }
  .item-link { color: #e2e8f0; text-decoration: none; font-weight: bold; }
  .muted { color: #94a3b8; text-align: center; padding: 20px; }
  .preview-box { margin: 12px 0; background: #070c16; border: 1px solid #1e293b; border-radius: 12px; padding: 10px; text-align: center; }
  .preview-img { max-width: 100%; max-height: 440px; border-radius: 8px; }
  .preview-video { width: 100%; max-height: 460px; border-radius: 8px; }
</style>
$accentStyle
</head>
<body>
  <div class="wrap">
    <span class="badge">Guest Read-Only Share &bull; ${escapeHtml(expiryText)} &bull; ${escapeHtml(usesText)}</span>
    <h1>${escapeHtml(share.label)}</h1>
    <div class="sub">Scoped access via LAN FileBox. Only this shared item is accessible.</div>
    $bodyHtml
  </div>
</body>
</html>""".trimIndent()
  }

  fun buildShareErrorHtml(title: String, detail: String): String {
    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>${escapeHtml(title)} - LAN FileBox</title>
<style>
  body { margin: 0; padding: 24px; background: #0b1120; color: #f1f5f9; font-family: -apple-system, Helvetica, Arial, sans-serif; text-align: center; }
  .card { max-width: 440px; margin: 48px auto; background: #111c2e; border: 1px solid #4c1d2e; border-radius: 16px; padding: 24px; }
  h1 { margin: 0 0 8px 0; font-size: 20px; color: #fda4af; }
  p { margin: 0; font-size: 13px; color: #cbd5e1; }
</style>
</head>
<body>
  <div class="card">
    <h1>${escapeHtml(title)}</h1>
    <p>${escapeHtml(detail)}</p>
  </div>
</body>
</html>""".trimIndent()
  }

  private fun readSharesLocked(context: Context): List<ShareLinkEntry> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .getString(KEY_SHARES_JSON, null) ?: return emptyList()
    return runCatching {
      val arr = JSONArray(raw)
      buildList {
        for (i in 0 until arr.length()) {
          val o = arr.optJSONObject(i) ?: continue
          val tok = o.optString("token").trim()
          if (tok.isEmpty()) continue
          add(
            ShareLinkEntry(
              token = tok,
              driveId = o.optString("driveId", "internal").ifBlank { "internal" },
              relPath = normalizeRelPath(o.optString("relPath", "/")),
              isDirectory = o.optBoolean("isDirectory", false),
              label = o.optString("label").ifBlank { "Shared Item" },
              createdAtMs = o.optLong("createdAtMs", 0L),
              expiresAtMs = o.optLong("expiresAtMs", 0L),
              maxUses = o.optInt("maxUses", 0),
              useCount = o.optInt("useCount", 0),
            ),
          )
        }
      }
    }.getOrDefault(emptyList())
  }

  private fun persistSharesLocked(context: Context, list: List<ShareLinkEntry>) {
    val arr = JSONArray()
    for (s in list) {
      arr.put(
        JSONObject()
          .put("token", s.token)
          .put("driveId", s.driveId)
          .put("relPath", s.relPath)
          .put("isDirectory", s.isDirectory)
          .put("label", s.label)
          .put("createdAtMs", s.createdAtMs)
          .put("expiresAtMs", s.expiresAtMs)
          .put("maxUses", s.maxUses)
          .put("useCount", s.useCount),
      )
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_SHARES_JSON, arr.toString())
      .apply()
  }

  private fun sanitizeSubPath(raw: String): String? {
    val cleaned = raw.trim().replace('\\', '/')
    if (cleaned.contains('\u0000')) return null
    if (cleaned.isEmpty() || cleaned == "/") return "/"
    val segs = ArrayList<String>()
    for (part in cleaned.split('/')) {
      val s = part.trim()
      if (s.isEmpty() || s == ".") continue
      if (s == "..") return null
      segs.add(s)
    }
    return if (segs.isEmpty()) "/" else "/" + segs.joinToString("/")
  }

  private fun resolveContainedFile(baseDir: File, relPath: String): File? {
    val cleanSub = sanitizeSubPath(relPath) ?: return null
    val canonBase = runCatching { baseDir.canonicalFile }.getOrNull() ?: return null
    val target =
      if (cleanSub == "/") canonBase
      else File(canonBase, cleanSub.removePrefix("/"))
    val canonTarget = runCatching { target.canonicalFile }.getOrNull() ?: return null
    val inside =
      canonTarget.path == canonBase.path ||
        canonTarget.path.startsWith(canonBase.path + File.separator)
    return if (inside) canonTarget else null
  }

  private fun normalizeRelPath(raw: String): String {
    return sanitizeSubPath(raw) ?: "/"
  }

  private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
  }

  private fun escapeHtml(value: String): String {
    return value
      .replace("&", "&amp;")
      .replace("<", "&lt;")
      .replace(">", "&gt;")
      .replace("\"", "&quot;")
      .replace("'", "&#39;")
  }
}
