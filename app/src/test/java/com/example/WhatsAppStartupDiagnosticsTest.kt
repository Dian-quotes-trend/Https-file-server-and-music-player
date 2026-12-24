package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.whatsapp.EngineInstallState
import com.example.lanfilebox.whatsapp.StartupCrashPhase
import com.example.lanfilebox.whatsapp.StartupStage
import com.example.lanfilebox.whatsapp.WhatsAppApiClient
import com.example.lanfilebox.whatsapp.WhatsAppEngineManager
import com.example.lanfilebox.whatsapp.WhatsAppNodeBridge
import com.example.lanfilebox.whatsapp.WhatsAppProxyHandler
import com.example.lanfilebox.whatsapp.WhatsAppStartupDiagnostics
import java.io.File
import org.json.JSONObject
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
@Config(sdk = [35])
class WhatsAppStartupDiagnosticsTest {
  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    WhatsAppStartupDiagnostics.resetForTest(context)
    WhatsAppEngineManager.resetForTest()
    WhatsAppNodeBridge.resetForTest()
    WhatsAppApiClient.resetForTest()
  }

  @After
  fun tearDown() {
    WhatsAppStartupDiagnostics.resetForTest(context)
    WhatsAppEngineManager.resetForTest()
    WhatsAppNodeBridge.resetForTest()
    WhatsAppApiClient.resetForTest()
  }

  @Test
  fun classifyPhase_distinguishesEveryStartupStage() {
    assertEquals(
      StartupCrashPhase.FOREGROUND_SERVICE,
      WhatsAppStartupDiagnostics.classifyPhase(StartupStage.FGS_START_FOREGROUND_OK, ""),
    )
    assertEquals(
      StartupCrashPhase.BEFORE_JNI,
      WhatsAppStartupDiagnostics.classifyPhase(StartupStage.LOAD_LIBNODE_BEGIN, ""),
    )
    assertEquals(
      StartupCrashPhase.INSIDE_JNI_OR_NODE_START,
      WhatsAppStartupDiagnostics.classifyPhase(StartupStage.JNI_START_NODE_BEGIN, ""),
    )
    assertEquals(
      StartupCrashPhase.TOOLKIT_INIT,
      WhatsAppStartupDiagnostics.classifyPhase(
        StartupStage.JNI_START_NODE_BEGIN,
        "[2026-12-23T00:00:00Z] JS_ENTRY_LOADED\n[2026-12-23T00:00:00Z] JS_REQUIRE_CONFIG",
      ),
    )
    assertEquals(
      StartupCrashPhase.HTTP_BIND,
      WhatsAppStartupDiagnostics.classifyPhase(
        StartupStage.JNI_START_NODE_BEGIN,
        "[2026-12-23T00:00:00Z] JS_ENTRY_LOADED\n[2026-12-23T00:00:00Z] JS_LISTEN_BEGIN",
      ),
    )
    assertEquals(
      StartupCrashPhase.BAILEYS_START,
      WhatsAppStartupDiagnostics.classifyPhase(
        StartupStage.JNI_START_NODE_BEGIN,
        "[2026-12-23T00:00:00Z] JS_LISTEN_OK\n[2026-12-23T00:00:00Z] JS_WA_START_BEGIN",
      ),
    )
    assertEquals(
      StartupCrashPhase.HEALTH_CHECK,
      WhatsAppStartupDiagnostics.classifyPhase(
        StartupStage.HEALTH_CHECK_BEGIN,
        "[2026-12-23T00:00:00Z] JS_LISTEN_OK",
      ),
    )
  }

  @Test
  fun inspectPreviousRun_doesNotFalselyFlagCrashWhileSameProcessIsBooting() {
    WhatsAppStartupDiagnostics.testCurrentPidOverride = 4242
    WhatsAppStartupDiagnostics.beginAttempt(context, "active_boot")
    WhatsAppStartupDiagnostics.markStage(context, StartupStage.JNI_START_NODE_BEGIN, "port=38411")

    // Polling /api/wa/engine/info or calling initialize() from the SAME process must NOT latch a crash.
    assertNull(WhatsAppStartupDiagnostics.inspectPreviousRun(context))
    assertFalse(WhatsAppStartupDiagnostics.isCrashLatched(context))
    val snap = WhatsAppEngineManager.initialize(context)
    assertFalse(snap.errorCode == "STARTUP_CRASH")
    assertNull(snap.lastCrashReport)
  }

  @Test
  fun inspectPreviousRun_recoversAbruptNativeAbortAndClearsInProgressLatch() {
    WhatsAppStartupDiagnostics.testCurrentPidOverride = 1001
    WhatsAppStartupDiagnostics.beginAttempt(context, "test_install")
    WhatsAppStartupDiagnostics.markStage(context, StartupStage.LOAD_LIBNODE_OK)
    WhatsAppStartupDiagnostics.markStage(context, StartupStage.JNI_START_NODE_BEGIN, "port=38411")
    // Simulate a new OS process launching after PID 1001 aborted natively.
    WhatsAppStartupDiagnostics.testCurrentPidOverride = 2002
    WhatsAppStartupDiagnostics.testExitInfoOverride = {
      WhatsAppStartupDiagnostics.ExitInfoSummary(
        reason = "REASON_CRASH_NATIVE",
        status = 6,
        description = "SIGABRT in libnode.so",
        timestampMs = System.currentTimeMillis(),
        tombstoneExcerpt = "signal 6 (SIGABRT) in /data/app/lib/arm64/libnode.so",
      )
    }

    val recovered = WhatsAppStartupDiagnostics.inspectPreviousRun(context)
    assertNotNull(recovered)
    assertTrue(recovered!!.detected)
    assertEquals(StartupCrashPhase.INSIDE_JNI_OR_NODE_START, recovered.phase)
    assertEquals(StartupStage.JNI_START_NODE_BEGIN, recovered.lastStage)
    assertEquals("REASON_CRASH_NATIVE", recovered.exitReason)
    assertEquals(6, recovered.exitStatus)
    assertTrue(recovered.summaryLine().contains("SIGABRT"))
    assertTrue(recovered.formatForUser().contains("Inside JNI / node::Start"))
    assertTrue(WhatsAppStartupDiagnostics.isCrashLatched(context))

    // EngineManager.initialize() surfaces the recovered crash instead of looping or claiming READY.
    val snap = WhatsAppEngineManager.initialize(context)
    assertEquals(EngineInstallState.INSTALLATION_FAILED, snap.state)
    assertEquals("STARTUP_CRASH", snap.errorCode)
    assertTrue(snap.canRetry)
    assertNotNull(snap.lastCrashReport)

    val (code, body) = WhatsAppProxyHandler.handleApi(context, "GET", "/api/wa/engine/info", emptyMap(), "")
    assertEquals(200, code)
    val info = JSONObject(body)
    assertEquals("INSIDE_JNI_OR_NODE_START", info.getJSONObject("lastCrashReport").getString("phase"))

    // Dismiss clears the persisted crash report cleanly.
    WhatsAppEngineManager.dismissCrashReport(context)
    assertFalse(WhatsAppStartupDiagnostics.isCrashLatched(context))
    assertNull(WhatsAppStartupDiagnostics.getLastCrashReport(context))
  }

  @Test
  fun inspectPreviousRun_surfacesJsLastErrorWithoutCrashing() {
    WhatsAppStartupDiagnostics.testCurrentPidOverride = 3003
    WhatsAppStartupDiagnostics.beginAttempt(context, "test_js_fatal")
    WhatsAppStartupDiagnostics.markStage(context, StartupStage.JNI_START_NODE_BEGIN)
    WhatsAppStartupDiagnostics.testCurrentPidOverride = 4004
    WhatsAppStartupDiagnostics.jsTraceLogFile(context).writeText(
      "[2026-12-23T00:00:00Z] JS_ENTRY_LOADED: node=v22.14.0\n[2026-12-23T00:00:00Z] JS_LISTEN_BEGIN: 127.0.0.1:38411\n"
    )
    WhatsAppStartupDiagnostics.jsLastErrorFile(context).writeText(
      JSONObject()
        .put("stage", "JS_FATAL_ERROR")
        .put("message", "EADDRINUSE: address already in use 127.0.0.1:38411")
        .put("stack", "Error: EADDRINUSE")
        .toString()
    )

    val report = WhatsAppStartupDiagnostics.inspectPreviousRun(context)
    assertNotNull(report)
    assertEquals(StartupCrashPhase.HTTP_BIND, report!!.phase)
    assertTrue(report.jsLastError.contains("EADDRINUSE"))
  }

  @Test
  fun extractReadableTraceExcerpt_handlesBinaryProtobufTombstoneBytes() {
    val raw = byteArrayOf(0x0A, 0x05, 0x01, 0x02) +
      "backtrace: #00 pc 001234 libnode.so".toByteArray() +
      byteArrayOf(0x00, 0xFF.toByte(), 0x10) +
      "signal 11 (SIGSEGV)".toByteArray()
    val excerpt = WhatsAppStartupDiagnostics.extractReadableTraceExcerpt(raw, raw.size)
    assertTrue(excerpt.contains("libnode.so"))
    assertTrue(excerpt.contains("SIGSEGV"))
  }

  @Test
  fun launchIfAvailable_handlesHealthyExitAndJsErrorWithoutUncaughtCrash() {
    val tmpDir = java.nio.file.Files.createTempDirectory("wa_diag_").toFile()
    try {
      File(tmpDir, "libnode.so").writeBytes(byteArrayOf(1, 2, 3))
      File(tmpDir, "libwa_node_bridge.so").writeBytes(byteArrayOf(4, 5, 6))
      val engineModules = File(context.filesDir, "whatsapp/engine/node_modules/@whiskeysockets/baileys").apply { mkdirs() }
      assertTrue(engineModules.exists())
      val engineDir = File(context.filesDir, "whatsapp/engine").apply { mkdirs() }
      File(engineDir, "android-entry.js").writeText("'use strict';")
      File(engineDir, "src").mkdirs()
      File(engineDir, "src/config.js").writeText("'use strict';")
      File(context.filesDir, "whatsapp/config").apply { mkdirs() }.let {
        File(it, "engine_extracted_v4").writeText("ok")
      }

      val appInfo = context.applicationInfo
      val origNative = appInfo.nativeLibraryDir
      try {
        appInfo.nativeLibraryDir = tmpDir.absolutePath
        WhatsAppNodeBridge.testSupportedAbisOverride = arrayOf("arm64-v8a")
        // Verify a Throwable thrown from nativeStartNode is contained safely on the worker thread.
        val bridgeField = WhatsAppNodeBridge::class.java.getDeclaredField("bridgeLoaded").apply { isAccessible = true }
        bridgeField.setBoolean(WhatsAppNodeBridge, true)
        WhatsAppNodeBridge.testNativeStartOverride = { _, _, _, _, _ ->
          throw UnsatisfiedLinkError("simulated JNI symbol mismatch")
        }

        val (ok, _) = WhatsAppNodeBridge.launchIfAvailable(context, 38411, "test-key")
        assertTrue(ok)
        val deadline = System.currentTimeMillis() + 3_000L
        while (WhatsAppNodeBridge.isEngineThreadActive() && System.currentTimeMillis() < deadline) {
          Thread.sleep(25L)
        }
        assertFalse("Worker thread must clear started flag on failure", WhatsAppNodeBridge.isEngineThreadActive())
        assertEquals("error", WhatsAppApiClient.state.value.engineState)
        assertTrue(WhatsAppApiClient.state.value.lastError.contains("UnsatisfiedLinkError"))
        val report = WhatsAppStartupDiagnostics.getLastCrashReport(context)
        assertNotNull(report)
        assertEquals(StartupCrashPhase.INSIDE_JNI_OR_NODE_START, report!!.phase)
        assertTrue(report.javaError.contains("simulated JNI symbol mismatch"))
      } finally {
        appInfo.nativeLibraryDir = origNative
      }
    } finally {
      tmpDir.deleteRecursively()
    }
  }
}
