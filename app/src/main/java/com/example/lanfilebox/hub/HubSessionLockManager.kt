package com.example.lanfilebox.hub

import android.content.Context
import android.os.Process
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Session-scoped Hub lock tracker:
 * - Requires PIN / Biometrics on first launch of the Hub.
 * - While unlocked, all Hub features, actions, and mini-apps stay accessible without re-prompting.
 * - Automatically expires the unlocked session after [INACTIVITY_TIMEOUT_MS] (30s) when the Hub
 *   is closed/backgrounded or when the device screen is turned off.
 */
object HubSessionLockManager {

  const val INACTIVITY_TIMEOUT_MS = 30_000L

  private const val PREFS_NAME = "lan_filebox_hub_session_lock"
  private const val KEY_UNLOCKED = "unlocked"
  private const val KEY_AUTH_EPOCH = "auth_epoch"
  private const val KEY_PROCESS_PID = "process_pid"
  private const val KEY_HUB_CLOSED_ELAPSED_MS = "hub_closed_elapsed_ms"
  private const val KEY_SCREEN_OFF_ELAPSED_MS = "screen_off_elapsed_ms"

  @Volatile
  internal var clockElapsedMs: () -> Long = { SystemClock.elapsedRealtime() }

  @Volatile
  internal var processPidProvider: () -> Int = { Process.myPid() }

  private val _stateVersion = MutableStateFlow(0L)
  val stateVersion: StateFlow<Long> = _stateVersion.asStateFlow()

  private fun prefs(context: Context) =
    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  private fun bumpVersion() {
    _stateVersion.value = _stateVersion.value + 1L
  }

  @Synchronized
  fun isUnlocked(
    context: Context,
    currentAuthEpoch: Long,
    nowElapsed: Long = clockElapsedMs(),
  ): Boolean {
    val sp = prefs(context)
    if (!sp.getBoolean(KEY_UNLOCKED, false)) return false
    val savedEpoch = sp.getLong(KEY_AUTH_EPOCH, -1L)
    if (savedEpoch != currentAuthEpoch) {
      lockInternal(sp)
      return false
    }
    val savedPid = sp.getInt(KEY_PROCESS_PID, -1)
    if (savedPid != processPidProvider()) {
      lockInternal(sp)
      return false
    }

    val closedAt = sp.getLong(KEY_HUB_CLOSED_ELAPSED_MS, 0L)
    if (closedAt > 0L) {
      val awayMs = nowElapsed - closedAt
      if (awayMs < 0L || awayMs >= INACTIVITY_TIMEOUT_MS) {
        lockInternal(sp)
        return false
      }
    }

    val screenOffAt = sp.getLong(KEY_SCREEN_OFF_ELAPSED_MS, 0L)
    if (screenOffAt > 0L) {
      val offMs = nowElapsed - screenOffAt
      if (offMs < 0L || offMs >= INACTIVITY_TIMEOUT_MS) {
        lockInternal(sp)
        return false
      }
    }

    return true
  }

  @Synchronized
  fun markUnlocked(
    context: Context,
    currentAuthEpoch: Long,
    nowElapsed: Long = clockElapsedMs(),
  ) {
    prefs(context).edit()
      .putBoolean(KEY_UNLOCKED, true)
      .putLong(KEY_AUTH_EPOCH, currentAuthEpoch)
      .putInt(KEY_PROCESS_PID, processPidProvider())
      .remove(KEY_HUB_CLOSED_ELAPSED_MS)
      .remove(KEY_SCREEN_OFF_ELAPSED_MS)
      .apply()
    bumpVersion()
  }

  @Synchronized
  fun lockNow(context: Context) {
    lockInternal(prefs(context))
    bumpVersion()
  }

  @Synchronized
  fun onHubResumed(
    context: Context,
    currentAuthEpoch: Long,
    nowElapsed: Long = clockElapsedMs(),
  ): Boolean {
    val stillUnlocked = isUnlocked(context, currentAuthEpoch, nowElapsed)
    if (stillUnlocked) {
      prefs(context).edit()
        .remove(KEY_HUB_CLOSED_ELAPSED_MS)
        .remove(KEY_SCREEN_OFF_ELAPSED_MS)
        .apply()
    }
    bumpVersion()
    return stillUnlocked
  }

  @Synchronized
  fun onHubClosedOrStopped(
    context: Context,
    nowElapsed: Long = clockElapsedMs(),
  ) {
    val sp = prefs(context)
    if (!sp.getBoolean(KEY_UNLOCKED, false)) return
    val existing = sp.getLong(KEY_HUB_CLOSED_ELAPSED_MS, 0L)
    if (existing <= 0L || nowElapsed < existing) {
      sp.edit().putLong(KEY_HUB_CLOSED_ELAPSED_MS, nowElapsed).apply()
    }
  }

  @Synchronized
  fun onScreenOff(
    context: Context,
    nowElapsed: Long = clockElapsedMs(),
  ) {
    val sp = prefs(context)
    if (!sp.getBoolean(KEY_UNLOCKED, false)) return
    val existing = sp.getLong(KEY_SCREEN_OFF_ELAPSED_MS, 0L)
    if (existing <= 0L || nowElapsed < existing) {
      sp.edit().putLong(KEY_SCREEN_OFF_ELAPSED_MS, nowElapsed).apply()
    }
  }

  @Synchronized
  fun onScreenOn(
    context: Context,
    currentAuthEpoch: Long,
    nowElapsed: Long = clockElapsedMs(),
  ): Boolean {
    val sp = prefs(context)
    val stillUnlocked = isUnlocked(context, currentAuthEpoch, nowElapsed)
    if (stillUnlocked) {
      sp.edit().remove(KEY_SCREEN_OFF_ELAPSED_MS).apply()
    }
    bumpVersion()
    return stillUnlocked
  }

  @Synchronized
  internal fun resetForTest(context: Context) {
    clockElapsedMs = { SystemClock.elapsedRealtime() }
    processPidProvider = { Process.myPid() }
    prefs(context).edit().clear().apply()
    bumpVersion()
  }

  private fun lockInternal(sp: android.content.SharedPreferences) {
    sp.edit()
      .putBoolean(KEY_UNLOCKED, false)
      .remove(KEY_HUB_CLOSED_ELAPSED_MS)
      .remove(KEY_SCREEN_OFF_ELAPSED_MS)
      .apply()
  }
}
