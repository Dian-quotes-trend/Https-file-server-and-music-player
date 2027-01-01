package com.example

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.AudioFeedbackManager
import com.example.lanfilebox.AudioFeedbackSettings
import com.example.lanfilebox.AudioFeedbackType
import com.example.lanfilebox.FeatureSpotlightCatalog
import com.example.ui.AudioFeedbackSettingsCard
import com.example.ui.theme.ServerHubTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AudioFeedbackTest {

  @get:Rule val composeRule = createComposeRule()

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    context.getSharedPreferences("lan_filebox_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    AudioFeedbackManager.resetForTest(context)
  }

  @After
  fun tearDown() {
    AudioFeedbackManager.resetForTest(context)
  }

  @Test
  fun testProceduralSoundSynthesisGeneratesValidPcm() {
    AudioFeedbackType.entries.forEach { type ->
      val pcm = AudioFeedbackManager.synthesizeForTesting(type, volumeFraction = 0.8f)
      assertNotNull("PCM for $type should not be null", pcm)
      assertTrue("PCM for $type should have audio samples", pcm.isNotEmpty())

      // Verify samples are non-zero (contains actual synthesized waveform)
      val hasAudioEnergy = pcm.any { it != 0.toShort() }
      assertTrue("PCM for $type should contain audio wave data", hasAudioEnergy)
    }
  }

  @Test
  fun testVolumeScalingModulatesWaveformAmplitude() {
    val fullPcm = AudioFeedbackManager.synthesizeForTesting(AudioFeedbackType.FILE_UPLOAD_COMPLETE, volumeFraction = 1.0f)
    val halfPcm = AudioFeedbackManager.synthesizeForTesting(AudioFeedbackType.FILE_UPLOAD_COMPLETE, volumeFraction = 0.5f)
    val zeroPcm = AudioFeedbackManager.synthesizeForTesting(AudioFeedbackType.FILE_UPLOAD_COMPLETE, volumeFraction = 0.0f)

    assertEquals(fullPcm.size, halfPcm.size)
    assertEquals(fullPcm.size, zeroPcm.size)

    val maxFull = fullPcm.maxOf { kotlin.math.abs(it.toInt()) }
    val maxHalf = halfPcm.maxOf { kotlin.math.abs(it.toInt()) }
    val maxZero = zeroPcm.maxOf { kotlin.math.abs(it.toInt()) }

    assertTrue("Full volume should be louder than half volume", maxFull > maxHalf)
    assertEquals("Zero volume should be silent", 0, maxZero)
  }

  @Test
  fun testAudioFeedbackSettingsDefaultsAndGranularToggles() {
    val defaultSettings = AudioFeedbackSettings()
    assertTrue(defaultSettings.enabled)
    assertEquals(75, defaultSettings.volumePercent)
    assertEquals(0.75f, defaultSettings.volumeFraction, 0.01f)
    assertTrue(defaultSettings.uploadSoundEnabled)
    assertTrue(defaultSettings.downloadSoundEnabled)
    assertTrue(defaultSettings.connectionSoundEnabled)
    assertTrue(defaultSettings.serverStatusSoundEnabled)

    assertTrue(defaultSettings.isTypeEnabled(AudioFeedbackType.FILE_UPLOAD_COMPLETE))
    assertTrue(defaultSettings.isTypeEnabled(AudioFeedbackType.FILE_DOWNLOAD_COMPLETE))
    assertTrue(defaultSettings.isTypeEnabled(AudioFeedbackType.CLIENT_CONNECTED))
    assertTrue(defaultSettings.isTypeEnabled(AudioFeedbackType.CLIENT_DISCONNECTED))
    assertTrue(defaultSettings.isTypeEnabled(AudioFeedbackType.SERVER_STATUS))

    val uploadDisabled = defaultSettings.copy(uploadSoundEnabled = false)
    assertFalse(uploadDisabled.isTypeEnabled(AudioFeedbackType.FILE_UPLOAD_COMPLETE))
    assertTrue(uploadDisabled.isTypeEnabled(AudioFeedbackType.FILE_DOWNLOAD_COMPLETE))

    val masterDisabled = defaultSettings.copy(enabled = false)
    assertFalse(masterDisabled.isTypeEnabled(AudioFeedbackType.FILE_UPLOAD_COMPLETE))
    assertFalse(masterDisabled.isTypeEnabled(AudioFeedbackType.FILE_DOWNLOAD_COMPLETE))
    assertFalse(masterDisabled.isTypeEnabled(AudioFeedbackType.CLIENT_CONNECTED))
  }

  @Test
  fun testPreferencesPersistence() {
    val prefs = ServerPreferences(context)
    val custom =
      AudioFeedbackSettings(
        enabled = true,
        volumePercent = 45,
        uploadSoundEnabled = false,
        downloadSoundEnabled = true,
        connectionSoundEnabled = true,
        serverStatusSoundEnabled = false,
      )

    prefs.saveAudioFeedbackSettings(custom)
    val reloaded = prefs.getAudioFeedbackSettings()

    assertEquals(true, reloaded.enabled)
    assertEquals(45, reloaded.volumePercent)
    assertEquals(false, reloaded.uploadSoundEnabled)
    assertEquals(true, reloaded.downloadSoundEnabled)
    assertEquals(true, reloaded.connectionSoundEnabled)
    assertEquals(false, reloaded.serverStatusSoundEnabled)
  }

  @Test
  fun testSoundDispatchAndThrottling() {
    val dispatched = mutableListOf<AudioFeedbackType>()
    AudioFeedbackManager.onSoundDispatchedForTest = { dispatched.add(it) }

    // Test upload trigger
    AudioFeedbackManager.onFileUploadComplete(context)
    assertEquals(1, dispatched.size)
    assertEquals(AudioFeedbackType.FILE_UPLOAD_COMPLETE, dispatched[0])

    // Test download trigger
    AudioFeedbackManager.onFileDownloadComplete(context)
    assertEquals(2, dispatched.size)
    assertEquals(AudioFeedbackType.FILE_DOWNLOAD_COMPLETE, dispatched[1])

    // Test connection alert
    AudioFeedbackManager.onClientConnected(context, "192.168.1.55")
    assertEquals(3, dispatched.size)
    assertEquals(AudioFeedbackType.CLIENT_CONNECTED, dispatched[2])

    // Rapid second connection within throttle window is suppressed
    AudioFeedbackManager.onClientConnected(context, "192.168.1.99")
    assertEquals(3, dispatched.size)

    // Advance past 350ms throttle window; duplicate IP stays deduplicated, new IP plays
    org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(400))
    AudioFeedbackManager.onClientConnected(context, "192.168.1.55")
    assertEquals(3, dispatched.size)

    // New IP after throttle window triggers alert
    AudioFeedbackManager.onClientConnected(context, "192.168.1.100")
    assertEquals(4, dispatched.size)
    assertEquals(AudioFeedbackType.CLIENT_CONNECTED, dispatched[3])

    // Disconnect removes client
    AudioFeedbackManager.onClientDisconnected(context, "192.168.1.55")
    assertEquals(5, dispatched.size)
    assertEquals(AudioFeedbackType.CLIENT_DISCONNECTED, dispatched[4])

    // Server status trigger
    AudioFeedbackManager.onServerStatusChanged(context, running = true)
    assertEquals(6, dispatched.size)
    assertEquals(AudioFeedbackType.SERVER_STATUS, dispatched[5])
  }

  @Test
  fun testMutedMasterToggleSuppressesDispatchUnlessForcePreview() {
    val dispatched = mutableListOf<AudioFeedbackType>()
    AudioFeedbackManager.onSoundDispatchedForTest = { dispatched.add(it) }

    AudioFeedbackManager.updateSettings(context, AudioFeedbackSettings(enabled = false))

    // Regular events should not be dispatched
    AudioFeedbackManager.onFileUploadComplete(context)
    AudioFeedbackManager.onFileDownloadComplete(context)
    assertTrue("Disabled settings should suppress sound events", dispatched.isEmpty())

    // Force preview button should still play sample for user
    AudioFeedbackManager.play(context, AudioFeedbackType.FILE_UPLOAD_COMPLETE, forcePreview = true)
    assertEquals(1, dispatched.size)
    assertEquals(AudioFeedbackType.FILE_UPLOAD_COMPLETE, dispatched[0])
  }

  @Test
  fun testFeatureSpotlightSearchIncludesAudioFeedback() {
    val results = FeatureSpotlightCatalog.search("sound effects", includeGemini = true)
    assertFalse(results.isEmpty())
    assertTrue(results.any { it.id == "settings_audio_feedback" })

    val audioResults = FeatureSpotlightCatalog.search("audio feedback", includeGemini = true)
    assertFalse(audioResults.isEmpty())
    assertEquals("settings_audio_feedback", audioResults[0].id)
  }

  @Test
  fun testAudioFeedbackSettingsCardUiRendersAndToggles() {
    var toastShown: String? = null
    composeRule.setContent {
      ServerHubTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          AudioFeedbackSettingsCard(onShowMessage = { toastShown = it })
        }
      }
    }

    composeRule.onNodeWithTag("audio_feedback_settings_card").assertIsDisplayed()
    composeRule.onNodeWithTag("audio_feedback_master_toggle").assertIsDisplayed().assertIsOn()
    composeRule.onNodeWithTag("audio_feedback_volume_slider").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("audio_upload_sound_toggle").performScrollTo().assertIsDisplayed().assertIsOn()
    composeRule.onNodeWithTag("audio_download_sound_toggle").performScrollTo().assertIsDisplayed().assertIsOn()
    composeRule.onNodeWithTag("audio_connection_sound_toggle").performScrollTo().assertIsDisplayed().assertIsOn()
    composeRule.onNodeWithTag("audio_server_sound_toggle").performScrollTo().assertIsDisplayed().assertIsOn()

    // Test preview buttons are displayed and interactive
    val testDispatched = mutableListOf<AudioFeedbackType>()
    AudioFeedbackManager.onSoundDispatchedForTest = { testDispatched.add(it) }

    composeRule.onNodeWithTag("audio_test_upload_btn").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(testDispatched.contains(AudioFeedbackType.FILE_UPLOAD_COMPLETE))

    composeRule.onNodeWithTag("audio_test_download_btn").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(testDispatched.contains(AudioFeedbackType.FILE_DOWNLOAD_COMPLETE))

    composeRule.onNodeWithTag("audio_test_connection_btn").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(testDispatched.contains(AudioFeedbackType.CLIENT_CONNECTED))

    composeRule.onNodeWithTag("audio_test_server_btn").performScrollTo().assertIsDisplayed().performClick()
    assertTrue(testDispatched.contains(AudioFeedbackType.SERVER_STATUS))

    // Toggle master switch off
    composeRule.onNodeWithTag("audio_feedback_master_toggle").performScrollTo().performClick()
    assertFalse(AudioFeedbackManager.currentSettings().enabled)
    assertEquals("Sound effects muted", toastShown)
    composeRule.onNodeWithTag("audio_feedback_master_toggle").assertIsOff()
  }
}
