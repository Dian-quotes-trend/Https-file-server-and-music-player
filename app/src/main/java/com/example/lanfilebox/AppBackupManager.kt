package com.example.lanfilebox

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import com.example.BuildConfig
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

data class BackupOptions(
  val includeSettings: Boolean = true,
  val includeWhatsAppAuth: Boolean = true,
  val includeWhatsAppStore: Boolean = true,
)

data class BackupSummary(
  val createdAtMs: Long,
  val appVersion: String,
  val settingsGroupsRestoredOrSaved: Int,
  val authFileCount: Int,
  val storeFileCount: Int,
  val configFileCount: Int,
  val loopbackPortSaved: Int?,
  val byteSize: Long,
  val includedSettings: Boolean,
  val includedWhatsAppAuth: Boolean,
  val includedWhatsAppStore: Boolean,
)

sealed class BackupOutcome {
  data class Success(val summary: BackupSummary, val message: String) : BackupOutcome()
  data class Error(val message: String) : BackupOutcome()
}

/**
 * Password-encrypted local backup & restore for LAN FileBox settings,
 * WhatsApp multi-file auth credentials (creds.json + Signal keys), and saved
 * WhatsApp message/contact store.
 *
 * File format (LFBBK1):
 *   8 bytes magic ("LFBBK1\0\1")
 *   1 byte  formatVersion (1)
 *   1 byte  kdfId (1 = PBKDF2WithHmacSHA256, 2 = PBKDF2WithHmacSHA1)
 *   4 bytes iterations (big-endian int)
 *   16 bytes random salt
 *   12 bytes random AES-GCM IV
 *   N bytes  AES-256-GCM ciphertext (with 128-bit auth tag, header bound as AAD)
 *
 * Hardware-bound Android Keystore API keys are intentionally NOT exported;
 * a fresh loopback Bearer key is generated automatically after restore.
 */
object AppBackupManager {
  const val MIN_PASSWORD_LENGTH = 6
  const val FILE_EXTENSION = "lfbbackup"
  const val DEFAULT_MIME_TYPE = "application/octet-stream"

  private val MAGIC = byteArrayOf(
    'L'.code.toByte(),
    'F'.code.toByte(),
    'B'.code.toByte(),
    'B'.code.toByte(),
    'K'.code.toByte(),
    '1'.code.toByte(),
    0x00,
    0x01,
  )
  private const val FORMAT_VERSION: Byte = 1
  private const val KDF_PBKDF2_SHA256: Byte = 1
  private const val KDF_PBKDF2_SHA1: Byte = 2
  private const val DEFAULT_ITERATIONS = 120_000
  private const val MIN_ITERATIONS = 10_000
  private const val MAX_ITERATIONS = 1_000_000
  private const val SALT_BYTES = 16
  private const val IV_BYTES = 12
  private const val GCM_TAG_BITS = 128
  private const val AES_KEY_BITS = 256

  private const val MAX_ENCRYPTED_BYTES = 64L * 1024L * 1024L
  private const val MAX_UNCOMPRESSED_BYTES = 128L * 1024L * 1024L
  private const val MAX_ENTRY_BYTES = 32L * 1024L * 1024L
  private const val MAX_ENTRY_COUNT = 5_000

  private const val META_ENTRY = "meta.json"
  private const val PREFS_PREFIX = "prefs/"
  private const val WA_AUTH_PREFIX = "wa_auth/"
  private const val WA_STORE_PREFIX = "wa_store/"
  private const val WA_CONFIG_PREFIX = "wa_config/"
  private const val WA_PORT_KEY = "loopback_port"

  private val BACKED_UP_PREF_NAMES = listOf(
    "lan_filebox_prefs",
    "lan_filebox_phone",
    "lan_filebox_saf_drives",
  )

  fun suggestedBackupFileName(nowMs: Long = System.currentTimeMillis()): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
    return "lan-filebox-backup-$stamp.$FILE_EXTENSION"
  }

  fun exportToUri(
    context: Context,
    destUri: Uri,
    password: String,
    options: BackupOptions,
  ): BackupOutcome {
    val appCtx = context.applicationContext
    return try {
      val outStream = appCtx.contentResolver.openOutputStream(destUri, "wt")
        ?: return BackupOutcome.Error("Could not open the selected destination file.")
      outStream.use { out ->
        exportToStream(appCtx, out, password, options)
      }
    } catch (e: Exception) {
      BackupOutcome.Error(e.localizedMessage ?: "Failed to save backup file.")
    }
  }

  fun importFromUri(
    context: Context,
    srcUri: Uri,
    password: String,
    onBeforeWhatsAppRestore: () -> Unit = {},
  ): BackupOutcome {
    val appCtx = context.applicationContext
    return try {
      val inStream = appCtx.contentResolver.openInputStream(srcUri)
        ?: return BackupOutcome.Error("Could not open the selected backup file.")
      inStream.use { input ->
        importFromStream(appCtx, input, password, onBeforeWhatsAppRestore)
      }
    } catch (e: Exception) {
      BackupOutcome.Error(e.localizedMessage ?: "Failed to read backup file.")
    }
  }

  fun exportToStream(
    context: Context,
    out: OutputStream,
    password: String,
    options: BackupOptions,
  ): BackupOutcome {
    if (!options.includeSettings && !options.includeWhatsAppAuth && !options.includeWhatsAppStore) {
      return BackupOutcome.Error("Select at least one category to back up.")
    }
    if (password.length < MIN_PASSWORD_LENGTH) {
      return BackupOutcome.Error("Use a backup password of at least $MIN_PASSWORD_LENGTH characters.")
    }

    val appCtx = context.applicationContext
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(appCtx)
    val nowMs = System.currentTimeMillis()
    val zipOutBytes = ByteArrayOutputStream()

    var prefGroups = 0
    var authFiles = 0
    var storeFiles = 0
    var configFiles = 0
    var savedPort: Int? = null
    var totalPayloadBytes = 0L

    ZipOutputStream(zipOutBytes).use { zos ->
      if (options.includeSettings) {
        val prefsDir = File(appCtx.applicationInfo.dataDir, "shared_prefs")
        for (name in BACKED_UP_PREF_NAMES) {
          val xmlFile = File(prefsDir, "$name.xml")
          if (xmlFile.isFile && xmlFile.length() <= MAX_ENTRY_BYTES) {
            totalPayloadBytes += xmlFile.length()
            if (totalPayloadBytes > MAX_UNCOMPRESSED_BYTES) {
              return BackupOutcome.Error("Backup data exceeds the 128 MB safety limit.")
            }
            addFileToZip(zos, "$PREFS_PREFIX$name.xml", xmlFile)
            prefGroups++
          }
        }
        savedPort = WhatsAppKeystoreManager.getLoopbackPort(appCtx)
      }

      if (options.includeWhatsAppAuth && layout.authDir.isDirectory) {
        val added = addDirectoryToZip(zos, WA_AUTH_PREFIX, layout.authDir, totalPayloadBytes)
          ?: return BackupOutcome.Error("WhatsApp session files exceed the safety limit.")
        authFiles = added.first
        totalPayloadBytes = added.second
      }

      if (options.includeWhatsAppStore) {
        if (layout.storeDir.isDirectory) {
          val addedStore = addDirectoryToZip(zos, WA_STORE_PREFIX, layout.storeDir, totalPayloadBytes)
            ?: return BackupOutcome.Error("WhatsApp message store exceeds the safety limit.")
          storeFiles = addedStore.first
          totalPayloadBytes = addedStore.second
        }
        if (layout.configDir.isDirectory) {
          val addedCfg = addDirectoryToZip(zos, WA_CONFIG_PREFIX, layout.configDir, totalPayloadBytes)
            ?: return BackupOutcome.Error("WhatsApp config exceeds the safety limit.")
          configFiles = addedCfg.first
          totalPayloadBytes = addedCfg.second
        }
      }

      val meta = JSONObject().apply {
        put("formatVersion", FORMAT_VERSION.toInt())
        put("createdAtMs", nowMs)
        put("appVersion", BuildConfig.VERSION_NAME)
        put("includeSettings", options.includeSettings)
        put("includeWhatsAppAuth", options.includeWhatsAppAuth)
        put("includeWhatsAppStore", options.includeWhatsAppStore)
        put("settingsGroups", prefGroups)
        put("authFiles", authFiles)
        put("storeFiles", storeFiles)
        put("configFiles", configFiles)
        if (savedPort != null) {
          put(WA_PORT_KEY, savedPort)
        }
      }
      addBytesToZip(zos, META_ENTRY, meta.toString().toByteArray(StandardCharsets.UTF_8))
    }

    if (prefGroups == 0 && authFiles == 0 && storeFiles == 0 && configFiles == 0) {
      return BackupOutcome.Error("No saved settings or WhatsApp data found to back up yet.")
    }

    val plainZip = zipOutBytes.toByteArray()
    val encrypted = encryptEnvelope(plainZip, password)
    out.write(encrypted)
    out.flush()

    val summary = BackupSummary(
      createdAtMs = nowMs,
      appVersion = BuildConfig.VERSION_NAME,
      settingsGroupsRestoredOrSaved = prefGroups,
      authFileCount = authFiles,
      storeFileCount = storeFiles,
      configFileCount = configFiles,
      loopbackPortSaved = savedPort,
      byteSize = encrypted.size.toLong(),
      includedSettings = options.includeSettings,
      includedWhatsAppAuth = options.includeWhatsAppAuth,
      includedWhatsAppStore = options.includeWhatsAppStore,
    )
    return BackupOutcome.Success(
      summary = summary,
      message = buildSummaryMessage("Backup saved", summary),
    )
  }

  fun importFromStream(
    context: Context,
    input: InputStream,
    password: String,
    onBeforeWhatsAppRestore: () -> Unit = {},
  ): BackupOutcome {
    if (password.isEmpty()) {
      return BackupOutcome.Error("Enter the backup password to restore.")
    }

    val rawEncrypted = readBoundedBytes(input, MAX_ENCRYPTED_BYTES)
      ?: return BackupOutcome.Error("Backup file exceeds the 64 MB safety limit.")
    if (rawEncrypted.size < MAGIC.size + 2 + 4 + SALT_BYTES + IV_BYTES + 16) {
      return BackupOutcome.Error("This file is not a valid LAN FileBox backup.")
    }

    val plainZip = try {
      decryptEnvelope(rawEncrypted, password)
    } catch (_: AEADBadTagException) {
      return BackupOutcome.Error("Wrong password or the backup file was modified/corrupted.")
    } catch (e: IllegalArgumentException) {
      return BackupOutcome.Error(e.message ?: "Invalid backup file format.")
    } catch (_: GeneralSecurityException) {
      return BackupOutcome.Error("Could not decrypt backup with this password.")
    }

    val appCtx = context.applicationContext
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(appCtx)
    val stagingRoot = File(layout.installationDir, "restore_staging_${System.currentTimeMillis()}")
    val stagedPrefs = mutableMapOf<String, ByteArray>()
    var metaJson: JSONObject? = null
    var entryCount = 0
    var totalUncompressed = 0L

    try {
      val stagedAuth = File(stagingRoot, "auth")
      val stagedStore = File(stagingRoot, "store")
      val stagedConfig = File(stagingRoot, "config")
      var authCount = 0
      var storeCount = 0
      var configCount = 0

      ZipInputStream(ByteArrayInputStream(plainZip)).use { zis ->
        while (true) {
          val entry = zis.nextEntry ?: break
          entryCount++
          if (entryCount > MAX_ENTRY_COUNT) {
            return BackupOutcome.Error("Backup contains too many files and was rejected.")
          }
          if (entry.isDirectory) {
            zis.closeEntry()
            continue
          }
          val safeName = sanitizeEntryName(entry.name)
            ?: return BackupOutcome.Error("Backup contains an unsafe file path and was rejected.")

          val bytes = readBoundedBytes(zis, MAX_ENTRY_BYTES)
            ?: return BackupOutcome.Error("A file inside the backup exceeds the size limit.")
          totalUncompressed += bytes.size
          if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
            return BackupOutcome.Error("Extracted backup exceeds the 128 MB safety limit.")
          }

          when {
            safeName == META_ENTRY -> {
              metaJson = JSONObject(String(bytes, StandardCharsets.UTF_8))
            }
            safeName.startsWith(PREFS_PREFIX) -> {
              val fileName = safeName.removePrefix(PREFS_PREFIX)
              val prefName = fileName.removeSuffix(".xml")
              if (fileName.endsWith(".xml") && prefName in BACKED_UP_PREF_NAMES) {
                stagedPrefs[prefName] = bytes
              }
            }
            safeName.startsWith(WA_AUTH_PREFIX) -> {
              val rel = safeName.removePrefix(WA_AUTH_PREFIX)
              writeConfinedFile(stagedAuth, rel, bytes)
                ?: return BackupOutcome.Error("Unsafe WhatsApp auth path in backup.")
              authCount++
            }
            safeName.startsWith(WA_STORE_PREFIX) -> {
              val rel = safeName.removePrefix(WA_STORE_PREFIX)
              writeConfinedFile(stagedStore, rel, bytes)
                ?: return BackupOutcome.Error("Unsafe WhatsApp store path in backup.")
              storeCount++
            }
            safeName.startsWith(WA_CONFIG_PREFIX) -> {
              val rel = safeName.removePrefix(WA_CONFIG_PREFIX)
              writeConfinedFile(stagedConfig, rel, bytes)
                ?: return BackupOutcome.Error("Unsafe WhatsApp config path in backup.")
              configCount++
            }
          }
          zis.closeEntry()
        }
      }

      val meta = metaJson ?: return BackupOutcome.Error("Backup metadata is missing or invalid.")
      var prefGroupsRestored = 0
      for ((prefName, xmlBytes) in stagedPrefs) {
        val prefs = appCtx.getSharedPreferences(prefName, Context.MODE_PRIVATE)
        if (applySharedPrefsXml(prefs, xmlBytes)) {
          prefGroupsRestored++
        }
      }
      val restoredPort =
        if (meta.has(WA_PORT_KEY)) {
          meta.optInt(WA_PORT_KEY, WhatsAppKeystoreManager.DEFAULT_PORT).also { port ->
            WhatsAppKeystoreManager.setLoopbackPort(appCtx, port)
          }
        } else {
          null
        }

      if (authCount > 0 || storeCount > 0 || configCount > 0) {
        runCatching { onBeforeWhatsAppRestore() }
        if (authCount > 0) {
          replaceDirectoryContents(stagedAuth, layout.authDir)
          // Ensure a fresh Android Keystore API key is provisioned on next engine start.
          WhatsAppKeystoreManager.rotateApiKey(appCtx)
        }
        if (storeCount > 0) {
          replaceDirectoryContents(stagedStore, layout.storeDir)
        }
        if (configCount > 0) {
          replaceDirectoryContents(stagedConfig, layout.configDir)
        }
      }

      val summary = BackupSummary(
        createdAtMs = meta.optLong("createdAtMs", 0L),
        appVersion = meta.optString("appVersion", "unknown"),
        settingsGroupsRestoredOrSaved = prefGroupsRestored,
        authFileCount = authCount,
        storeFileCount = storeCount,
        configFileCount = configCount,
        loopbackPortSaved = restoredPort,
        byteSize = rawEncrypted.size.toLong(),
        includedSettings = meta.optBoolean("includeSettings", prefGroupsRestored > 0),
        includedWhatsAppAuth = meta.optBoolean("includeWhatsAppAuth", authCount > 0),
        includedWhatsAppStore = meta.optBoolean("includeWhatsAppStore", storeCount > 0),
      )
      return BackupOutcome.Success(
        summary = summary,
        message = buildSummaryMessage("Backup restored", summary) +
          if (authCount > 0) " Restart WhatsApp to reconnect." else "",
      )
    } catch (e: Exception) {
      return BackupOutcome.Error(e.localizedMessage ?: "Failed to restore backup contents.")
    } finally {
      stagingRoot.deleteRecursively()
    }
  }

  private fun encryptEnvelope(plainBytes: ByteArray, password: String): ByteArray {
    val random = SecureRandom()
    val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
    val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
    val kdfId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) KDF_PBKDF2_SHA256 else KDF_PBKDF2_SHA1
    val key = deriveKey(password, salt, DEFAULT_ITERATIONS, kdfId)

    val headerOut = ByteArrayOutputStream()
    DataOutputStream(headerOut).use { dos ->
      dos.write(MAGIC)
      dos.writeByte(FORMAT_VERSION.toInt())
      dos.writeByte(kdfId.toInt())
      dos.writeInt(DEFAULT_ITERATIONS)
      dos.write(salt)
      dos.write(iv)
    }
    val header = headerOut.toByteArray()

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    cipher.updateAAD(header)
    val ciphertext = cipher.doFinal(plainBytes)

    return ByteArrayOutputStream(header.size + ciphertext.size).apply {
      write(header)
      write(ciphertext)
    }.toByteArray()
  }

  private fun decryptEnvelope(envelope: ByteArray, password: String): ByteArray {
    val headerSize = MAGIC.size + 1 + 1 + 4 + SALT_BYTES + IV_BYTES
    val dis = DataInputStream(ByteArrayInputStream(envelope))
    val magic = ByteArray(MAGIC.size)
    dis.readFully(magic)
    if (!magic.contentEquals(MAGIC)) {
      throw IllegalArgumentException("This file is not a LAN FileBox backup.")
    }
    val version = dis.readByte()
    if (version != FORMAT_VERSION) {
      throw IllegalArgumentException("Unsupported backup version ($version).")
    }
    val kdfId = dis.readByte()
    if (kdfId != KDF_PBKDF2_SHA256 && kdfId != KDF_PBKDF2_SHA1) {
      throw IllegalArgumentException("Unsupported backup encryption scheme.")
    }
    val iterations = dis.readInt()
    if (iterations !in MIN_ITERATIONS..MAX_ITERATIONS) {
      throw IllegalArgumentException("Invalid backup key derivation settings.")
    }
    val salt = ByteArray(SALT_BYTES).also { dis.readFully(it) }
    val iv = ByteArray(IV_BYTES).also { dis.readFully(it) }

    val header = envelope.copyOfRange(0, headerSize)
    val ciphertext = envelope.copyOfRange(headerSize, envelope.size)
    val key = deriveKey(password, salt, iterations, kdfId)

    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    cipher.updateAAD(header)
    return cipher.doFinal(ciphertext)
  }

  private fun deriveKey(password: String, salt: ByteArray, iterations: Int, kdfId: Byte): SecretKeySpec {
    val chars = password.toCharArray()
    try {
      val algorithm = if (kdfId == KDF_PBKDF2_SHA256) "PBKDF2WithHmacSHA256" else "PBKDF2WithHmacSHA1"
      val factory = SecretKeyFactory.getInstance(algorithm)
      val spec = PBEKeySpec(chars, salt, iterations, AES_KEY_BITS)
      val encoded = factory.generateSecret(spec).encoded
      spec.clearPassword()
      return SecretKeySpec(encoded, "AES")
    } finally {
      chars.fill('\u0000')
    }
  }

  private fun addDirectoryToZip(
    zos: ZipOutputStream,
    zipPrefix: String,
    baseDir: File,
    startingBytes: Long,
  ): Pair<Int, Long>? {
    var count = 0
    var bytes = startingBytes
    val baseCanonical = baseDir.canonicalFile
    val files = baseDir.walkTopDown().filter { it.isFile }.toList()
    for (file in files) {
      if (count >= MAX_ENTRY_COUNT) return null
      if (file.length() > MAX_ENTRY_BYTES) return null
      bytes += file.length()
      if (bytes > MAX_UNCOMPRESSED_BYTES) return null
      val rel = file.canonicalFile.relativeTo(baseCanonical).path.replace(File.separatorChar, '/')
      val safeRel = sanitizeEntryName(rel) ?: continue
      addFileToZip(zos, "$zipPrefix$safeRel", file)
      count++
    }
    return count to bytes
  }

  private fun addFileToZip(zos: ZipOutputStream, entryName: String, file: File) {
    zos.putNextEntry(ZipEntry(entryName))
    file.inputStream().use { it.copyTo(zos) }
    zos.closeEntry()
  }

  private fun addBytesToZip(zos: ZipOutputStream, entryName: String, bytes: ByteArray) {
    zos.putNextEntry(ZipEntry(entryName))
    zos.write(bytes)
    zos.closeEntry()
  }

  private fun sanitizeEntryName(raw: String): String? {
    val normalized = raw.replace('\\', '/')
    if (normalized.isBlank() || normalized.startsWith("/") || normalized.contains('\u0000')) return null
    val segments = normalized.split('/')
    if (segments.any { it == ".." || it == "." || it.isEmpty() }) return null
    return segments.joinToString("/")
  }

  private fun writeConfinedFile(baseDir: File, relPath: String, bytes: ByteArray): File? {
    val baseCanonical = baseDir.canonicalFile
    val target = File(baseCanonical, relPath).canonicalFile
    val basePrefix = baseCanonical.path + File.separator
    if (!target.path.startsWith(basePrefix)) return null
    target.parentFile?.mkdirs()
    target.writeBytes(bytes)
    return target
  }

  private fun replaceDirectoryContents(srcDir: File, dstDir: File) {
    if (!srcDir.isDirectory) return
    val backupOld = File(dstDir.parentFile, "${dstDir.name}.pre_restore")
    backupOld.deleteRecursively()
    if (dstDir.exists()) {
      dstDir.renameTo(backupOld)
    }
    try {
      dstDir.mkdirs()
      srcDir.copyRecursively(dstDir, overwrite = true)
      backupOld.deleteRecursively()
    } catch (e: Exception) {
      dstDir.deleteRecursively()
      if (backupOld.exists()) {
        backupOld.renameTo(dstDir)
      }
      throw e
    }
  }

  private fun readBoundedBytes(input: InputStream, maxBytes: Long): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    var total = 0L
    while (true) {
      val n = input.read(buf)
      if (n < 0) break
      total += n
      if (total > maxBytes) return null
      out.write(buf, 0, n)
    }
    return out.toByteArray()
  }

  private fun applySharedPrefsXml(prefs: SharedPreferences, xmlBytes: ByteArray): Boolean {
    val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
    val parser = factory.newPullParser()
    parser.setInput(ByteArrayInputStream(xmlBytes), StandardCharsets.UTF_8.name())

    val editor = prefs.edit().clear()
    var currentSetName: String? = null
    var currentSet: MutableSet<String>? = null
    var currentStringName: String? = null
    var currentStringBuf: StringBuilder? = null
    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      when (event) {
        XmlPullParser.START_TAG -> {
          val tag = parser.name
          val name = parser.getAttributeValue(null, "name")
          when (tag) {
            "boolean" -> if (name != null) {
              editor.putBoolean(name, parser.getAttributeValue(null, "value").toBoolean())
            }
            "int" -> if (name != null) {
              parser.getAttributeValue(null, "value")?.toIntOrNull()?.let { editor.putInt(name, it) }
            }
            "long" -> if (name != null) {
              parser.getAttributeValue(null, "value")?.toLongOrNull()?.let { editor.putLong(name, it) }
            }
            "float" -> if (name != null) {
              parser.getAttributeValue(null, "value")?.toFloatOrNull()?.let { editor.putFloat(name, it) }
            }
            "string" -> {
              if (currentSet != null) {
                currentStringBuf = StringBuilder()
              } else if (name != null) {
                currentStringName = name
                currentStringBuf = StringBuilder()
              }
            }
            "set" -> if (name != null) {
              currentSetName = name
              currentSet = mutableSetOf()
            }
          }
        }
        XmlPullParser.TEXT -> {
          currentStringBuf?.append(parser.text.orEmpty())
        }
        XmlPullParser.END_TAG -> {
          when (parser.name) {
            "string" -> {
              if (currentSet != null) {
                currentSet.add(currentStringBuf?.toString().orEmpty())
                currentStringBuf = null
              } else {
                val n = currentStringName
                if (n != null) {
                  editor.putString(n, currentStringBuf?.toString().orEmpty())
                }
                currentStringName = null
                currentStringBuf = null
              }
            }
            "set" -> {
              val n = currentSetName
              val s = currentSet
              if (n != null && s != null) {
                editor.putStringSet(n, s)
              }
              currentSetName = null
              currentSet = null
            }
          }
        }
      }
      event = parser.next()
    }
    return editor.commit()
  }

  private fun buildSummaryMessage(prefix: String, s: BackupSummary): String {
    val parts = mutableListOf<String>()
    if (s.settingsGroupsRestoredOrSaved > 0) parts.add("${s.settingsGroupsRestoredOrSaved} settings group(s)")
    if (s.authFileCount > 0) parts.add("${s.authFileCount} WhatsApp session file(s)")
    if (s.storeFileCount > 0) parts.add("${s.storeFileCount} saved chat/contact file(s)")
    val sizeKb = (s.byteSize / 1024L).coerceAtLeast(1L)
    val detail = if (parts.isEmpty()) "0 items" else parts.joinToString(", ")
    return "$prefix: $detail ($sizeKb KB)."
  }
}
