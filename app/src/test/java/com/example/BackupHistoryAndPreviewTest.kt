package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.AppBackupManager
import com.example.lanfilebox.BackupHistoryManager
import com.example.lanfilebox.BackupInspectOutcome
import com.example.lanfilebox.BackupOptions
import com.example.lanfilebox.BackupOutcome
import com.example.lanfilebox.BackupSnapshotOutcome
import com.example.lanfilebox.whatsapp.WhatsAppKeystoreManager
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupHistoryAndPreviewTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    BackupHistoryManager.resetForTest(context)
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    layout.authDir.deleteRecursively()
    layout.storeDir.deleteRecursively()
    layout.configDir.deleteRecursively()
    WhatsAppKeystoreManager.ensureStorageLayout(context)
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    BackupHistoryManager.resetForTest(context)
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    layout.authDir.deleteRecursively()
    layout.storeDir.deleteRecursively()
    layout.configDir.deleteRecursively()
  }

  private fun seedPrefsAndWhatsApp(waSessionMarker: String, portValue: Int) {
    val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
    File(prefsDir, "lan_filebox_prefs.xml").writeText(
      """
      <?xml version='1.0' encoding='utf-8' standalone='yes' ?>
      <map>
          <int name="port" value="$portValue" />
          <string name="marker">$waSessionMarker</string>
      </map>
      """.trimIndent(),
      Charsets.UTF_8,
    )
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    File(layout.authDir, "creds.json").writeText("""{"session":"$waSessionMarker"}""")
    File(layout.storeDir, "messages.json").writeText("""[{"body":"$waSessionMarker"}]""")
  }

  @Test
  fun inspectStreamPreviewsCategoriesAndFlagsActiveWhatsAppOverwriteWithoutMutatingLiveData() {
    seedPrefsAndWhatsApp("live-session-A", 8081)
    val out = ByteArrayOutputStream()
    val exportRes = AppBackupManager.exportToStream(
      context = context,
      out = out,
      password = "secret-password-99",
      options = BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = true),
    )
    assertTrue(exportRes is BackupOutcome.Success)
    val encrypted = out.toByteArray()

    // Mutate live state to session-B before inspecting archive-A
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    File(layout.authDir, "creds.json").writeText("""{"session":"live-session-B"}""")
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().putInt("port", 9999).commit()

    val inspectOk = AppBackupManager.inspectStream(
      context = context,
      input = ByteArrayInputStream(encrypted),
      password = "secret-password-99",
    )
    assertTrue("Expected preview success but got $inspectOk", inspectOk is BackupInspectOutcome.Success)
    val preview = (inspectOk as BackupInspectOutcome.Success).preview
    assertEquals(1, preview.settingsGroupsCount)
    assertEquals(1, preview.authFileCount)
    assertEquals(1, preview.storeFileCount)
    assertTrue(preview.willOverwriteLiveSettings)
    assertTrue(preview.willOverwriteActiveWhatsAppSession)

    // Verify inspection NEVER modified live data
    assertTrue(File(layout.authDir, "creds.json").readText().contains("live-session-B"))
    assertEquals(9999, context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).getInt("port", 0))
  }

  @Test
  fun wrongPasswordAndTamperedSnapshotFailVerificationWithoutTouchingLiveData() {
    seedPrefsAndWhatsApp("session-initial", 8085)
    val created = BackupHistoryManager.createSnapshot(
      context = context,
      password = "valid-password-1",
      options = BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = false),
      label = "Baseline",
    )
    assertTrue(created is BackupSnapshotOutcome.Success)
    val snap = (created as BackupSnapshotOutcome.Success).entry

    val wrongPw = BackupHistoryManager.verifySnapshot(context, snap.id, "wrong-password")
    assertTrue(wrongPw is BackupInspectOutcome.Error)
    val afterWrong = BackupHistoryManager.getState(context).snapshots.first { it.id == snap.id }
    assertEquals(false, afterWrong.verifiedOk)

    // Corrupt a byte inside the snapshot ciphertext
    val snapFile = BackupHistoryManager.getSnapshotFile(context, snap.id)!!
    val bytes = snapFile.readBytes()
    bytes[bytes.size - 10] = (bytes[bytes.size - 10].toInt() xor 0x55).toByte()
    snapFile.writeBytes(bytes)

    val tampered = BackupHistoryManager.verifySnapshot(context, snap.id, "valid-password-1")
    assertTrue(tampered is BackupInspectOutcome.Error)

    val restoreTampered = BackupHistoryManager.restoreSnapshot(
      context = context,
      snapshotId = snap.id,
      password = "valid-password-1",
    )
    assertTrue(restoreTampered is BackupOutcome.Error)
    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    assertTrue(File(layout.authDir, "creds.json").readText().contains("session-initial"))
  }

  @Test
  fun retentionCountPruningEvictsOldestAndRestoreCreatesSafetySnapshot() {
    BackupHistoryManager.updateRetentionConfig(context, newMaxSnapshots = 3, newMaxStorageMb = 100)

    seedPrefsAndWhatsApp("snap-v1", 8101)
    val s1 = (BackupHistoryManager.createSnapshot(
      context,
      "pass-1234",
      BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = true),
      label = "Snap 1",
    ) as BackupSnapshotOutcome.Success).entry

    Thread.sleep(5)
    seedPrefsAndWhatsApp("snap-v2", 8102)
    val s2 = (BackupHistoryManager.createSnapshot(
      context,
      "pass-1234",
      BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = true),
      label = "Snap 2",
    ) as BackupSnapshotOutcome.Success).entry

    Thread.sleep(5)
    seedPrefsAndWhatsApp("snap-v3", 8103)
    val s3 = (BackupHistoryManager.createSnapshot(
      context,
      "pass-1234",
      BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = true),
      label = "Snap 3",
    ) as BackupSnapshotOutcome.Success).entry

    Thread.sleep(5)
    seedPrefsAndWhatsApp("snap-v4-live", 8104)
    val s4 = (BackupHistoryManager.createSnapshot(
      context,
      "pass-1234",
      BackupOptions(includeSettings = true, includeWhatsAppAuth = true, includeWhatsAppStore = true),
      label = "Snap 4",
    ) as BackupSnapshotOutcome.Success).entry

    val stateAfter4 = BackupHistoryManager.getState(context)
    assertEquals(3, stateAfter4.snapshots.size)
    assertFalse("Oldest snapshot s1 should be pruned", stateAfter4.snapshots.any { it.id == s1.id })
    assertNull(BackupHistoryManager.getSnapshotFile(context, s1.id))
    assertNotNull(BackupHistoryManager.getSnapshotFile(context, s4.id))

    // Restore s2 with safety snapshot enabled -> creates pre-restore safety checkpoint of snap-v4-live!
    var beforeHookCalled = false
    val restoreRes = BackupHistoryManager.restoreSnapshot(
      context = context,
      snapshotId = s2.id,
      password = "pass-1234",
      saveSafetySnapshotBeforeRestore = true,
      onBeforeWhatsAppRestore = { beforeHookCalled = true },
    )
    assertTrue("Expected restore success but got $restoreRes", restoreRes is BackupOutcome.Success)
    assertTrue(beforeHookCalled)

    val layout = WhatsAppKeystoreManager.ensureStorageLayout(context)
    assertTrue(File(layout.authDir, "creds.json").readText().contains("snap-v2"))
    val afterRestoreState = BackupHistoryManager.getState(context)
    assertTrue(afterRestoreState.snapshots.any { it.isSafetySnapshot })

    // Verify deleteSnapshot cleans file and list
    assertTrue(BackupHistoryManager.deleteSnapshot(context, s3.id))
    assertNull(BackupHistoryManager.getSnapshotFile(context, s3.id))
  }
}
