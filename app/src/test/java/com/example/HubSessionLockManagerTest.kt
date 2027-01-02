package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.lanfilebox.hub.HubSessionLockManager
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HubSessionLockManagerTest {

  private lateinit var context: Context

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    HubSessionLockManager.resetForTest(context)
  }

  @After
  fun tearDown() {
    HubSessionLockManager.resetForTest(context)
  }

  @Test
  fun firstLaunchLocked_thenUnlockedAcrossActions_until30sHubClosed() {
    var fakeElapsed = 1_000_000L
    HubSessionLockManager.clockElapsedMs = { fakeElapsed }
    val epoch = 2L

    // First launch requires unlock
    assertFalse(HubSessionLockManager.isUnlocked(context, epoch))
    assertFalse(HubSessionLockManager.onHubResumed(context, epoch))

    // User unlocks once -> stays unlocked for any function/mini-app
    HubSessionLockManager.markUnlocked(context, epoch)
    assertTrue(HubSessionLockManager.isUnlocked(context, epoch))

    // Brief exit (10 seconds closed) stays unlocked
    HubSessionLockManager.onHubClosedOrStopped(context)
    fakeElapsed += 10_000L
    assertTrue(HubSessionLockManager.onHubResumed(context, epoch))

    // Closed >= 30 seconds locks automatically
    HubSessionLockManager.onHubClosedOrStopped(context)
    fakeElapsed += HubSessionLockManager.INACTIVITY_TIMEOUT_MS
    assertFalse(HubSessionLockManager.onHubResumed(context, epoch))
    assertFalse(HubSessionLockManager.isUnlocked(context, epoch))
  }

  @Test
  fun screenOffFor30s_expiresUnlockSession_evenIfHubNotStopped() {
    var fakeElapsed = 5_000_000L
    HubSessionLockManager.clockElapsedMs = { fakeElapsed }
    val epoch = 4L

    HubSessionLockManager.markUnlocked(context, epoch)
    assertTrue(HubSessionLockManager.isUnlocked(context, epoch))

    // Screen turns off and back on within 15s -> stays unlocked
    HubSessionLockManager.onScreenOff(context)
    fakeElapsed += 15_000L
    assertTrue(HubSessionLockManager.onScreenOn(context, epoch))

    // Screen turns off for >= 30s -> requires PIN/biometrics again
    HubSessionLockManager.onScreenOff(context)
    fakeElapsed += 31_000L
    assertFalse(HubSessionLockManager.onScreenOn(context, epoch))
    assertFalse(HubSessionLockManager.isUnlocked(context, epoch))
  }

  @Test
  fun authEpochChangeOrNewProcessPid_relocksSession() {
    var fakeElapsed = 2_000_000L
    var pid = 1001
    HubSessionLockManager.clockElapsedMs = { fakeElapsed }
    HubSessionLockManager.processPidProvider = { pid }

    HubSessionLockManager.markUnlocked(context, currentAuthEpoch = 1L)
    assertTrue(HubSessionLockManager.isUnlocked(context, currentAuthEpoch = 1L))

    // Auth epoch change (e.g. PIN rotated) relocks
    assertFalse(HubSessionLockManager.isUnlocked(context, currentAuthEpoch = 2L))

    // Fresh unlock in pid 1001, then simulated process restart (pid 2002) relocks
    HubSessionLockManager.markUnlocked(context, currentAuthEpoch = 2L)
    pid = 2002
    assertFalse(HubSessionLockManager.isUnlocked(context, currentAuthEpoch = 2L))
  }
}
