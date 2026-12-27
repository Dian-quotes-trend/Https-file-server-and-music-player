package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.AppBackupManager
import com.example.lanfilebox.BackupOptions
import com.example.lanfilebox.BackupOutcome
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppBackupManagerTest {

  private fun writeMockSharedPrefsXml(context: Context, name: String, xml: String) {
    val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
    File(prefsDir, "$name.xml").writeText(xml, Charsets.UTF_8)
  }

  @Test
  fun exportAndImport_roundTripsSettingsWhatsAppAuthAndStore() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)

    writeMockSharedPrefsXml(
      context,
      "lan_filebox_prefs",
      """
      <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
      <map>
          <int name="port" value="9090" />
          <boolean name="start_on_boot" value="false" />
          <string name="bind_ip">192.168.1.50</string>
          <set name="sample_tags">
              <string>alpha</string>
              <string>beta</string>
          </set>
      </map>
      """.trimIndent(),
    )
    WhatsAppKeystoreManager.setLoopbackPort(context, 39123)
    val oldApiKey = WhatsAppKeystoreManager.getOrCreateApiKey(context)

    File(layout.authDir, "creds.json").writeText("""{"me":{"id":"256700111222@s.whatsapp.net"}}""")
    File(layout.authDir, "pre-key-1.json").writeText("""{"private":"secret1","public":"pub1"}""")
    File(layout.storeDir, "messages.json").writeText("""[{"id":"m1","text":"hi"}]""")
    File(layout.configDir, "settings.json").writeText("""{"syncFullHistory":true}""")

    val out = ByteArrayOutputStream()
    val exportRes = AppBackupManager.exportToStream(
      context = context,
      out = out,
      password = "strong-password-123",
      options = BackupOptions(
        includeSettings = true,
        includeWhatsAppAuth = true,
        includeWhatsAppStore = true,
      ),
    )
    assertTrue("Expected export success but got $exportRes", exportRes is BackupOutcome.Success)
    val encryptedBytes = out.toByteArray()
    assertTrue(encryptedBytes.isNotEmpty())
    // Ensure plaintext secrets do not leak into the encrypted archive.
    val asLatin = String(encryptedBytes, Charsets.ISO_8859_1)
    assertFalse(asLatin.contains("256700111222"))
    assertFalse(asLatin.contains("secret1"))

    // Wipe local data to simulate a fresh reinstall.
    layout.authDir.deleteRecursively()
    layout.storeDir.deleteRecursively()
    layout.configDir.deleteRecursively()
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    WhatsAppKeystoreManager.setLoopbackPort(context, 38411)

    var stoppedBeforeRestore = false
    val importRes = AppBackupManager.importFromStream(
      context = context,
      input = ByteArrayInputStream(encryptedBytes),
      password = "strong-password-123",
      onBeforeWhatsAppRestore = { stoppedBeforeRestore = true },
    )
    assertTrue("Expected import success but got $importRes", importRes is BackupOutcome.Success)
    assertTrue("Engine should stop before overwriting WhatsApp session", stoppedBeforeRestore)

    val restoredPrefs = context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE)
    assertEquals(9090, restoredPrefs.getInt("port", 0))
    assertFalse(restoredPrefs.getBoolean("start_on_boot", true))
    assertEquals("192.168.1.50", restoredPrefs.getString("bind_ip", ""))
    assertEquals(setOf("alpha", "beta"), restoredPrefs.getStringSet("sample_tags", emptySet()))
    assertEquals(39123, WhatsAppKeystoreManager.getLoopbackPort(context))

    assertTrue(File(layout.authDir, "creds.json").readText().contains("256700111222"))
    assertTrue(File(layout.authDir, "pre-key-1.json").readText().contains("secret1"))
    assertTrue(File(layout.storeDir, "messages.json").readText().contains("hi"))
    assertTrue(File(layout.configDir, "settings.json").readText().contains("syncFullHistory"))

    // API key should be rotated cleanly instead of reusing a hardware-bound key.
    val newApiKey = WhatsAppKeystoreManager.getOrCreateApiKey(context)
    assertTrue(newApiKey.isNotBlank() && newApiKey != oldApiKey)
  }

  @Test
  fun import_rejectsWrongPasswordAndTamperedBytesWithoutTouchingExistingData() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    File(layout.authDir, "creds.json").writeText("""{"original":true}""")

    val out = ByteArrayOutputStream()
    val exportRes = AppBackupManager.exportToStream(
      context = context,
      out = out,
      password = "correct-horse-battery",
      options = BackupOptions(includeSettings = false, includeWhatsAppAuth = true, includeWhatsAppStore = false),
    )
    assertTrue(exportRes is BackupOutcome.Success)
    val encrypted = out.toByteArray()

    // Overwrite local file with sentinel to confirm failed restores leave it intact.
    File(layout.authDir, "creds.json").writeText("""{"keep":"this"}""")

    val wrongPw = AppBackupManager.importFromStream(context, ByteArrayInputStream(encrypted), "wrong-password")
    assertTrue(wrongPw is BackupOutcome.Error)
    assertEquals("""{"keep":"this"}""", File(layout.authDir, "creds.json").readText())

    val tamperedPayload = encrypted.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 0xFF).toByte() }
    val tamperedRes = AppBackupManager.importFromStream(context, ByteArrayInputStream(tamperedPayload), "correct-horse-battery")
    assertTrue(tamperedRes is BackupOutcome.Error)
    assertEquals("""{"keep":"this"}""", File(layout.authDir, "creds.json").readText())

    val tamperedHeader = encrypted.copyOf().also { it[10] = (it[10].toInt() xor 0x01).toByte() }
    val headerRes = AppBackupManager.importFromStream(context, ByteArrayInputStream(tamperedHeader), "correct-horse-battery")
    assertTrue(headerRes is BackupOutcome.Error)

    val garbageRes = AppBackupManager.importFromStream(context, ByteArrayInputStream("not-a-backup".toByteArray()), "pw")
    assertTrue(garbageRes is BackupOutcome.Error)
  }

  @Test
  fun export_rejectsShortPasswordOrEmptySelection() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val shortPw = AppBackupManager.exportToStream(
      context,
      ByteArrayOutputStream(),
      "123",
      BackupOptions(includeSettings = true, includeWhatsAppAuth = false, includeWhatsAppStore = false),
    )
    assertTrue(shortPw is BackupOutcome.Error)

    val emptySel = AppBackupManager.exportToStream(
      context,
      ByteArrayOutputStream(),
      "123456",
      BackupOptions(includeSettings = false, includeWhatsAppAuth = false, includeWhatsAppStore = false),
    )
    assertTrue(emptySel is BackupOutcome.Error)
  }

  @Test
  fun import_rejectsZipSlipTraversalEntry() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val zipOut = ByteArrayOutputStream()
    ZipOutputStream(zipOut).use { zos ->
      zos.putNextEntry(ZipEntry("meta.json"))
      zos.write("""{"formatVersion":1,"createdAtMs":1,"appVersion":"4.6"}""".toByteArray())
      zos.closeEntry()
      zos.putNextEntry(ZipEntry("wa_auth/../../evil.txt"))
      zos.write("pwn".toByteArray())
      zos.closeEntry()
    }
    val maliciousEnvelope = encryptTestEnvelope(zipOut.toByteArray(), "testpass123")
    val res = AppBackupManager.importFromStream(context, ByteArrayInputStream(maliciousEnvelope), "testpass123")
    assertTrue("Expected zip-slip rejection but got $res", res is BackupOutcome.Error)
  }

  @Test
  fun manifestAndBackupRules_enableFragileUserDataAndKeepWhatsAppOutOfCloudAutoBackup() {
    val manifest = File("src/main/AndroidManifest.xml").readText()
    assertTrue(manifest.contains("""android:hasFragileUserData="true""""))

    val backupRules = File("src/main/res/xml/backup_rules.xml").readText()
    assertTrue(backupRules.contains("""path="whatsapp/""""))
    assertTrue(backupRules.contains("""path="lan_filebox_wa_prefs.xml""""))

    val extractionRules = File("src/main/res/xml/data_extraction_rules.xml").readText()
    assertTrue(extractionRules.contains("""path="whatsapp/""""))
    assertTrue(extractionRules.contains("""path="lan_filebox_wa_prefs.xml""""))
  }

  @Test
  fun exportAndImport_succeedsBeyondLegacy5000EntryCap_andFormatsByteSizes() {
    assertEquals("1 KB", AppBackupManager.formatByteSize(512L))
    assertEquals("2 KB", AppBackupManager.formatByteSize(2048L))
    assertEquals("1.50 MB", AppBackupManager.formatByteSize(1536L * 1024L))
    assertEquals("2.00 GB", AppBackupManager.formatByteSize(2L * 1024L * 1024L * 1024L))

    val context = ApplicationProvider.getApplicationContext<Context>()
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    layout.storeDir.deleteRecursively()
    layout.storeDir.mkdirs()

    val mediaDir = File(layout.storeDir, "many").apply { mkdirs() }
    val totalFiles = 5_050
    for (i in 0 until totalFiles) {
      File(mediaDir, "f_$i.txt").writeText("x")
    }

    val archiveFile = File(context.cacheDir, "unlimited_backup_test.lfbbk")
    try {
      val exportRes = archiveFile.outputStream().use { out ->
        AppBackupManager.exportToStream(
          context = context,
          out = out,
          password = "unlimited-password",
          options = BackupOptions(
            includeSettings = false,
            includeWhatsAppAuth = false,
            includeWhatsAppStore = true,
          ),
        )
      }
      assertTrue("Expected export success over 5,000 files but got $exportRes", exportRes is BackupOutcome.Success)

      layout.storeDir.deleteRecursively()
      layout.storeDir.mkdirs()

      val importRes = archiveFile.inputStream().use { input ->
        AppBackupManager.importFromStream(
          context = context,
          input = input,
          password = "unlimited-password",
        )
      }
      assertTrue("Expected import success over 5,000 files but got $importRes", importRes is BackupOutcome.Success)
      assertEquals(totalFiles, File(layout.storeDir, "many").listFiles()?.size ?: 0)
    } finally {
      archiveFile.delete()
      layout.storeDir.deleteRecursively()
    }
  }

  private fun encryptTestEnvelope(plainZip: ByteArray, password: String): ByteArray {
    val magic = byteArrayOf('L'.code.toByte(), 'F'.code.toByte(), 'B'.code.toByte(), 'B'.code.toByte(), 'K'.code.toByte(), '1'.code.toByte(), 0, 1)
    val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
    val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
    val iters = 10_000
    val header = ByteArrayOutputStream().apply {
      write(magic)
      write(1)
      write(1)
      write((iters ushr 24) and 0xFF)
      write((iters ushr 16) and 0xFF)
      write((iters ushr 8) and 0xFF)
      write(iters and 0xFF)
      write(salt)
      write(iv)
    }.toByteArray()
    val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val key = SecretKeySpec(skf.generateSecret(PBEKeySpec(password.toCharArray(), salt, iters, 256)).encoded, "AES")
    val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
      init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
      updateAAD(header)
    }
    val ct = cipher.doFinal(plainZip)
    return header + ct
  }
}
