package com.example

import com.example.lanfilebox.StorageOperations
import com.example.lanfilebox.WebUiTemplate
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TextEditorBackendTest {

  private lateinit var rootDir: File
  private lateinit var outsideDir: File

  @Before
  fun setUp() {
    rootDir = Files.createTempDirectory("lfb_text_root_").toFile()
    outsideDir = Files.createTempDirectory("lfb_text_outside_").toFile()
  }

  @After
  fun tearDown() {
    rootDir.deleteRecursively()
    outsideDir.deleteRecursively()
  }

  @Test
  fun readTextFile_returnsEscapedUtf8PayloadForValidFile() {
    val content = "Line 1 \"quoted\" \\ slash\n<script>alert('xss')</script>\nUnicode: café 🚀"
    val file = File(rootDir, "notes.txt").apply { writeText(content, StandardCharsets.UTF_8) }

    val (code, json) = StorageOperations.readTextFile(rootDir, file)
    assertEquals(200, code)
    val obj = JSONObject(json)
    assertTrue(obj.getBoolean("ok"))
    assertEquals("notes.txt", obj.getString("name"))
    assertEquals("/notes.txt", obj.getString("path"))
    assertEquals(content, obj.getString("content"))
    assertEquals(content.toByteArray(StandardCharsets.UTF_8).size, obj.getInt("size"))
  }

  @Test
  fun readTextFile_rejectsMissingDirectoryTraversalOversizedAndBinary() {
    val missing = File(rootDir, "missing.txt")
    assertEquals(404, StorageOperations.readTextFile(rootDir, missing).first)

    val folder = File(rootDir, "docs").apply { mkdirs() }
    assertEquals(400, StorageOperations.readTextFile(rootDir, folder).first)

    assertEquals(403, StorageOperations.readTextFile(rootDir, null).first)
    val outsideFile = File(outsideDir, "secret.txt").apply { writeText("nope") }
    assertEquals(403, StorageOperations.readTextFile(rootDir, outsideFile).first)

    val bigFile = File(rootDir, "big.txt").apply { writeText("a".repeat(200)) }
    assertEquals(413, StorageOperations.readTextFile(rootDir, bigFile, maxBytes = 64).first)

    val binFile = File(rootDir, "bin.dat").apply { writeBytes(byteArrayOf(0x41, 0x00, 0x42)) }
    assertEquals(415, StorageOperations.readTextFile(rootDir, binFile).first)
  }

  @Test
  fun writeTextFile_createsUpdatesAndPreventsDuplicateCreate() {
    val (createCode, createJson) = StorageOperations.writeTextFile(
      rootDir = rootDir,
      parentDir = rootDir,
      fileName = "todo.md",
      content = "- Item 1\n- Item 2",
      createOnly = true,
    )
    assertEquals(200, createCode)
    val createdObj = JSONObject(createJson)
    assertTrue(createdObj.getBoolean("ok"))
    assertTrue(createdObj.getBoolean("created"))
    assertEquals("todo.md", createdObj.getString("name"))
    assertEquals("/todo.md", createdObj.getString("path"))
    assertEquals("- Item 1\n- Item 2", File(rootDir, "todo.md").readText(StandardCharsets.UTF_8))

    // Duplicate create must fail with 409 Conflict
    val (dupCode, _) = StorageOperations.writeTextFile(
      rootDir = rootDir,
      parentDir = rootDir,
      fileName = "todo.md",
      content = "overwrite?",
      createOnly = true,
    )
    assertEquals(409, dupCode)
    assertEquals("- Item 1\n- Item 2", File(rootDir, "todo.md").readText(StandardCharsets.UTF_8))

    // Update existing file with createOnly = false
    val (saveCode, saveJson) = StorageOperations.writeTextFile(
      rootDir = rootDir,
      parentDir = rootDir,
      fileName = "todo.md",
      content = "- Updated \"item\" \\ done\n",
      createOnly = false,
    )
    assertEquals(200, saveCode)
    val savedObj = JSONObject(saveJson)
    assertTrue(savedObj.getBoolean("ok"))
    assertFalse(savedObj.getBoolean("created"))
    assertEquals("- Updated \"item\" \\ done\n", File(rootDir, "todo.md").readText(StandardCharsets.UTF_8))

    // Ensure no temp files linger after save
    val tempFiles = rootDir.listFiles()?.filter { it.name.startsWith(".lfb_edit_") }.orEmpty()
    assertTrue("No temporary editor files should remain", tempFiles.isEmpty())
  }

  @Test
  fun writeTextFile_validatesNamesBoundariesSizeAndDirectoryConflicts() {
    assertEquals(403, StorageOperations.writeTextFile(rootDir, null, "a.txt", "hi", true).first)
    assertEquals(403, StorageOperations.writeTextFile(rootDir, outsideDir, "a.txt", "hi", true).first)

    listOf("", "   ", ".", "..", "../evil.txt", "sub/file.txt", "sub\\file.txt").forEach { badName ->
      assertEquals(
        "Expected 400 for invalid name: '$badName'",
        400,
        StorageOperations.writeTextFile(rootDir, rootDir, badName, "hi", true).first,
      )
    }

    assertEquals(
      413,
      StorageOperations.writeTextFile(rootDir, rootDir, "huge.txt", "x".repeat(100), true, maxBytes = 50).first,
    )

    File(rootDir, "myfolder").mkdirs()
    assertEquals(
      409,
      StorageOperations.writeTextFile(rootDir, rootDir, "myfolder", "oops", false).first,
    )
  }

  @Test
  fun webUiTemplate_includesTextEditorControlsWithStrictEs5() {
    val html = WebUiTemplate.buildHtml(
      currentPath = "/",
      batteryPercent = 90,
      isCharging = true,
      usedText = "5 GB",
      totalText = "64 GB",
      freeText = "59 GB",
      usedPercent = 8,
      initialItemsJson = "[]",
    )
    assertTrue(html.contains("id=\"newTextFileBtn\""))
    assertTrue(html.contains("id=\"viewerEditBtn\""))
    assertTrue(html.contains("id=\"textEditorModal\""))
    assertTrue(html.contains("id=\"textEditorTextarea\""))
    assertTrue(html.contains("id=\"textEditorSaveBtn\""))
    assertTrue(html.contains("id=\"textEditorGutter\""))
    assertTrue(html.contains("id=\"textEditorHighlight\""))
    assertTrue(html.contains("id=\"textEditorLangBadge\""))
    assertTrue(html.contains("id=\"textEditorFindBar\""))
    assertTrue(html.contains("id=\"batchSelectFilesBtn\""))
    assertTrue(html.contains("id=\"batchShareBtn\""))
    assertTrue(html.contains("/api/text"))
    assertTrue(html.contains("openNewTextFileEditor"))
    assertTrue(html.contains("openTextFileEditor"))
    assertTrue(html.contains("saveTextEditorFile"))
    assertTrue(html.contains("tokenizeCodeToHtml"))

    val scriptPart = html.substringAfter("<script>").substringBefore("</script>")
    assertFalse("Must not use const in ES5 script", scriptPart.contains("const "))
    assertFalse("Must not use let in ES5 script", scriptPart.contains("let "))
    assertFalse("Must not use arrow functions in ES5 script", scriptPart.contains("=>"))
    assertFalse("Must not use fetch() in ES5 script", scriptPart.contains("fetch("))
  }
}
