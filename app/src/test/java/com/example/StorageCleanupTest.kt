package com.example

import com.example.lanfilebox.StorageCleanupAnalyzer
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

class StorageCleanupTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private fun makeVolume(
    id: String,
    label: String,
    type: StorageVolumeType,
    dir: File,
    writable: Boolean = true,
    readable: Boolean = true,
  ): StorageVolumeInfo {
    return StorageVolumeInfo(
      id = id,
      label = label,
      type = type,
      rootDir = dir,
      mountState = "mounted",
      isRemovable = type != StorageVolumeType.INTERNAL,
      writable = writable,
      totalBytes = 10_000L,
      freeBytes = 5_000L,
      usedBytes = 5_000L,
      usedPercent = 50,
      readable = readable,
      accessSource = "file",
    )
  }

  @Test
  fun scanMountedDrives_detectsCrossDriveDuplicatesAndIgnoresSameSizeDifferentContent() = runBlocking {
    val internalRoot = tempFolder.newFolder("internal_drive")
    val usbRoot = tempFolder.newFolder("usb_drive")

    val payload = ByteArray(10_240) { i -> (i % 97).toByte() }
    val differentSameSize = ByteArray(10_240) { i -> ((i * 7) % 97).toByte() }

    val origFile = File(internalRoot, "DCIM/photo.jpg").apply {
      parentFile?.mkdirs()
      writeBytes(payload)
      setLastModified(1_000_000L)
    }
    val dupSameDrive = File(internalRoot, "Downloads/photo (1).jpg").apply {
      parentFile?.mkdirs()
      writeBytes(payload)
      setLastModified(2_000_000L)
    }
    val dupUsb = File(usbRoot, "Backup/photo_backup.jpg").apply {
      parentFile?.mkdirs()
      writeBytes(payload)
      setLastModified(3_000_000L)
    }
    val uniqueSameSize = File(usbRoot, "Backup/other_same_size.jpg").apply {
      writeBytes(differentSameSize)
    }

    val volumes =
      listOf(
        makeVolume("internal", "Internal Storage", StorageVolumeType.INTERNAL, internalRoot),
        makeVolume("usb1", "USB Drive", StorageVolumeType.USB_OTG, usbRoot),
      )

    val scan = StorageCleanupAnalyzer.scanMountedDrives(volumes)

    assertEquals(2, scan.drives.size)
    assertEquals(4, scan.totalFilesScanned)
    assertEquals(1, scan.duplicateGroups.size)

    val group = scan.duplicateGroups.first()
    assertEquals(10_240L, group.sizeBytes)
    assertEquals(3, group.items.size)
    assertEquals(20_480L, group.maxReclaimableBytes)

    // Original internal non-copy file is suggested to keep
    assertEquals(origFile.absolutePath, group.items.first { it.isSuggestedKeep }.absolutePath)
    val paths = group.items.map { it.absolutePath }.toSet()
    assertTrue(dupSameDrive.absolutePath in paths)
    assertTrue(dupUsb.absolutePath in paths)
    assertFalse(uniqueSameSize.absolutePath in paths)
  }

  @Test
  fun scanMountedDrives_detectsEmptyFoldersAndNestedEmptyTreesWithoutFlaggingNonEmptyDirs() = runBlocking {
    val internalRoot = tempFolder.newFolder("internal_empty_check")
    val sdRoot = tempFolder.newFolder("sd_empty_check")

    val emptyLeaf = File(internalRoot, "EmptyLeaf").apply { mkdirs() }
    val nestedParent = File(internalRoot, "EmptyParent").apply { mkdirs() }
    val nestedChild = File(nestedParent, "EmptyChild").apply { mkdirs() }

    val nonEmptyParent = File(sdRoot, "Projects/Active").apply { mkdirs() }
    File(nonEmptyParent, "notes.txt").writeText("hello")
    val sdEmpty = File(sdRoot, "CacheTmp").apply { mkdirs() }

    val volumes =
      listOf(
        makeVolume("internal", "Internal Storage", StorageVolumeType.INTERNAL, internalRoot),
        makeVolume("sd1", "SD Card", StorageVolumeType.SD_CARD, sdRoot),
      )

    val scan = StorageCleanupAnalyzer.scanMountedDrives(volumes)
    val foundPaths = scan.emptyFolders.map { it.absolutePath }.toSet()

    assertTrue(emptyLeaf.absolutePath in foundPaths)
    assertTrue(nestedParent.absolutePath in foundPaths)
    assertTrue(nestedChild.absolutePath in foundPaths)
    assertTrue(sdEmpty.absolutePath in foundPaths)
    assertFalse(nonEmptyParent.absolutePath in foundPaths)
    assertFalse(nonEmptyParent.parentFile!!.absolutePath in foundPaths)

    val parentEntry = scan.emptyFolders.first { it.absolutePath == nestedParent.absolutePath }
    assertTrue(parentEntry.containsEmptySubfolders)
  }

  @Test
  fun executeCleanup_deletesSelectedDuplicatesAndEmptyFoldersWhileRespectingReadOnlyDrives() = runBlocking {
    val internalRoot = tempFolder.newFolder("cleanup_exec_internal")
    val readOnlyUsb = tempFolder.newFolder("cleanup_exec_ro_usb")

    val bytes = ByteArray(2048) { 42 }
    val keepFile = File(internalRoot, "doc.pdf").apply { writeBytes(bytes); setLastModified(1000L) }
    val deleteCopy = File(internalRoot, "doc (1).pdf").apply { writeBytes(bytes); setLastModified(2000L) }
    val readOnlyCopy = File(readOnlyUsb, "doc_ro.pdf").apply { writeBytes(bytes); setLastModified(3000L) }

    val emptyParent = File(internalRoot, "OldTemp/SubEmpty").apply { mkdirs() }.parentFile!!
    val nonEmptyGuard = File(internalRoot, "ProtectedDir").apply {
      mkdirs()
      File(this, "keep.txt").writeText("important")
    }

    val volumes =
      listOf(
        makeVolume("internal", "Internal Storage", StorageVolumeType.INTERNAL, internalRoot, writable = true),
        makeVolume("usb_ro", "Read-Only USB", StorageVolumeType.USB_OTG, readOnlyUsb, writable = false),
      )

    val scan = StorageCleanupAnalyzer.scanMountedDrives(volumes)
    val toDeleteFiles = scan.duplicateGroups.flatMap { it.items }.filter { !it.isSuggestedKeep }
    val result =
      StorageCleanupAnalyzer.executeCleanup(
        duplicateFilesToDelete = toDeleteFiles,
        emptyFoldersToDelete = scan.emptyFolders,
      )

    assertTrue(keepFile.exists())
    assertFalse(deleteCopy.exists())
    assertTrue(readOnlyCopy.exists())
    assertFalse(emptyParent.exists())
    assertTrue(nonEmptyGuard.exists())

    assertEquals(1, result.deletedFilesCount)
    assertEquals(2048L, result.reclaimedBytes)
    assertEquals(2, result.deletedFoldersCount)
    assertEquals(1, result.failedCount) // Read-Only USB copy skipped safely
  }
}
