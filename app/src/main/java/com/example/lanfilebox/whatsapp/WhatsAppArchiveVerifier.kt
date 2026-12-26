package com.example.lanfilebox.whatsapp

import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream

/**
 * Security & integrity helpers for the self-installing WhatsApp Engine Manager:
 * trusted GitHub Releases URL validation, streaming SHA-256 verification, Zip Slip-safe
 * extraction with expansion limits, and semver comparison.
 */
object WhatsAppArchiveVerifier {
  const val REPO_SLUG = "Dian-quotes-trend/Https-file-server-and-music-player"
  private const val MAX_ENTRY_COUNT = 25_000
  private const val DEFAULT_MAX_EXTRACTED_BYTES = 512L * 1024L * 1024L // 512 MB safety cap

  fun isTrustedReleaseUrl(rawUrl: String, allowLoopbackForTest: Boolean = false): Boolean {
    val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase().orEmpty()
    val host = uri.host?.lowercase().orEmpty()
    val path = uri.path.orEmpty()

    if (allowLoopbackForTest && (host == "127.0.0.1" || host == "localhost") && scheme == "http") {
      return true
    }
    if (scheme != "https") return false

    return when (host) {
      "github.com" -> path.startsWith("/$REPO_SLUG/releases/")
      "api.github.com" -> path.startsWith("/repos/$REPO_SLUG/releases/")
      "raw.githubusercontent.com" -> path.startsWith("/$REPO_SLUG/")
      "objects.githubusercontent.com",
      "release-assets.githubusercontent.com" -> path.isNotBlank() && !path.contains("..")
      else -> false
    }
  }

  fun sha256Hex(file: File): String {
    val md = MessageDigest.getInstance("SHA-256")
    val buf = ByteArray(16 * 1024)
    FileInputStream(file).use { fis ->
      while (true) {
        val n = fis.read(buf)
        if (n <= 0) break
        md.update(buf, 0, n)
      }
    }
    val digest = md.digest()
    val sb = StringBuilder(digest.size * 2)
    for (b in digest) {
      sb.append(String.format("%02x", b))
    }
    return sb.toString()
  }

  fun verifyChecksum(file: File, expectedSha256: String): Boolean {
    if (!file.exists() || !file.isFile) return false
    val expected = expectedSha256.trim().lowercase()
    if (!expected.matches(Regex("^[0-9a-f]{64}$"))) return false
    val actual = sha256Hex(file)
    return MessageDigest.isEqual(
      actual.toByteArray(Charsets.US_ASCII),
      expected.toByteArray(Charsets.US_ASCII),
    )
  }

  fun extractZipSafely(
    zipFile: File,
    destDir: File,
    maxTotalBytes: Long = DEFAULT_MAX_EXTRACTED_BYTES,
    isCancelled: () -> Boolean = { false },
  ): Result<Long> {
    if (!zipFile.exists() || !zipFile.isFile) {
      return Result.failure(IllegalStateException("Archive file is missing: ${zipFile.name}"))
    }
    if (!destDir.exists() && !destDir.mkdirs()) {
      return Result.failure(IllegalStateException("Could not create extraction directory."))
    }
    val canonicalDest = destDir.canonicalFile
    val canonicalPrefix = canonicalDest.path + File.separator
    var totalWritten = 0L
    var entryCount = 0
    val buf = ByteArray(16 * 1024)

    return try {
      ZipInputStream(BufferedInputStream(FileInputStream(zipFile))).use { zis ->
        while (true) {
          if (isCancelled()) {
            return Result.failure(InterruptedException("Extraction cancelled by user."))
          }
          val entry = zis.nextEntry ?: break
          entryCount++
          if (entryCount > MAX_ENTRY_COUNT) {
            return Result.failure(SecurityException("Archive exceeds safe entry count limit."))
          }
          val rawName = entry.name.replace('\\', '/')
          if (rawName.isEmpty() || rawName.startsWith("/") || rawName.contains("..")) {
            return Result.failure(SecurityException("Blocked unsafe archive entry path: $rawName"))
          }
          val outFile = File(canonicalDest, rawName).canonicalFile
          if (outFile.path != canonicalDest.path && !outFile.path.startsWith(canonicalPrefix)) {
            return Result.failure(SecurityException("Blocked Zip Slip path traversal: $rawName"))
          }
          if (entry.isDirectory) {
            outFile.mkdirs()
          } else {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
              while (true) {
                if (isCancelled()) {
                  return Result.failure(InterruptedException("Extraction cancelled by user."))
                }
                val n = zis.read(buf)
                if (n <= 0) break
                totalWritten += n
                if (totalWritten > maxTotalBytes) {
                  return Result.failure(SecurityException("Archive exceeds safe extracted size limit."))
                }
                fos.write(buf, 0, n)
              }
            }
          }
          zis.closeEntry()
        }
      }
      if (entryCount == 0) {
        return Result.failure(IllegalStateException("Archive is empty or corrupt."))
      }
      Result.success(totalWritten)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  fun compareVersions(current: String, candidate: String): Int {
    val a = parseVersionParts(current)
    val b = parseVersionParts(candidate)
    val maxLen = maxOf(a.size, b.size)
    for (i in 0 until maxLen) {
      val av = if (i < a.size) a[i] else 0
      val bv = if (i < b.size) b[i] else 0
      if (av != bv) return av.compareTo(bv)
    }
    return 0
  }

  private fun parseVersionParts(raw: String): List<Int> {
    val clean = raw.trim().removePrefix("v").removePrefix("V").substringBefore('-')
    if (clean.isEmpty()) return listOf(0)
    return clean.split('.').map { it.toIntOrNull() ?: 0 }
  }

  fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
      bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
      bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
      bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
      else -> "$bytes B"
    }
  }
}
