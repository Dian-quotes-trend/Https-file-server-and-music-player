package com.example.lanfilebox.whatsapp

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class WhatsAppStorageLayout(
  val rootDir: File,
  val engineDir: File,
  val runtimeDir: File,
  val authDir: File,
  val storeDir: File,
  val mediaDir: File,
  val uploadsDir: File,
  val logsDir: File,
  val configDir: File,
  val installationDir: File,
  val stagingDir: File,
  val backupDir: File,
  val verifiedCacheDir: File,
)

/**
 * Protects the local wa-toolkit Bearer API key with Android Keystore (AES-256-GCM)
 * and provisions the app-private whatsapp/ directory tree (strictly outside shared storage
 * and excluded from Android Auto Backup & the LAN HTTP file server).
 */
object WhatsAppKeystoreManager {
  private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
  private const val KEY_ALIAS = "lan_filebox_wa_api_key_v1"
  private const val PREFS_NAME = "lan_filebox_wa_prefs"
  private const val KEY_CIPHERTEXT = "api_key_ciphertext_b64"
  private const val KEY_IV = "api_key_iv_b64"
  private const val KEY_FALLBACK_RAW = "api_key_raw_jvm_only"
  private const val KEY_PORT = "loopback_port"
  private const val GCM_TAG_BITS = 128

  const val DEFAULT_PORT = 38411
  const val LOOPBACK_HOST = "127.0.0.1"

  @Volatile internal var testApiKeyOverride: String? = null
  @Volatile internal var testPortOverride: Int? = null

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  fun ensureStorageLayout(context: Context): WhatsAppStorageLayout {
    val base = File(context.applicationContext.filesDir, "whatsapp")
    val installDir = File(base, "installation")
    val layout =
      WhatsAppStorageLayout(
        rootDir = base,
        engineDir = File(base, "engine"),
        runtimeDir = File(base, "runtime"),
        authDir = File(base, "auth"),
        storeDir = File(base, "store"),
        mediaDir = File(base, "media"),
        uploadsDir = File(base, "uploads"),
        logsDir = File(base, "logs"),
        configDir = File(base, "config"),
        installationDir = installDir,
        stagingDir = File(installDir, "staging"),
        backupDir = File(installDir, "backup"),
        verifiedCacheDir = File(installDir, "verified"),
      )
    listOf(
      layout.rootDir,
      layout.engineDir,
      layout.runtimeDir,
      layout.authDir,
      layout.storeDir,
      layout.mediaDir,
      layout.uploadsDir,
      layout.logsDir,
      layout.configDir,
      layout.installationDir,
      layout.stagingDir,
      layout.backupDir,
      layout.verifiedCacheDir,
    ).forEach { dir ->
      if (!dir.exists()) {
        dir.mkdirs()
      }
    }
    return layout
  }

  fun getLoopbackPort(context: Context): Int {
    testPortOverride?.let { return it }
    val saved = prefs(context).getInt(KEY_PORT, DEFAULT_PORT)
    return if (saved in 1024..65535) saved else DEFAULT_PORT
  }

  fun setLoopbackPort(context: Context, port: Int): Boolean {
    if (port !in 1024..65535) return false
    prefs(context).edit().putInt(KEY_PORT, port).apply()
    return true
  }

  fun baseUrl(context: Context): String = "http://$LOOPBACK_HOST:${getLoopbackPort(context)}"

  fun getOrCreateApiKey(context: Context): String {
    testApiKeyOverride?.let { return it }
    val p = prefs(context)
    val ctB64 = p.getString(KEY_CIPHERTEXT, null)
    val ivB64 = p.getString(KEY_IV, null)
    if (!ctB64.isNullOrBlank() && !ivB64.isNullOrBlank()) {
      val decrypted =
        runCatching { decryptWithKeystore(ctB64, ivB64) }.getOrNull()
      if (!decrypted.isNullOrBlank()) return decrypted
    }

    val generated = generateRandomHexKey()
    val storedInKeystore =
      runCatching {
        val (ct, iv) = encryptWithKeystore(generated)
        p.edit()
          .putString(KEY_CIPHERTEXT, ct)
          .putString(KEY_IV, iv)
          .remove(KEY_FALLBACK_RAW)
          .apply()
        true
      }.getOrDefault(false)

    if (!storedInKeystore) {
      // Only reachable in non-AndroidKeyStore JVM unit test environments.
      val existing = p.getString(KEY_FALLBACK_RAW, null)
      if (!existing.isNullOrBlank()) return existing
      p.edit().putString(KEY_FALLBACK_RAW, generated).apply()
    }
    return generated
  }

  fun rotateApiKey(context: Context): String {
    val p = prefs(context)
    p.edit()
      .remove(KEY_CIPHERTEXT)
      .remove(KEY_IV)
      .remove(KEY_FALLBACK_RAW)
      .apply()
    testApiKeyOverride = null
    return getOrCreateApiKey(context)
  }

  private fun generateRandomHexKey(): String {
    val bytes = ByteArray(32)
    SecureRandom().nextBytes(bytes)
    val sb = StringBuilder(64)
    for (b in bytes) {
      sb.append(String.format("%02x", b))
    }
    return sb.toString()
  }

  private fun getOrCreateKeystoreSecretKey(): SecretKey {
    val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
    val existing = ks.getKey(KEY_ALIAS, null) as? SecretKey
    if (existing != null) return existing
    val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
    val spec =
      KeyGenParameterSpec.Builder(
        KEY_ALIAS,
        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
      )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .build()
    gen.init(spec)
    return gen.generateKey()
  }

  private fun encryptWithKeystore(plainText: String): Pair<String, String> {
    val key = getOrCreateKeystoreSecretKey()
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
    return Base64.encodeToString(encrypted, Base64.NO_WRAP) to
      Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
  }

  private fun decryptWithKeystore(cipherTextB64: String, ivB64: String): String {
    val key = getOrCreateKeystoreSecretKey()
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    val iv = Base64.decode(ivB64, Base64.NO_WRAP)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
    val bytes = cipher.doFinal(Base64.decode(cipherTextB64, Base64.NO_WRAP))
    return String(bytes, Charsets.UTF_8)
  }

  fun computePrivateStorageBytes(context: Context): Long {
    val root = File(context.applicationContext.filesDir, "whatsapp")
    if (!root.exists()) return 0L
    return root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }
}
