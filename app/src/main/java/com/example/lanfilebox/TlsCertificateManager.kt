package com.example.lanfilebox

import android.content.Context
import android.net.Uri
import android.util.Base64
import com.example.ServerPreferences
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.math.BigInteger
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

enum class TlsCertStatus {
  VALID,
  EXPIRING_SOON,
  EXPIRED,
  MISSING,
  INVALID,
}

data class TlsCertificateInfo(
  val mode: String = ServerPreferences.TLS_MODE_AUTO,
  val status: TlsCertStatus = TlsCertStatus.MISSING,
  val subject: String = "",
  val issuer: String = "",
  val notBeforeMs: Long = 0L,
  val notAfterMs: Long = 0L,
  val sha256Fingerprint: String = "",
  val keyAlgorithm: String = "",
  val keySizeBits: Int = 0,
  val daysUntilExpiry: Int = 0,
  val hasCustomCert: Boolean = false,
  val hasCustomKey: Boolean = false,
  val message: String = "No certificate generated yet.",
) {
  val isUsable: Boolean get() = status == TlsCertStatus.VALID || status == TlsCertStatus.EXPIRING_SOON
}

sealed class TlsOperationResult {
  data class Success(val info: TlsCertificateInfo, val message: String) : TlsOperationResult()
  data class Error(val message: String) : TlsOperationResult()
}

data class PreparedSslContext(
  val sslContext: SSLContext,
  val info: TlsCertificateInfo,
)

/**
 * Manages optional HTTPS/TLS certificates for the LAN FileBox file server.
 *
 * - Generates pure-JDK RSA-2048 self-signed X.509 v3 certificates (no external libraries)
 *   with Subject Alternative Names for localhost, 127.0.0.1, and local LAN IPv4 addresses.
 * - Supports importing custom .pem/.crt certificate chains and unencrypted PKCS#8 or PKCS#1
 *   private keys via zero-permission Android document pickers.
 * - Stores all private keys strictly inside app-private filesDir/tls/ (excluded from Auto
 *   Backup and unreachable from the LAN file server root) and never logs key contents.
 */
object TlsCertificateManager {
  const val DEFAULT_VALIDITY_DAYS = 365
  const val EXPIRING_SOON_DAYS = 14
  private const val MIN_RSA_BITS = 2048
  private const val MAX_IMPORT_BYTES = 256 * 1024

  private const val AUTO_CERT_FILE = "auto_cert.pem"
  private const val AUTO_KEY_FILE = "auto_key.pem"
  private const val CUSTOM_CERT_FILE = "custom_cert.pem"
  private const val CUSTOM_KEY_FILE = "custom_key.pem"

  private fun tlsDir(context: Context): File =
    File(context.applicationContext.filesDir, "tls").apply {
      if (!exists()) mkdirs()
    }

  fun autoCertFile(context: Context): File = File(tlsDir(context), AUTO_CERT_FILE)
  fun autoKeyFile(context: Context): File = File(tlsDir(context), AUTO_KEY_FILE)
  fun customCertFile(context: Context): File = File(tlsDir(context), CUSTOM_CERT_FILE)
  fun customKeyFile(context: Context): File = File(tlsDir(context), CUSTOM_KEY_FILE)

  fun inspect(context: Context, mode: String): TlsCertificateInfo {
    val hasCustomCert = customCertFile(context).isFile
    val hasCustomKey = customKeyFile(context).isFile
    val normalizedMode = if (mode == ServerPreferences.TLS_MODE_CUSTOM) ServerPreferences.TLS_MODE_CUSTOM else ServerPreferences.TLS_MODE_AUTO

    return if (normalizedMode == ServerPreferences.TLS_MODE_CUSTOM) {
      if (!hasCustomCert && !hasCustomKey) {
        TlsCertificateInfo(
          mode = normalizedMode,
          status = TlsCertStatus.MISSING,
          hasCustomCert = false,
          hasCustomKey = false,
          message = "Import both a certificate (.pem/.crt) and matching private key (.pem).",
        )
      } else if (!hasCustomCert) {
        TlsCertificateInfo(
          mode = normalizedMode,
          status = TlsCertStatus.MISSING,
          hasCustomCert = false,
          hasCustomKey = true,
          message = "Private key imported. Import the matching certificate (.pem/.crt).",
        )
      } else if (!hasCustomKey) {
        val certOnly = runCatching { parseCertificates(customCertFile(context).readBytes()).firstOrNull() }.getOrNull()
        if (certOnly != null) {
          infoFromCert(certOnly, normalizedMode, hasCustomCert = true, hasCustomKey = false).copy(
            status = TlsCertStatus.MISSING,
            message = "Certificate imported. Import the matching private key (.pem).",
          )
        } else {
          TlsCertificateInfo(
            mode = normalizedMode,
            status = TlsCertStatus.INVALID,
            hasCustomCert = true,
            hasCustomKey = false,
            message = "Imported certificate could not be parsed.",
          )
        }
      } else {
        validateStoredPair(
          certFile = customCertFile(context),
          keyFile = customKeyFile(context),
          mode = normalizedMode,
          hasCustomCert = true,
          hasCustomKey = true,
        )
      }
    } else {
      val certFile = autoCertFile(context)
      val keyFile = autoKeyFile(context)
      if (!certFile.isFile || !keyFile.isFile) {
        TlsCertificateInfo(
          mode = normalizedMode,
          status = TlsCertStatus.MISSING,
          hasCustomCert = hasCustomCert,
          hasCustomKey = hasCustomKey,
          message = "Self-signed certificate will be generated automatically when HTTPS starts.",
        )
      } else {
        validateStoredPair(
          certFile = certFile,
          keyFile = keyFile,
          mode = normalizedMode,
          hasCustomCert = hasCustomCert,
          hasCustomKey = hasCustomKey,
        )
      }
    }
  }

  fun generateSelfSignedCertificate(
    context: Context,
    validityDays: Int = DEFAULT_VALIDITY_DAYS,
    sanHosts: List<String> = emptyList(),
  ): TlsOperationResult {
    return try {
      val safeDays = validityDays.coerceIn(1, 825)
      val keyGen = KeyPairGenerator.getInstance("RSA")
      keyGen.initialize(2048, SecureRandom())
      val keyPair = keyGen.generateKeyPair()

      val nowMs = System.currentTimeMillis()
      val notBefore = Date(nowMs - 5L * 60L * 1000L) // small clock-skew allowance
      val notAfter = Date(nowMs + safeDays.toLong() * 86_400_000L)
      val serial = BigInteger(128, SecureRandom()).abs().let { if (it == BigInteger.ZERO) BigInteger.ONE else it }

      val allSans = linkedSetOf("localhost", "127.0.0.1")
      sanHosts.forEach { host ->
        val clean = host.trim()
        if (clean.isNotEmpty() && clean != "0.0.0.0") {
          allSans.add(clean)
        }
      }

      val certDer = buildSelfSignedX509Der(
        serial = serial,
        subjectCn = "LAN FileBox",
        notBefore = notBefore,
        notAfter = notAfter,
        publicKeyDer = keyPair.public.encoded,
        privateKey = keyPair.private,
        sanHosts = allSans.toList(),
      )
      val certPem = encodePem("CERTIFICATE", certDer)
      val keyPem = encodePem("PRIVATE KEY", keyPair.private.encoded)

      writePrivateFile(autoCertFile(context), certPem.toByteArray(StandardCharsets.US_ASCII))
      writePrivateFile(autoKeyFile(context), keyPem.toByteArray(StandardCharsets.US_ASCII))

      val info = inspect(context, ServerPreferences.TLS_MODE_AUTO)
      if (!info.isUsable) {
        TlsOperationResult.Error(info.message)
      } else {
        TlsOperationResult.Success(info, "Generated self-signed certificate (valid $safeDays days).")
      }
    } catch (e: Exception) {
      TlsOperationResult.Error("Certificate generation failed: ${e.message ?: "unknown error"}")
    }
  }

  fun importCustomCertificateFromUri(context: Context, uri: Uri): TlsOperationResult {
    val bytes = readUriBounded(context, uri)
      ?: return TlsOperationResult.Error("Could not read certificate file or file exceeds 256 KB.")
    return importCustomCertificateBytes(context, bytes)
  }

  fun importCustomCertificateBytes(context: Context, bytes: ByteArray): TlsOperationResult {
    return try {
      val certs = parseCertificates(bytes)
      if (certs.isEmpty()) {
        return TlsOperationResult.Error("No valid X.509 certificate found in this file.")
      }
      val normalizedPem = certs.joinToString("") { encodePem("CERTIFICATE", it.encoded) }
      writePrivateFile(customCertFile(context), normalizedPem.toByteArray(StandardCharsets.US_ASCII))

      val info = inspect(context, ServerPreferences.TLS_MODE_CUSTOM)
      val msg = when {
        !info.hasCustomKey -> "Certificate imported. Next, import the matching private key (.pem)."
        info.status == TlsCertStatus.EXPIRED -> "Certificate imported, but it is expired."
        info.status == TlsCertStatus.INVALID -> info.message
        else -> "Custom certificate imported and verified."
      }
      if (info.status == TlsCertStatus.INVALID) TlsOperationResult.Error(msg)
      else TlsOperationResult.Success(info, msg)
    } catch (e: Exception) {
      TlsOperationResult.Error("Invalid certificate file: ${e.message ?: "could not parse X.509 data"}")
    }
  }

  fun importCustomPrivateKeyFromUri(context: Context, uri: Uri): TlsOperationResult {
    val bytes = readUriBounded(context, uri)
      ?: return TlsOperationResult.Error("Could not read private key file or file exceeds 256 KB.")
    return importCustomPrivateKeyBytes(context, bytes)
  }

  fun importCustomPrivateKeyBytes(context: Context, bytes: ByteArray): TlsOperationResult {
    return try {
      val key = parsePrivateKey(bytes)
      val keyPem = encodePem("PRIVATE KEY", key.encoded)
      writePrivateFile(customKeyFile(context), keyPem.toByteArray(StandardCharsets.US_ASCII))

      val info = inspect(context, ServerPreferences.TLS_MODE_CUSTOM)
      val msg = when {
        !info.hasCustomCert -> "Private key imported. Next, import the matching certificate (.pem/.crt)."
        info.status == TlsCertStatus.INVALID -> info.message
        info.status == TlsCertStatus.EXPIRED -> "Private key matches, but the certificate is expired."
        else -> "Private key imported and verified to match the certificate."
      }
      if (info.status == TlsCertStatus.INVALID) TlsOperationResult.Error(msg)
      else TlsOperationResult.Success(info, msg)
    } catch (e: Exception) {
      TlsOperationResult.Error(e.message ?: "Invalid private key file.")
    }
  }

  fun clearCustomCertificates(context: Context): TlsOperationResult {
    runCatching { customCertFile(context).delete() }
    runCatching { customKeyFile(context).delete() }
    val info = inspect(context, ServerPreferences.TLS_MODE_CUSTOM)
    return TlsOperationResult.Success(info, "Cleared imported custom certificate and private key.")
  }

  fun clearAutoCertificate(context: Context): TlsOperationResult {
    runCatching { autoCertFile(context).delete() }
    runCatching { autoKeyFile(context).delete() }
    val info = inspect(context, ServerPreferences.TLS_MODE_AUTO)
    return TlsOperationResult.Success(info, "Cleared generated self-signed certificate.")
  }

  /**
   * Builds a ready-to-use SSLContext for FileServerEngine.
   * Never silently downgrades to HTTP: throws IllegalStateException with a user-facing
   * explanation if the certificate is missing, invalid, mismatched, or expired.
   */
  fun prepareServerSslContext(
    context: Context,
    mode: String,
    validityDays: Int,
    sanHosts: List<String>,
  ): PreparedSslContext {
    val isCustom = mode == ServerPreferences.TLS_MODE_CUSTOM
    if (!isCustom) {
      val current = inspect(context, ServerPreferences.TLS_MODE_AUTO)
      if (!current.isUsable) {
        val gen = generateSelfSignedCertificate(context, validityDays, sanHosts)
        if (gen is TlsOperationResult.Error) {
          throw IllegalStateException(gen.message)
        }
      }
    }

    val certFile = if (isCustom) customCertFile(context) else autoCertFile(context)
    val keyFile = if (isCustom) customKeyFile(context) else autoKeyFile(context)
    if (!certFile.isFile || !keyFile.isFile) {
      throw IllegalStateException(
        if (isCustom) "Custom HTTPS certificate or private key is missing. Import both files in Settings → Security."
        else "Self-signed HTTPS certificate is missing."
      )
    }

    val certs = try {
      parseCertificates(certFile.readBytes())
    } catch (e: Exception) {
      throw IllegalStateException(e.message ?: "Certificate file could not be parsed.", e)
    }
    val leaf = certs.firstOrNull() ?: throw IllegalStateException("Certificate file contains no X.509 certificates.")
    val privateKey = try {
      parsePrivateKey(keyFile.readBytes())
    } catch (e: Exception) {
      throw IllegalStateException(e.message ?: "Private key file could not be parsed.", e)
    }
    try {
      verifyKeyMatchesCertificate(leaf, privateKey)
    } catch (e: Exception) {
      throw IllegalStateException(e.message ?: "Private key does not match the certificate.", e)
    }
    val info = infoFromCert(leaf, if (isCustom) ServerPreferences.TLS_MODE_CUSTOM else ServerPreferences.TLS_MODE_AUTO, customCertFile(context).isFile, customKeyFile(context).isFile)
    if (info.status == TlsCertStatus.EXPIRED) {
      throw IllegalStateException("HTTPS certificate expired on ${formatDateUtc(info.notAfterMs)}. Renew or regenerate it in Settings → Security.")
    }

    val ksPassword = CharArray(24)
    val rng = SecureRandom()
    for (i in ksPassword.indices) {
      ksPassword[i] = ('a'.code + rng.nextInt(26)).toChar()
    }
    return try {
      val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply { load(null, ksPassword) }
      keyStore.setKeyEntry("lan_filebox_tls", privateKey, ksPassword, certs.toTypedArray())

      val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm()).apply {
        init(keyStore, ksPassword)
      }
      val sslContext = SSLContext.getInstance("TLS").apply {
        init(kmf.keyManagers, null, SecureRandom())
      }
      PreparedSslContext(sslContext = sslContext, info = info)
    } finally {
      ksPassword.fill('\u0000')
    }
  }

  private fun validateStoredPair(
    certFile: File,
    keyFile: File,
    mode: String,
    hasCustomCert: Boolean,
    hasCustomKey: Boolean,
  ): TlsCertificateInfo {
    return try {
      val certs = parseCertificates(certFile.readBytes())
      val leaf = certs.firstOrNull()
        ?: return TlsCertificateInfo(
          mode = mode,
          status = TlsCertStatus.INVALID,
          hasCustomCert = hasCustomCert,
          hasCustomKey = hasCustomKey,
          message = "Certificate file contains no X.509 certificates.",
        )
      val privateKey = parsePrivateKey(keyFile.readBytes())
      verifyKeyMatchesCertificate(leaf, privateKey)
      infoFromCert(leaf, mode, hasCustomCert, hasCustomKey)
    } catch (e: Exception) {
      TlsCertificateInfo(
        mode = mode,
        status = TlsCertStatus.INVALID,
        hasCustomCert = hasCustomCert,
        hasCustomKey = hasCustomKey,
        message = e.message ?: "Certificate and private key validation failed.",
      )
    }
  }

  private fun infoFromCert(
    cert: X509Certificate,
    mode: String,
    hasCustomCert: Boolean,
    hasCustomKey: Boolean,
  ): TlsCertificateInfo {
    val nowMs = System.currentTimeMillis()
    val notAfterMs = cert.notAfter.time
    val daysLeft = ((notAfterMs - nowMs) / 86_400_000L).toInt()
    val status = when {
      nowMs > notAfterMs || nowMs < cert.notBefore.time -> TlsCertStatus.EXPIRED
      daysLeft <= EXPIRING_SOON_DAYS -> TlsCertStatus.EXPIRING_SOON
      else -> TlsCertStatus.VALID
    }
    val keySize = when (val pk = cert.publicKey) {
      is RSAPublicKey -> pk.modulus.bitLength()
      is ECPublicKey -> pk.params.order.bitLength()
      else -> 0
    }
    val statusMsg = when (status) {
      TlsCertStatus.VALID -> "Certificate valid ($daysLeft days remaining)."
      TlsCertStatus.EXPIRING_SOON -> "Certificate expires soon ($daysLeft days remaining)."
      TlsCertStatus.EXPIRED -> "Certificate expired on ${formatDateUtc(notAfterMs)}."
      else -> ""
    }
    return TlsCertificateInfo(
      mode = mode,
      status = status,
      subject = cert.subjectX500Principal?.name.orEmpty(),
      issuer = cert.issuerX500Principal?.name.orEmpty(),
      notBeforeMs = cert.notBefore.time,
      notAfterMs = notAfterMs,
      sha256Fingerprint = computeSha256Fingerprint(cert.encoded),
      keyAlgorithm = cert.publicKey.algorithm,
      keySizeBits = keySize,
      daysUntilExpiry = daysLeft,
      hasCustomCert = hasCustomCert,
      hasCustomKey = hasCustomKey,
      message = statusMsg,
    )
  }

  fun parseCertificates(rawBytes: ByteArray): List<X509Certificate> {
    if (rawBytes.isEmpty() || rawBytes.size > MAX_IMPORT_BYTES) {
      throw IllegalArgumentException("Certificate file is empty or exceeds 256 KB.")
    }
    val cf = CertificateFactory.getInstance("X.509")
    val parsed = cf.generateCertificates(ByteArrayInputStream(rawBytes))
    return parsed.filterIsInstance<X509Certificate>()
  }

  fun parsePrivateKey(rawBytes: ByteArray): PrivateKey {
    if (rawBytes.isEmpty() || rawBytes.size > MAX_IMPORT_BYTES) {
      throw IllegalArgumentException("Private key file is empty or exceeds 256 KB.")
    }
    val text = String(rawBytes, StandardCharsets.US_ASCII)
    if (text.contains("ENCRYPTED PRIVATE KEY") || text.contains("Proc-Type: 4,ENCRYPTED")) {
      throw IllegalArgumentException("Encrypted private keys are not supported. Export an unencrypted PEM private key.")
    }
    val key = when {
      text.contains("BEGIN PRIVATE KEY") -> {
        val der = decodePemBlock(text, "PRIVATE KEY")
        parsePkcs8Key(der)
      }
      text.contains("BEGIN RSA PRIVATE KEY") -> {
        val pkcs1 = decodePemBlock(text, "RSA PRIVATE KEY")
        val pkcs8 = wrapRsaPkcs1InPkcs8(pkcs1)
        KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(pkcs8))
      }
      else -> throw IllegalArgumentException("Unsupported private key format. Provide an unencrypted PEM private key.")
    }
    // Enforce modern RSA key strength (reject < 2048 bits).
    val rsa = key as? java.security.interfaces.RSAKey
    if (rsa != null && rsa.modulus.bitLength() < MIN_RSA_BITS) {
      throw IllegalArgumentException("RSA private key is too weak (${rsa.modulus.bitLength()} bits). Use at least 2048 bits.")
    }
    return key
  }

  private fun parsePkcs8Key(der: ByteArray): PrivateKey {
    val spec = PKCS8EncodedKeySpec(der)
    return runCatching { KeyFactory.getInstance("RSA").generatePrivate(spec) }
      .recoverCatching { KeyFactory.getInstance("EC").generatePrivate(spec) }
      .getOrElse { throw IllegalArgumentException("Private key must be RSA or EC in PKCS#8 PEM format.") }
  }

  private fun verifyKeyMatchesCertificate(cert: X509Certificate, privateKey: PrivateKey) {
    val sigAlg = when (privateKey.algorithm.uppercase(Locale.US)) {
      "RSA" -> "SHA256withRSA"
      "EC", "ECDSA" -> "SHA256withECDSA"
      else -> throw IllegalArgumentException("Unsupported key algorithm: ${privateKey.algorithm}.")
    }
    val challenge = ByteArray(32).also { SecureRandom().nextBytes(it) }
    val sigBytes = try {
      Signature.getInstance(sigAlg).run {
        initSign(privateKey)
        update(challenge)
        sign()
      }
    } catch (_: Exception) {
      throw IllegalArgumentException("Private key could not be used to sign with $sigAlg.")
    }
    val matches = runCatching {
      Signature.getInstance(sigAlg).run {
        initVerify(cert.publicKey)
        update(challenge)
        verify(sigBytes)
      }
    }.getOrDefault(false)
    if (!matches) {
      throw IllegalArgumentException("Private key does not match the imported certificate.")
    }
  }

  private fun decodePemBlock(pem: String, label: String): ByteArray {
    val begin = "-----BEGIN $label-----"
    val end = "-----END $label-----"
    val startIdx = pem.indexOf(begin)
    val endIdx = pem.indexOf(end)
    if (startIdx < 0 || endIdx <= startIdx) {
      throw IllegalArgumentException("Invalid PEM block for $label.")
    }
    val b64 = pem.substring(startIdx + begin.length, endIdx).replace(Regex("\\s+"), "")
    if (b64.isEmpty()) throw IllegalArgumentException("Empty PEM block for $label.")
    return Base64.decode(b64, Base64.DEFAULT)
  }

  private fun encodePem(label: String, der: ByteArray): String {
    val b64 = Base64.encodeToString(der, Base64.NO_WRAP)
    val sb = StringBuilder()
    sb.append("-----BEGIN ").append(label).append("-----\n")
    var idx = 0
    while (idx < b64.length) {
      val end = minOf(idx + 64, b64.length)
      sb.append(b64, idx, end).append('\n')
      idx = end
    }
    sb.append("-----END ").append(label).append("-----\n")
    return sb.toString()
  }

  private fun writePrivateFile(file: File, bytes: ByteArray) {
    val tmp = File(file.parentFile, "${file.name}.tmp")
    tmp.writeBytes(bytes)
    runCatching {
      tmp.setReadable(false, false)
      tmp.setReadable(true, true)
      tmp.setWritable(false, false)
      tmp.setWritable(true, true)
    }
    if (file.exists()) file.delete()
    if (!tmp.renameTo(file)) {
      tmp.copyTo(file, overwrite = true)
      tmp.delete()
    }
  }

  private fun readUriBounded(context: Context, uri: Uri): ByteArray? {
    return runCatching {
      context.applicationContext.contentResolver.openInputStream(uri)?.use { input ->
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
          val n = input.read(buf)
          if (n < 0) break
          total += n
          if (total > MAX_IMPORT_BYTES) return null
          out.write(buf, 0, n)
        }
        out.toByteArray()
      }
    }.getOrNull()
  }

  private fun computeSha256Fingerprint(der: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(der)
    return digest.joinToString(":") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
  }

  fun formatDateUtc(epochMs: Long): String {
    if (epochMs <= 0L) return "Unknown"
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
      timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(epochMs))
  }

  // ── Minimal ASN.1 DER helpers (X.509 v3 self-signed + PKCS#1 -> PKCS#8) ────────

  private val OID_RSA_ENCRYPTION = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x01)
  private val OID_SHA256_WITH_RSA = byteArrayOf(0x2A, 0x86.toByte(), 0x48, 0x86.toByte(), 0xF7.toByte(), 0x0D, 0x01, 0x01, 0x0B)
  private val OID_CN = byteArrayOf(0x55, 0x04, 0x03)
  private val OID_O = byteArrayOf(0x55, 0x04, 0x0A)
  private val OID_BASIC_CONSTRAINTS = byteArrayOf(0x55, 0x1D, 0x13)
  private val OID_KEY_USAGE = byteArrayOf(0x55, 0x1D, 0x0F)
  private val OID_EXT_KEY_USAGE = byteArrayOf(0x55, 0x1D, 0x25)
  private val OID_SERVER_AUTH = byteArrayOf(0x2B, 0x06, 0x01, 0x05, 0x05, 0x07, 0x03, 0x01)
  private val OID_SAN = byteArrayOf(0x55, 0x1D, 0x11)

  private fun wrapRsaPkcs1InPkcs8(pkcs1: ByteArray): ByteArray {
    val algId = derSeq(derOid(OID_RSA_ENCRYPTION), derNull())
    return derSeq(derInt(BigInteger.ZERO), algId, derOctetString(pkcs1))
  }

  private fun buildSelfSignedX509Der(
    serial: BigInteger,
    subjectCn: String,
    notBefore: Date,
    notAfter: Date,
    publicKeyDer: ByteArray,
    privateKey: PrivateKey,
    sanHosts: List<String>,
  ): ByteArray {
    val sigAlg = derSeq(derOid(OID_SHA256_WITH_RSA), derNull())
    val name = derSeq(
      derSet(derSeq(derOid(OID_O), derUtf8("LAN FileBox Local Server"))),
      derSet(derSeq(derOid(OID_CN), derUtf8(subjectCn))),
    )
    val validity = derSeq(derGeneralizedOrUtcTime(notBefore), derGeneralizedOrUtcTime(notAfter))

    val sanEntries = sanHosts.mapNotNull { host ->
      if (isIpv4Literal(host)) {
        runCatching { derTag(0x87, InetAddress.getByName(host).address) }.getOrNull()
      } else if (host.matches(Regex("^[a-zA-Z0-9.-]+$"))) {
        derTag(0x82, host.toByteArray(StandardCharsets.US_ASCII))
      } else {
        null
      }
    }
    val extensionsList = mutableListOf(
      derSeq(derOid(OID_BASIC_CONSTRAINTS), derBoolean(true), derOctetString(derSeq())),
      derSeq(derOid(OID_KEY_USAGE), derBoolean(true), derOctetString(derBitString(byteArrayOf(0xA0.toByte()), 5))),
      derSeq(derOid(OID_EXT_KEY_USAGE), derOctetString(derSeq(derOid(OID_SERVER_AUTH)))),
    )
    if (sanEntries.isNotEmpty()) {
      extensionsList.add(derSeq(derOid(OID_SAN), derOctetString(derSeq(*sanEntries.toTypedArray()))))
    }
    val extensions = derTag(0xA3, derSeq(*extensionsList.toTypedArray()))

    val version = derTag(0xA0, derInt(BigInteger.valueOf(2))) // X.509 v3
    val tbsCert = derSeq(
      version,
      derInt(serial),
      sigAlg,
      name,
      validity,
      name,
      publicKeyDer,
      extensions,
    )
    val signature = Signature.getInstance("SHA256withRSA").run {
      initSign(privateKey)
      update(tbsCert)
      sign()
    }
    return derSeq(tbsCert, sigAlg, derBitString(signature, 0))
  }

  private fun isIpv4Literal(s: String): Boolean {
    val parts = s.split('.')
    if (parts.size != 4) return false
    return parts.all { p -> p.toIntOrNull()?.let { it in 0..255 } == true }
  }

  private fun derTag(tag: Int, content: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    out.write(tag)
    writeDerLength(out, content.size)
    out.write(content)
    return out.toByteArray()
  }

  private fun writeDerLength(out: ByteArrayOutputStream, len: Int) {
    if (len < 128) {
      out.write(len)
    } else {
      val tmp = mutableListOf<Int>()
      var v = len
      while (v > 0) {
        tmp.add(v and 0xFF)
        v = v ushr 8
      }
      out.write(0x80 or tmp.size)
      for (i in tmp.lastIndex downTo 0) out.write(tmp[i])
    }
  }

  private fun derSeq(vararg items: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    items.forEach { out.write(it) }
    return derTag(0x30, out.toByteArray())
  }

  private fun derSet(vararg items: ByteArray): ByteArray {
    val out = ByteArrayOutputStream()
    items.forEach { out.write(it) }
    return derTag(0x31, out.toByteArray())
  }

  private fun derOid(oid: ByteArray) = derTag(0x06, oid)
  private fun derNull() = byteArrayOf(0x05, 0x00)
  private fun derBoolean(v: Boolean) = byteArrayOf(0x01, 0x01, if (v) 0xFF.toByte() else 0x00)
  private fun derInt(v: BigInteger) = derTag(0x02, v.toByteArray())
  private fun derUtf8(s: String) = derTag(0x0C, s.toByteArray(StandardCharsets.UTF_8))
  private fun derOctetString(b: ByteArray) = derTag(0x04, b)

  private fun derBitString(bytes: ByteArray, unusedBits: Int): ByteArray {
    val content = ByteArray(bytes.size + 1)
    content[0] = unusedBits.toByte()
    System.arraycopy(bytes, 0, content, 1, bytes.size)
    return derTag(0x03, content)
  }

  private fun derGeneralizedOrUtcTime(date: Date): ByteArray {
    val utc = TimeZone.getTimeZone("UTC")
    val fmt = SimpleDateFormat("yyyyMMddHHmmss'Z'", Locale.US).apply { timeZone = utc }
    val year = fmt.format(date).substring(0, 4).toInt()
    return if (year in 1950..2049) {
      val uf = SimpleDateFormat("yyMMddHHmmss'Z'", Locale.US).apply { timeZone = utc }
      derTag(0x17, uf.format(date).toByteArray(StandardCharsets.US_ASCII))
    } else {
      derTag(0x18, fmt.format(date).toByteArray(StandardCharsets.US_ASCII))
    }
  }
}
