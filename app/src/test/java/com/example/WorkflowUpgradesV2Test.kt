package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.FileServerEngine
import com.example.lanfilebox.GeminiAssistantManager
import com.example.lanfilebox.IpBlocklistManager
import com.example.lanfilebox.hub.HubLayoutPrefs
import com.example.ui.hub.HubClientsHistoryDialog
import com.example.ui.hub.HubFloatingAssistantOverlay
import com.example.ui.hub.HubPinPromptDialog
import com.example.ui.hub.ServerHubAssistantScreen
import com.example.ui.theme.LanFileBoxTheme
import java.io.File
import java.net.HttpURLConnection
import java.net.ServerSocket
import java.net.URL
import java.nio.charset.StandardCharsets
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkflowUpgradesV2Test {

  private lateinit var context: Context
  private lateinit var tempDir: File
  private var engine: FileServerEngine? = null

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    tempDir = File(context.cacheDir, "workflow_v2_${System.nanoTime()}").apply { mkdirs() }
    IpBlocklistManager.resetForTest(context)
    GeminiAssistantManager.clearPendingTokensForTest()
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    context.getSharedPreferences("lan_filebox_hub_layout", Context.MODE_PRIVATE).edit().clear().commit()
  }

  @After
  fun tearDown() {
    engine?.stop()
    engine = null
    IpBlocklistManager.resetForTest(context)
    GeminiAssistantManager.clearPendingTokensForTest()
    tempDir.deleteRecursively()
  }

  private fun httpGet(port: Int, path: String = "/"): Pair<Int, String> {
    val conn = URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection
    conn.requestMethod = "GET"
    conn.connectTimeout = 4_000
    conn.readTimeout = 4_000
    val code = conn.responseCode
    val stream = if (code in 200..399) conn.inputStream else conn.errorStream
    val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
    conn.disconnect()
    return code to body
  }

  @Test
  fun ipBlocklistManager_blocksPersistsNormalizesAndProtectsLoopback() {
    assertEquals("192.168.1.50", IpBlocklistManager.normalizeIp("::ffff:192.168.1.50"))
    assertEquals("192.168.1.50", IpBlocklistManager.normalizeIp(" 192.168.1.50 "))

    // Loopback addresses are never allowed in blocklist.
    val (loopOk, _) = IpBlocklistManager.blockIp(context, "127.0.0.1")
    assertFalse(loopOk)
    assertFalse(IpBlocklistManager.isBlocked(context, "127.0.0.1"))
    assertFalse(IpBlocklistManager.blockIp(context, "::1").first)

    // Invalid strings are rejected.
    assertFalse(IpBlocklistManager.blockIp(context, "not-an-ip").first)
    assertFalse(IpBlocklistManager.blockIp(context, "999.1.1.1").first)

    // Valid LAN IPv4 is blocked, normalized, persisted across fresh init, and unblockable.
    val (ok, _) = IpBlocklistManager.blockIp(context, "::ffff:192.168.1.77")
    assertTrue(ok)
    assertTrue(IpBlocklistManager.isBlocked(context, "192.168.1.77"))
    assertTrue(IpBlocklistManager.blockedIps.value.contains("192.168.1.77"))

    // Reload via fresh SharedPreferences init without clearing disk state
    val field = IpBlocklistManager::class.java.getDeclaredField("initialized")
    field.isAccessible = true
    field.setBoolean(IpBlocklistManager, false)
    assertTrue(IpBlocklistManager.isBlocked(context, "192.168.1.77"))

    val (unblockOk, _) = IpBlocklistManager.unblockIp(context, "192.168.1.77")
    assertTrue(unblockOk)
    assertFalse(IpBlocklistManager.isBlocked(context, "192.168.1.77"))
  }

  @Test
  fun fileServerEngine_rejectsBlockedIpWith403JsonAndAllowsAfterUnblock() {
    val port = ServerSocket(0).use { it.localPort }
    var currentlyBlocked = true
    val srv =
      FileServerEngine(
        rootDir = tempDir,
        port = port,
        onRootHtml = { "<html><body>OK</body></html>" },
        onListJson = { _, _ -> """{"ok":true,"items":[]}""" },
        onStatsJson = { """{"ok":true}""" },
        onDeletePost = { 200 to """{"ok":true}""" },
        onUploadPost = { _, _, _, _ -> 200 to """{"ok":true}""" },
        onCheckIpBlocked = { currentlyBlocked },
      )
    engine = srv
    srv.start()

    val (blockedCode, blockedBody) = httpGet(port, "/")
    assertEquals(403, blockedCode)
    val errJson = JSONObject(blockedBody)
    assertFalse(errJson.getBoolean("ok"))
    assertTrue(errJson.getString("error").contains("blocked by host"))

    currentlyBlocked = false
    val (allowedCode, allowedBody) = httpGet(port, "/")
    assertEquals(200, allowedCode)
    assertTrue(allowedBody.contains("OK"))
  }

  @Test
  fun serverPreferencesAndHubLayoutPrefs_biometricDefaultAndAssistantCardPresent() {
    val prefs = ServerPreferences(context)
    assertTrue(prefs.isBiometricUnlockEnabled())
    assertTrue(prefs.load().biometricUnlockEnabled)

    prefs.setBiometricUnlockEnabled(false)
    assertFalse(prefs.isBiometricUnlockEnabled())
    assertFalse(prefs.load().biometricUnlockEnabled)

    prefs.setBiometricUnlockEnabled(true)
    assertTrue(prefs.isBiometricUnlockEnabled())

    assertEquals(HubLayoutPrefs.CARD_BROWSE_FILES, HubLayoutPrefs.DEFAULT_ORDER.first())
    assertTrue(HubLayoutPrefs.CARD_ASSISTANT in HubLayoutPrefs.DEFAULT_ORDER)
    assertTrue(HubLayoutPrefs.CARD_ASSISTANT in HubLayoutPrefs.DEFAULT_PINNED)
  }

  @Test
  fun geminiAssistantManager_enforcesDisabledGateAcrossChatAndActions() {
    val prefs = ServerPreferences(context)
    prefs.setGeminiEnabled(false)
    val statsProvider = DeviceStatsProvider(context)

    val (chatCode, chatBody) = GeminiAssistantManager.handleChat(prefs, "hello", "[]", context)
    assertEquals(403, chatCode)
    assertFalse(JSONObject(chatBody).getBoolean("ok"))

    val (cmdCode, cmdBody) =
      GeminiAssistantManager.handleCommand(
        context = context,
        rootDir = tempDir,
        statsProvider = statsProvider,
        prefs = prefs,
        resolveSafe = { tempDir },
        prompt = "check storage",
      )
    assertEquals(403, cmdCode)
    assertFalse(JSONObject(cmdBody).getBoolean("ok"))
  }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WorkflowUpgradesV2UiTest {

  @get:Rule
  val composeRule = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun assistantScreen_disabledShowsSettingsBanner_andEnabledTogglesModes() {
    var openSettingsCount = 0
    var openFilesCount = 0
    var backCount = 0

    composeRule.setContent {
      LanFileBoxTheme(darkTheme = true, dynamicColor = false) {
        ServerHubAssistantScreen(
          isGeminiEnabled = false,
          activeRootDir = context.cacheDir,
          onOpenSettings = { openSettingsCount++ },
          onOpenFiles = { openFilesCount++ },
          onBackToHub = { backCount++ },
        )
      }
    }

    composeRule.onNodeWithTag("hub_assistant_screen").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_assistant_disabled_card").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_assistant_enable_settings").performClick()
    composeRule.onNodeWithTag("hub_assistant_open_files").performClick()
    composeRule.onNodeWithTag("hub_assistant_mode_chat").performClick()
    composeRule.onNodeWithTag("hub_assistant_mode_actions").performClick()
    composeRule.onNodeWithTag("hub_assistant_back").performClick()

    assertEquals(1, openSettingsCount)
    assertEquals(1, openFilesCount)
    assertEquals(1, backCount)
  }

  @Test
  fun floatingAssistantOverlay_opensDrawerAndRunsQuickActions() {
    var openedFiles = 0
    var openedFull = 0
    var toggledTorch = 0

    composeRule.setContent {
      LanFileBoxTheme(darkTheme = true, dynamicColor = false) {
        HubFloatingAssistantOverlay(
          isServerRunning = true,
          torchOn = false,
          isGeminiEnabled = false,
          activeRootDir = context.cacheDir,
          onToggleServer = {},
          onToggleTorch = { toggledTorch++ },
          onRingDevice = {},
          onOpenFiles = { openedFiles++ },
          onOpenFullAssistant = { openedFull++ },
        )
      }
    }

    composeRule.onNodeWithTag("hub_floating_assistant_button").assertIsDisplayed().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("hub_floating_assistant_drawer").assertIsDisplayed()

    composeRule.onNodeWithTag("hub_overlay_toggle_torch").performClick()
    composeRule.onNodeWithTag("hub_overlay_open_files").performClick()
    assertEquals(1, toggledTorch)
    assertEquals(1, openedFiles)

    composeRule.onNodeWithTag("hub_floating_assistant_button").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("hub_overlay_open_assistant").performClick()
    assertEquals(1, openedFull)
  }

  @Test
  fun clientsHistoryDialog_showsBlockedBadgeAndTogglesBlockCallback() {
    val now = System.currentTimeMillis()
    val client =
      ConnectedClientEntry(
        ip = "192.168.1.44",
        deviceLabel = "MacBook Pro",
        firstSeenMs = now - 5_000L,
        lastSeenMs = now - 1_000L,
        lastPath = "/api/list",
        requestCount = 12L,
        bytesServed = 4096L,
        isLoopback = false,
      )
    var toggledIp: String? = null
    var toggledBlock: Boolean? = null

    composeRule.setContent {
      LanFileBoxTheme(darkTheme = true, dynamicColor = false) {
        HubClientsHistoryDialog(
          activeConnections = 1,
          clients = listOf(client),
          blockedIps = setOf("192.168.1.44"),
          onToggleBlockIp = { ip, shouldBlock ->
            toggledIp = ip
            toggledBlock = shouldBlock
          },
          onClearHistory = {},
          onDismiss = {},
        )
      }
    }

    composeRule.onNodeWithTag("hub_clients_dialog").assertIsDisplayed()
    composeRule.onNodeWithText("BLOCKED").assertIsDisplayed()
    composeRule.onNodeWithTag("hub_client_block_192.168.1.44").performClick()

    assertEquals("192.168.1.44", toggledIp)
    assertEquals(false, toggledBlock)
  }

  @Test
  fun pinPromptDialog_rendersBiometricButtonWhenEnabledAndTriggersCallback() {
    var biometricClicked = 0
    composeRule.setContent {
      LanFileBoxTheme(darkTheme = true, dynamicColor = false) {
        HubPinPromptDialog(
          actionLabel = "Toggle Torch",
          errorMessage = null,
          canUseBiometric = true,
          onUseBiometric = { biometricClicked++ },
          onVerify = {},
          onDismiss = {},
        )
      }
    }

    composeRule.onNodeWithTag("hub_pin_biometric_button").assertIsDisplayed().performClick()
    assertEquals(1, biometricClicked)
  }
}
