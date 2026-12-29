package com.example

import com.example.lanfilebox.RecycleBinManager
import com.example.lanfilebox.RecycleBinOpResult
import com.example.lanfilebox.RecycleBinSupport
import com.example.lanfilebox.StorageCleanupAnalyzer
import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.StorageVolumeInfo
import com.example.lanfilebox.StorageVolumeType
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecycleBinManagerTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun mountedVolume(root: File, writable: Boolean = true, accessSource: String = "file", mountState: String = "mounted"): StorageVolumeInfo {
    return StorageVolumeInfo(
      id = "internal",
      label = "Internal Storage",
      type = StorageVolumeType.INTERNAL,
      rootDir = root,
      mountState = mountState,
      isRemovable = false,
      writable = writable,
      totalBytes = 1_000_000L,
      freeBytes = 500_000L,
      usedBytes = 500_000L,
      usedPercent = 50,
      readable = mountState != "detached",
      accessSource = accessSource,
      treeUri = if (accessSource == "saf") "content://com.android.externalstorage.documents/tree/primary%3AUSB" else null,
      hasSafGrant = accessSource == "saf",
    )
  }

  @Test
  fun moveToTrash_andRestore_preservesContentAndFolderStructure() {
    val root = tempFolder.newFolder("vol")
    val docsDir = File(root, "Docs").apply { mkdirs() }
    val sample = File(docsDir, "report.txt").apply { writeText("quarterly metrics") }
    val vol = mountedVolume(root)

    val moveRes = RecycleBinManager.moveToTrash(vol, "/Docs/report.txt", retentionDays = 14, nowMs = 1_000_000L)
    assertTrue(moveRes is RecycleBinOpResult.Moved)
    assertFalse("Original file should be moved out", sample.exists())

    val usage = RecycleBinManager.calculateUsage(listOf(vol))
    assertEquals(1, usage.itemCount)
    assertTrue(usage.totalBytes >= "quarterly metrics".length.toLong())

    val entries = StorageOperations.listEntries(root, root, "")
    assertFalse("Recycle bin dir must be hidden from directory listings", entries.any { it.name == RecycleBinManager.TRASH_DIR_NAME })

    val itemId = (moveRes as RecycleBinOpResult.Moved).item.id
    val restoreRes = RecycleBinManager.restoreItem(itemId, listOf(vol), renameOnConflict = false)
    assertTrue(restoreRes is RecycleBinOpResult.Restored)
    assertTrue("File should be restored at original path", sample.exists())
    assertEquals("quarterly metrics", sample.readText())
    assertEquals(0, RecycleBinManager.listTrashItems(listOf(vol)).size)
  }

  @Test
  fun restore_conflictAutoRenamesWhenRequestedAndRejectsWhenStrict() {
    val root = tempFolder.newFolder("vol_conflict")
    val original = File(root, "notes.md").apply { writeText("v1 trashed") }
    val vol = mountedVolume(root)

    val moved = RecycleBinManager.moveToTrash(vol, "/notes.md") as RecycleBinOpResult.Moved
    // Create a newer file at the same original path
    original.writeText("v2 live")

    val strictRes = RecycleBinManager.restoreItem(moved.item.id, listOf(vol), renameOnConflict = false)
    assertTrue(strictRes is RecycleBinOpResult.Failure)
    assertEquals("v2 live", original.readText())

    val autoRes = RecycleBinManager.restoreItem(moved.item.id, listOf(vol), renameOnConflict = true)
    assertTrue(autoRes is RecycleBinOpResult.Restored)
    val restored = autoRes as RecycleBinOpResult.Restored
    assertTrue(restored.renamedOnConflict)
    assertEquals("v2 live", original.readText())
    assertEquals("v1 trashed", restored.restoredFile.readText())
  }

  @Test
  fun unsupportedSafAndReadOnlyVolumes_neverDeleteOriginals() {
    val safRoot = tempFolder.newFolder("saf_vol")
    val safFile = File(safRoot, "important.bin").apply { writeText("keep me") }
    val safVol = mountedVolume(safRoot, writable = true, accessSource = "saf")

    val support = RecycleBinManager.canUseRecycleBin(safVol)
    assertTrue(support is RecycleBinSupport.Unsupported)

    val failSaf = RecycleBinManager.moveToTrash(safVol, "/important.bin")
    assertTrue(failSaf is RecycleBinOpResult.Failure)
    assertTrue("Original file must NOT be deleted when trash move is unsupported", safFile.exists())

    val roVol = mountedVolume(safRoot, writable = false, accessSource = "file")
    val failRo = RecycleBinManager.moveToTrash(roVol, "/important.bin")
    assertTrue(failRo is RecycleBinOpResult.Failure)
    assertTrue("Original file must NOT be deleted on read-only drive", safFile.exists())
  }

  @Test
  fun protectedPaths_whatsappAuthAndTlsKeys_blockedFromTrashAndCleanup() = runBlocking {
    val root = tempFolder.newFolder("protected_vol")
    val waAuthDir = File(root, "wa_auth").apply { mkdirs() }
    val creds = File(waAuthDir, "creds.json").apply { writeText("{\"secret\":true}") }
    val tlsDir = File(root, "lan_filebox_tls").apply { mkdirs() }
    val privKey = File(tlsDir, "server_key.pem").apply { writeText("PRIVATE KEY") }
    val dupA = File(root, "copy1.dat").apply { writeText("same bytes") }
    val dupB = File(root, "copy2.dat").apply { writeText("same bytes") }
    val vol = mountedVolume(root)

    assertTrue(RecycleBinManager.isProtectedPath(creds))
    assertTrue(RecycleBinManager.isProtectedPath(privKey))

    val resCreds = RecycleBinManager.moveToTrash(vol, "/wa_auth/creds.json")
    assertTrue(resCreds is RecycleBinOpResult.Failure)
    assertTrue(creds.exists())

    val resKey = RecycleBinManager.moveToTrash(vol, "/lan_filebox_tls/server_key.pem")
    assertTrue(resKey is RecycleBinOpResult.Failure)
    assertTrue(privKey.exists())

    // Trash a normal file and ensure StorageCleanupAnalyzer excludes trash + protected dirs
    val trashRes = RecycleBinManager.moveToTrash(vol, "/copy2.dat")
    assertTrue(trashRes is RecycleBinOpResult.Moved)

    val scan = StorageCleanupAnalyzer.scanMountedDrives(listOf(vol))
    val allPaths = scan.duplicateGroups.flatMap { g -> g.items.map { it.relPath } }
    assertFalse(allPaths.any { it.contains("wa_auth") || it.contains(RecycleBinManager.TRASH_DIR_NAME) || it.contains("lan_filebox_tls") })
    assertTrue(dupA.exists())
    assertFalse(dupB.exists())
  }

  @Test
  fun retentionPurge_andEmptyBin_cleanOnlyExpiredOrConfirmed() {
    val root = tempFolder.newFolder("purge_vol")
    val oldFile = File(root, "old.txt").apply { writeText("old data") }
    val freshFile = File(root, "fresh.txt").apply { writeText("fresh data") }
    val vol = mountedVolume(root)

    val t0 = 10_000_000L
    RecycleBinManager.moveToTrash(vol, "/old.txt", retentionDays = 7, nowMs = t0)
    RecycleBinManager.moveToTrash(vol, "/fresh.txt", retentionDays = 30, nowMs = t0)
    assertFalse(oldFile.exists())
    assertFalse(freshFile.exists())

    // Advance 10 days: 7d item expires, 30d item remains
    val purge = RecycleBinManager.purgeExpired(listOf(vol), nowMs = t0 + 10L * 86_400_000L)
    assertEquals(1, purge.removedCount)
    val remaining = RecycleBinManager.listTrashItems(listOf(vol))
    assertEquals(1, remaining.size)
    assertEquals("fresh.txt", remaining.first().name)

    val emptied = RecycleBinManager.emptyBin(listOf(vol))
    assertEquals(1, emptied.removedCount)
    assertEquals(0, RecycleBinManager.listTrashItems(listOf(vol)).size)
  }
}
