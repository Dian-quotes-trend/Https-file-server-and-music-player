package com.example.lanfilebox

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class HostContact(
  val id: String,
  val name: String,
  val phoneNumber: String,
)

data class RecentCallEntry(
  val id: String,
  val number: String,
  val contactName: String,
  val simLabel: String,
  val timestampLabel: String,
)

data class SimSlotInfo(
  val id: String,
  val slotNumber: Int,
  val label: String,
  val carrierName: String,
)

data class CallLogEntry(
  val id: String,
  val name: String,
  val number: String,
  val type: String,
  val dateMs: Long,
  val timeLabel: String,
  val durationSec: Long,
  val durationLabel: String,
  val simLabel: String,
)

data class HostContactItem(
  val id: String,
  val name: String,
  val number: String,
  val label: String,
)

data class HostPhoneStatus(
  val telephonySupported: Boolean = true,
  val callPermissionGranted: Boolean = false,
  val readPhoneStateGranted: Boolean = false,
  val callLogPermissionGranted: Boolean = false,
  val contactsPermissionGranted: Boolean = false,
  val simSlots: List<SimSlotInfo> = emptyList(),
  val selectedSimId: String = "",
  val callState: String = "Idle",
  val lastDialed: String = "",
  val lastDialedSimLabel: String = "",
  val contacts: List<HostContact> = emptyList(),
  val recentCalls: List<RecentCallEntry> = emptyList(),
  val todayCallLogs: List<CallLogEntry> = emptyList(),
  val lastMessage: String = "",
  val lastError: String = "",
)

object HostPhoneManager {

  private const val PREFS_NAME = "lan_filebox_phone"
  private const val KEY_CONTACTS = "contacts_json"
  private const val KEY_SELECTED_SIM_ID = "selected_sim_id"
  private const val KEY_RECENT_CALLS = "recent_calls_json"
  private const val MAX_RECENT_CALLS = 20
  private const val DEFAULT_CONTACT_PAGE_SIZE = 100
  private const val MAX_CONTACT_PAGE_SIZE = 100

  private val lock = Any()
  private var lastDialed: String = ""
  private var lastDialedSimLabel: String = ""
  private var lastMessage: String = ""
  private var lastError: String = ""
  private var testCallLogsOverride: List<CallLogEntry>? = null
  private var testHostContactsOverride: List<HostContactItem>? = null
  private var testCallLogPermOverride: Boolean? = null
  private var testContactsPermOverride: Boolean? = null

  private val _statusState = MutableStateFlow(HostPhoneStatus())
  val statusState: StateFlow<HostPhoneStatus> = _statusState.asStateFlow()

  fun init(context: Context) {
    refreshStatus(context.applicationContext)
  }

  fun refreshStatus(context: Context): HostPhoneStatus {
    val appCtx = context.applicationContext
    synchronized(lock) {
      val status = buildStatusLocked(appCtx)
      _statusState.value = status
      return status
    }
  }

  fun getStatusJson(context: Context): String {
    val status = refreshStatus(context)
    return toJson(status, ok = true)
  }

  fun sanitizeDialInput(raw: String): String {
    val trimmed = raw.trim()
    val sb = StringBuilder(trimmed.length)
    for (ch in trimmed) {
      if (ch in '0'..'9' || ch == '+' || ch == '*' || ch == '#' || ch == ',' || ch == ';') {
        sb.append(ch)
      }
    }
    return sb.toString()
  }

  fun buildTelUri(dialString: String): Uri {
    return Uri.fromParts("tel", dialString, null)
  }

  fun selectSim(context: Context, simId: String): Pair<Int, String> {
    val appCtx = context.applicationContext
    synchronized(lock) {
      val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      val cleanId = simId.trim()
      val slots = loadSimSlotsLocked(appCtx)
      val match = slots.firstOrNull { it.id == cleanId } ?: slots.firstOrNull { "sim_${it.slotNumber}" == cleanId }
      if (match == null && slots.isNotEmpty() && cleanId.isNotEmpty()) {
        lastError = "Selected SIM slot was not found on host device."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      val resolvedId = match?.id ?: cleanId
      prefs.edit().putString(KEY_SELECTED_SIM_ID, resolvedId).apply()
      lastError = ""
      lastMessage =
        if (match != null) {
          "Active calling SIM set to ${match.label} (${match.carrierName})"
        } else {
          "Active calling SIM updated"
        }
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun addContact(context: Context, rawName: String, rawNumber: String): Pair<Int, String> {
    val appCtx = context.applicationContext
    val cleanName = rawName.trim().take(64)
    val cleanNumber = sanitizeDialInput(rawNumber).take(32)
    if (cleanName.isEmpty()) {
      synchronized(lock) {
        lastError = "Contact name is required."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }
    if (cleanNumber.isEmpty()) {
      synchronized(lock) {
        lastError = "Phone number or code is required."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    synchronized(lock) {
      val list = loadContactsLocked(appCtx).toMutableList()
      val existingIdx = list.indexOfFirst {
        it.phoneNumber == cleanNumber || it.name.equals(cleanName, ignoreCase = true)
      }
      val savedItem =
        if (existingIdx >= 0) {
          val updated = list[existingIdx].copy(name = cleanName, phoneNumber = cleanNumber)
          list[existingIdx] = updated
          updated
        } else {
          val created = HostContact(id = UUID.randomUUID().toString(), name = cleanName, phoneNumber = cleanNumber)
          list.add(created)
          created
        }
      val sorted = list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
      saveContactsLocked(appCtx, sorted)
      lastError = ""
      lastMessage = "Saved contact ${savedItem.name} (${savedItem.phoneNumber})"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun deleteContact(context: Context, id: String): Pair<Int, String> {
    val appCtx = context.applicationContext
    val targetId = id.trim()
    synchronized(lock) {
      val list = loadContactsLocked(appCtx)
      val removed = list.firstOrNull { it.id == targetId }
      val nextList = list.filterNot { it.id == targetId }
      if (removed == null) {
        lastError = "Contact not found."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 404 to toJson(st, ok = false)
      }
      saveContactsLocked(appCtx, nextList)
      lastError = ""
      lastMessage = "Removed ${removed.name} from host contacts"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun clearCallHistory(context: Context): Pair<Int, String> {
    val appCtx = context.applicationContext
    synchronized(lock) {
      val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      prefs.edit().remove(KEY_RECENT_CALLS).apply()
      lastDialed = ""
      lastDialedSimLabel = ""
      lastError = ""
      lastMessage = "Cleared recent dial history"
      val st = buildStatusLocked(appCtx)
      _statusState.value = st
      return 200 to toJson(st, ok = true)
    }
  }

  fun importPickedPhoneContact(context: Context, dataUri: Uri): Pair<Boolean, String> {
    return runCatching {
      val projection =
        arrayOf(
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
          ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
      context.contentResolver.query(dataUri, projection, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
          val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
          val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
          val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
          val (code, _) = addContact(context, name.ifBlank { number }, number)
          if (code in 200..299) {
            return@runCatching true to "Imported ${name.ifBlank { number }}"
          }
        }
      }
      false to "Could not read phone number from selected contact."
    }.getOrElse { err ->
      false to "Unable to import contact: ${err.message ?: "permission denied"}"
    }
  }

  @SuppressLint("MissingPermission")
  fun placeCall(context: Context, rawNumber: String, requestedSimId: String = ""): Pair<Int, String> {
    val appCtx = context.applicationContext
    val sanitized = sanitizeDialInput(rawNumber)
    if (sanitized.isEmpty()) {
      synchronized(lock) {
        lastError = "Enter a valid phone number or USSD code (e.g. *100#)."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    if (!hasCallPermission(appCtx)) {
      synchronized(lock) {
        lastError = "Phone call permission not granted. Open LAN FileBox on host to allow Phone access."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 403 to toJson(st, ok = false)
      }
    }

    val telephonySupported =
      appCtx.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    if (!telephonySupported) {
      synchronized(lock) {
        lastError = "Host device does not report cellular calling hardware."
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 400 to toJson(st, ok = false)
      }
    }

    val prefs = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val effectiveSimId = requestedSimId.trim().ifEmpty {
      prefs.getString(KEY_SELECTED_SIM_ID, "").orEmpty()
    }
    if (requestedSimId.isNotBlank()) {
      prefs.edit().putString(KEY_SELECTED_SIM_ID, effectiveSimId).apply()
    }

    val resolvedAccount = resolvePhoneAccountHandle(appCtx, effectiveSimId)
    val telUri = buildTelUri(sanitized)
    val simLabel = resolvedAccount?.second ?: "Default SIM"

    var placed = false
    var errorDetail: String? = null

    val telecom = appCtx.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    if (telecom != null) {
      try {
        val extras = Bundle()
        if (resolvedAccount != null) {
          extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, resolvedAccount.first)
        }
        telecom.placeCall(telUri, extras)
        placed = true
      } catch (e: Exception) {
        errorDetail = e.message
      }
    }

    if (!placed) {
      try {
        val intent =
          Intent(Intent.ACTION_CALL, telUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (resolvedAccount != null) {
              putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, resolvedAccount.first)
            }
          }
        appCtx.startActivity(intent)
        placed = true
      } catch (e: Exception) {
        errorDetail = e.message ?: errorDetail
      }
    }

    synchronized(lock) {
      if (placed) {
        lastDialed = sanitized
        lastDialedSimLabel = simLabel
        recordRecentCallLocked(appCtx, sanitized, simLabel)
        lastError = ""
        lastMessage = "Dialing $sanitized via $simLabel on host phone (audio stays on phone)"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 200 to toJson(st, ok = true)
      } else {
        lastError = "Unable to place call on host: ${errorDetail ?: "Dialer rejected request"}"
        val st = buildStatusLocked(appCtx)
        _statusState.value = st
        return 500 to toJson(st, ok = false)
      }
    }
  }

  private fun buildStatusLocked(context: Context): HostPhoneStatus {
    val callPerm = hasCallPermission(context)
    val phoneStatePerm = hasReadPhoneStatePermission(context)
    val callLogPerm = hasCallLogPermission(context)
    val contactsPerm = hasContactsPermission(context)
    val telephonyOk = context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
    val slots = loadSimSlotsLocked(context)
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    var savedSimId = prefs.getString(KEY_SELECTED_SIM_ID, "").orEmpty()
    if (slots.isNotEmpty() && slots.none { it.id == savedSimId }) {
      savedSimId = slots.first().id
      prefs.edit().putString(KEY_SELECTED_SIM_ID, savedSimId).apply()
    }
    val history = loadRecentCallsLocked(context)
    val todayCalls = if (callLogPerm) queryTodayCallLogsLocked(context) else emptyList()
    val effectiveLastDialed = lastDialed.ifBlank { history.firstOrNull()?.number.orEmpty() }
    val effectiveLastSim = lastDialedSimLabel.ifBlank { history.firstOrNull()?.simLabel.orEmpty() }
    return HostPhoneStatus(
      telephonySupported = telephonyOk,
      callPermissionGranted = callPerm,
      readPhoneStateGranted = phoneStatePerm,
      callLogPermissionGranted = callLogPerm,
      contactsPermissionGranted = contactsPerm,
      simSlots = slots,
      selectedSimId = savedSimId,
      callState = readCallStateLabel(context, phoneStatePerm),
      lastDialed = effectiveLastDialed,
      lastDialedSimLabel = effectiveLastSim,
      contacts = loadContactsLocked(context),
      recentCalls = history,
      todayCallLogs = todayCalls,
      lastMessage = lastMessage,
      lastError = lastError,
    )
  }

  @SuppressLint("MissingPermission")
  private fun loadSimSlotsLocked(context: Context): List<SimSlotInfo> {
    if (!hasReadPhoneStatePermission(context)) {
      return emptyList()
    }
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    val subs =
      runCatching { subMgr?.activeSubscriptionInfoList.orEmpty() }
        .getOrDefault(emptyList())
        .sortedBy { it.simSlotIndex }
    val accounts =
      runCatching { telecom?.callCapablePhoneAccounts.orEmpty() }.getOrDefault(emptyList())

    if (accounts.isEmpty()) {
      return subs.mapIndexed { idx, sub ->
        val slotNum = (sub.simSlotIndex.takeIf { it >= 0 } ?: idx) + 1
        val carrier = sub.displayName?.toString()?.ifBlank { null }
          ?: sub.carrierName?.toString()?.ifBlank { null }
          ?: "Carrier $slotNum"
        SimSlotInfo(
          id = "sub_${sub.subscriptionId}",
          slotNumber = slotNum,
          label = "SIM $slotNum",
          carrierName = carrier,
        )
      }
    }

    return accounts.mapIndexed { idx, handle ->
      val matchedSub =
        subs.firstOrNull { sub ->
          handle.id == sub.subscriptionId.toString() ||
            (!sub.iccId.isNullOrBlank() && handle.id.contains(sub.iccId, ignoreCase = true))
        } ?: subs.getOrNull(idx)

      val slotNum = (matchedSub?.simSlotIndex?.takeIf { it >= 0 } ?: idx) + 1
      val accountLabel = runCatching { telecom?.getPhoneAccount(handle)?.label?.toString() }.getOrNull()
      val carrier =
        matchedSub?.displayName?.toString()?.takeIf { it.isNotBlank() }
          ?: accountLabel?.takeIf { it.isNotBlank() }
          ?: matchedSub?.carrierName?.toString()?.takeIf { it.isNotBlank() }
          ?: "SIM $slotNum"
      SimSlotInfo(
        id = encodeHandleId(handle),
        slotNumber = slotNum,
        label = "SIM $slotNum",
        carrierName = carrier,
      )
    }
  }

  @SuppressLint("MissingPermission")
  private fun resolvePhoneAccountHandle(
    context: Context,
    simId: String,
  ): Pair<PhoneAccountHandle, String>? {
    if (!hasReadPhoneStatePermission(context)) return null
    val telecom = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager ?: return null
    val accounts = runCatching { telecom.callCapablePhoneAccounts.orEmpty() }.getOrDefault(emptyList())
    if (accounts.isEmpty()) return null
    val slots = loadSimSlotsLocked(context)
    val matchIdx =
      slots.indexOfFirst { it.id == simId || "sim_${it.slotNumber}" == simId }
        .takeIf { it >= 0 } ?: 0
    val handle = accounts.getOrNull(matchIdx) ?: accounts.first()
    val slot = slots.getOrNull(matchIdx)
    val label =
      if (slot != null) "${slot.label} (${slot.carrierName})" else "SIM ${matchIdx + 1}"
    return handle to label
  }

  private fun encodeHandleId(handle: PhoneAccountHandle): String {
    return "${handle.componentName.flattenToString()}|${handle.id}"
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  private fun readCallStateLabel(context: Context, phoneStatePerm: Boolean): String {
    if (!phoneStatePerm) return "Ready"
    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager ?: return "Ready"
    val state = runCatching { tm.callState }.getOrDefault(TelephonyManager.CALL_STATE_IDLE)
    return when (state) {
      TelephonyManager.CALL_STATE_RINGING -> "Ringing"
      TelephonyManager.CALL_STATE_OFFHOOK -> "In Call (Host Audio)"
      else -> "Idle"
    }
  }

  private fun loadContactsLocked(context: Context): List<HostContact> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_CONTACTS, "[]").orEmpty()
    val result = mutableListOf<HostContact>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").trim()
        val name = obj.optString("name").trim()
        val number = obj.optString("phoneNumber").trim()
        if (id.isNotEmpty() && name.isNotEmpty() && number.isNotEmpty()) {
          result.add(HostContact(id = id, name = name, phoneNumber = number))
        }
      }
    }
    return result.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
  }

  private fun saveContactsLocked(context: Context, contacts: List<HostContact>) {
    val arr = JSONArray()
    for (c in contacts) {
      val obj = JSONObject()
      obj.put("id", c.id)
      obj.put("name", c.name)
      obj.put("phoneNumber", c.phoneNumber)
      arr.put(obj)
    }
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_CONTACTS, arr.toString()).apply()
  }

  fun recordRecentCallForTest(context: Context, number: String, simLabel: String = "SIM 1") {
    synchronized(lock) {
      recordRecentCallLocked(context.applicationContext, sanitizeDialInput(number), simLabel)
      _statusState.value = buildStatusLocked(context.applicationContext)
    }
  }

  private fun recordRecentCallLocked(context: Context, number: String, simLabel: String) {
    if (number.isBlank()) return
    val contacts = loadContactsLocked(context)
    val matchedName =
      contacts.firstOrNull { it.phoneNumber == number }?.name.orEmpty()
    val stamp = SimpleDateFormat("HH:mm • MMM dd", Locale.US).format(Date())
    val entry =
      RecentCallEntry(
        id = UUID.randomUUID().toString(),
        number = number,
        contactName = matchedName,
        simLabel = simLabel,
        timestampLabel = stamp,
      )
    val current = loadRecentCallsLocked(context)
    val updated = (listOf(entry) + current).take(MAX_RECENT_CALLS)
    saveRecentCallsLocked(context, updated)
  }

  private fun loadRecentCallsLocked(context: Context): List<RecentCallEntry> {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val raw = prefs.getString(KEY_RECENT_CALLS, "[]").orEmpty()
    val result = mutableListOf<RecentCallEntry>()
    runCatching {
      val arr = JSONArray(raw)
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val id = obj.optString("id").trim()
        val number = obj.optString("number").trim()
        val contactName = obj.optString("contactName").trim()
        val simLabel = obj.optString("simLabel").trim()
        val timestampLabel = obj.optString("timestampLabel").trim()
        if (id.isNotEmpty() && number.isNotEmpty()) {
          result.add(
            RecentCallEntry(
              id = id,
              number = number,
              contactName = contactName,
              simLabel = simLabel,
              timestampLabel = timestampLabel,
            )
          )
        }
      }
    }
    return result
  }

  private fun saveRecentCallsLocked(context: Context, items: List<RecentCallEntry>) {
    val arr = JSONArray()
    for (item in items) {
      val obj = JSONObject()
      obj.put("id", item.id)
      obj.put("number", item.number)
      obj.put("contactName", item.contactName)
      obj.put("simLabel", item.simLabel)
      obj.put("timestampLabel", item.timestampLabel)
      arr.put(obj)
    }
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    prefs.edit().putString(KEY_RECENT_CALLS, arr.toString()).apply()
  }

  fun hasCallPermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasReadPhoneStatePermission(context: Context): Boolean {
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasCallLogPermission(context: Context): Boolean {
    testCallLogPermOverride?.let { return it }
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasContactsPermission(context: Context): Boolean {
    testContactsPermOverride?.let { return it }
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun localMidnightEpochMs(nowMs: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = nowMs
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  fun getTodayCallLogsJson(context: Context, typeFilter: String = "all"): String {
    val appCtx = context.applicationContext
    val normalizedFilter = typeFilter.trim().lowercase(Locale.US).ifEmpty { "all" }
    val permitted = hasCallLogPermission(appCtx)
    val allEntries =
      if (permitted) {
        synchronized(lock) { queryTodayCallLogsLocked(appCtx) }
      } else {
        emptyList()
      }

    var missedCount = 0
    var incomingCount = 0
    var outgoingCount = 0
    for (entry in allEntries) {
      when (entry.type) {
        "missed" -> missedCount++
        "incoming" -> incomingCount++
        "outgoing" -> outgoingCount++
      }
    }

    val filtered =
      if (normalizedFilter == "all") {
        allEntries
      } else {
        allEntries.filter { it.type.equals(normalizedFilter, ignoreCase = true) }
      }

    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("callLogPermissionGranted", permitted)
    obj.put("typeFilter", normalizedFilter)
    obj.put("totalCount", allEntries.size)
    obj.put("filteredCount", filtered.size)
    obj.put("missedCount", missedCount)
    obj.put("incomingCount", incomingCount)
    obj.put("outgoingCount", outgoingCount)

    val itemsArr = JSONArray()
    for (entry in filtered) {
      val eObj = JSONObject()
      eObj.put("id", entry.id)
      eObj.put("name", entry.name)
      eObj.put("number", entry.number)
      eObj.put("type", entry.type)
      eObj.put("dateMs", entry.dateMs)
      eObj.put("timeLabel", entry.timeLabel)
      eObj.put("durationSec", entry.durationSec)
      eObj.put("durationLabel", entry.durationLabel)
      eObj.put("simLabel", entry.simLabel)
      itemsArr.put(eObj)
    }
    obj.put("items", itemsArr)
    return obj.toString()
  }

  @SuppressLint("MissingPermission")
  private fun queryTodayCallLogsLocked(context: Context): List<CallLogEntry> {
    val midnightMs = localMidnightEpochMs()
    val override = testCallLogsOverride
    if (override != null) {
      return override.filter { it.dateMs >= midnightMs }.sortedByDescending { it.dateMs }
    }
    if (!hasCallLogPermission(context)) return emptyList()

    val entries = mutableListOf<CallLogEntry>()
    val timeFormat = SimpleDateFormat("HH:mm", Locale.US)
    val projection =
      arrayOf(
        CallLog.Calls._ID,
        CallLog.Calls.NUMBER,
        CallLog.Calls.CACHED_NAME,
        CallLog.Calls.TYPE,
        CallLog.Calls.DATE,
        CallLog.Calls.DURATION,
        CallLog.Calls.PHONE_ACCOUNT_ID,
      )
    val selection = "${CallLog.Calls.DATE} >= ?"
    val selectionArgs = arrayOf(midnightMs.toString())
    val sortOrder = "${CallLog.Calls.DATE} DESC"

    runCatching {
      context.contentResolver
        .query(CallLog.Calls.CONTENT_URI, projection, selection, selectionArgs, sortOrder)
        ?.use { cursor ->
          val idIdx = cursor.getColumnIndex(CallLog.Calls._ID)
          val numIdx = cursor.getColumnIndex(CallLog.Calls.NUMBER)
          val nameIdx = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
          val typeIdx = cursor.getColumnIndex(CallLog.Calls.TYPE)
          val dateIdx = cursor.getColumnIndex(CallLog.Calls.DATE)
          val durIdx = cursor.getColumnIndex(CallLog.Calls.DURATION)
          val acctIdx = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)

          while (cursor.moveToNext()) {
            val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else UUID.randomUUID().toString()
            val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
            val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
            val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
            val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
            val durSec = if (durIdx >= 0) cursor.getLong(durIdx).coerceAtLeast(0L) else 0L
            val acctId = if (acctIdx >= 0) cursor.getString(acctIdx).orEmpty() else ""
            val typeStr = mapCallType(rawType)
            entries.add(
              CallLogEntry(
                id = id,
                name = name,
                number = number,
                type = typeStr,
                dateMs = dateMs,
                timeLabel = if (dateMs > 0L) timeFormat.format(Date(dateMs)) else "",
                durationSec = durSec,
                durationLabel = formatDurationSec(durSec),
                simLabel = acctId.take(16),
              )
            )
          }
        }
    }
    return entries
  }

  private fun mapCallType(rawType: Int): String {
    return when (rawType) {
      CallLog.Calls.MISSED_TYPE -> "missed"
      CallLog.Calls.INCOMING_TYPE -> "incoming"
      CallLog.Calls.OUTGOING_TYPE -> "outgoing"
      CallLog.Calls.REJECTED_TYPE -> "rejected"
      CallLog.Calls.BLOCKED_TYPE -> "blocked"
      CallLog.Calls.VOICEMAIL_TYPE -> "voicemail"
      else -> "other"
    }
  }

  private fun formatDurationSec(sec: Long): String {
    if (sec <= 0L) return "0s"
    val mins = sec / 60L
    val rem = sec % 60L
    return if (mins > 0L) "${mins}m ${rem}s" else "${rem}s"
  }

  fun searchHostContactsJson(
    context: Context,
    query: String = "",
    offset: Int = 0,
    limit: Int = DEFAULT_CONTACT_PAGE_SIZE,
  ): String {
    val appCtx = context.applicationContext
    val cleanQuery = query.trim().take(120)
    val safeLimit = limit.coerceIn(1, MAX_CONTACT_PAGE_SIZE)
    val safeOffset = offset.coerceAtLeast(0)
    val permitted = hasContactsPermission(appCtx)

    if (!permitted) {
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("contactsPermissionGranted", false)
      obj.put("query", cleanQuery)
      obj.put("offset", safeOffset)
      obj.put("limit", safeLimit)
      obj.put("total", 0)
      obj.put("hasMore", false)
      obj.put("items", JSONArray())
      return obj.toString()
    }

    val (total, slice) =
      synchronized(lock) {
        queryHostContactsPageLocked(appCtx, cleanQuery, safeOffset, safeLimit)
      }

    val obj = JSONObject()
    obj.put("ok", true)
    obj.put("contactsPermissionGranted", true)
    obj.put("query", cleanQuery)
    obj.put("offset", safeOffset)
    obj.put("limit", safeLimit)
    obj.put("total", total)
    obj.put("hasMore", safeOffset + slice.size < total)

    val itemsArr = JSONArray()
    for (item in slice) {
      val cObj = JSONObject()
      cObj.put("id", item.id)
      cObj.put("name", item.name)
      cObj.put("number", item.number)
      cObj.put("label", item.label)
      itemsArr.put(cObj)
    }
    obj.put("items", itemsArr)
    return obj.toString()
  }

  @SuppressLint("MissingPermission")
  private fun queryHostContactsPageLocked(
    context: Context,
    query: String,
    offset: Int,
    limit: Int,
  ): Pair<Int, List<HostContactItem>> {
    val override = testHostContactsOverride
    if (override != null) {
      val q = query.lowercase(Locale.US)
      val filtered =
        if (q.isEmpty()) {
          override
        } else {
          override.filter {
            it.name.lowercase(Locale.US).contains(q) ||
              it.number.lowercase(Locale.US).contains(q)
          }
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
      val page =
        if (offset >= filtered.size) {
          emptyList()
        } else {
          filtered.subList(offset, (offset + limit).coerceAtMost(filtered.size))
        }
      return filtered.size to page
    }

    val projection =
      arrayOf(
        ContactsContract.CommonDataKinds.Phone._ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
        ContactsContract.CommonDataKinds.Phone.TYPE,
        ContactsContract.CommonDataKinds.Phone.LABEL,
      )
    val selection: String?
    val selectionArgs: Array<String>?
    if (query.isNotEmpty()) {
      val pattern = "%$query%"
      selection =
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ? OR ${ContactsContract.CommonDataKinds.Phone.NUMBER} LIKE ?"
      selectionArgs = arrayOf(pattern, pattern)
    } else {
      selection = null
      selectionArgs = null
    }
    val sortOrder = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE ASC"

    val items = mutableListOf<HostContactItem>()
    var total = 0
    runCatching {
      context.contentResolver
        .query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          projection,
          selection,
          selectionArgs,
          sortOrder,
        )
        ?.use { cursor ->
          total = cursor.count
          if (offset < total && cursor.moveToPosition(offset)) {
            val idIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone._ID)
            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val typeIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
            val labelIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)
            var collected = 0
            while (collected < limit) {
              val id = if (idIdx >= 0) cursor.getString(idIdx).orEmpty() else "$collected"
              val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
              val number = if (numIdx >= 0) cursor.getString(numIdx).orEmpty() else ""
              val rawType = if (typeIdx >= 0) cursor.getInt(typeIdx) else 0
              val customLabel = if (labelIdx >= 0) cursor.getString(labelIdx).orEmpty() else ""
              val typeLabel =
                ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                    context.resources,
                    rawType,
                    customLabel,
                  )
                  .toString()
              items.add(
                HostContactItem(
                  id = id,
                  name = name.ifBlank { number },
                  number = number,
                  label = typeLabel,
                )
              )
              collected++
              if (!cursor.moveToNext()) break
            }
          }
        }
    }
    return total to items
  }

  fun setTestCallLogs(logs: List<CallLogEntry>?, permissionGranted: Boolean? = null) {
    synchronized(lock) {
      testCallLogsOverride = logs
      testCallLogPermOverride = permissionGranted
    }
  }

  fun setTestHostContacts(contacts: List<HostContactItem>?, permissionGranted: Boolean? = null) {
    synchronized(lock) {
      testHostContactsOverride = contacts
      testContactsPermOverride = permissionGranted
    }
  }

  fun resetForTest(context: Context) {
    synchronized(lock) {
      lastDialed = ""
      lastDialedSimLabel = ""
      lastMessage = ""
      lastError = ""
      testCallLogsOverride = null
      testHostContactsOverride = null
      testCallLogPermOverride = null
      testContactsPermOverride = null
      context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
      _statusState.value = buildStatusLocked(context.applicationContext)
    }
  }

  private fun toJson(status: HostPhoneStatus, ok: Boolean): String {
    val obj = JSONObject()
    obj.put("ok", ok)
    obj.put("telephonySupported", status.telephonySupported)
    obj.put("callPermissionGranted", status.callPermissionGranted)
    obj.put("readPhoneStateGranted", status.readPhoneStateGranted)
    obj.put("callLogPermissionGranted", status.callLogPermissionGranted)
    obj.put("contactsPermissionGranted", status.contactsPermissionGranted)
    obj.put("selectedSimId", status.selectedSimId)
    obj.put("callState", status.callState)
    obj.put("lastDialed", status.lastDialed)
    obj.put("lastDialedSimLabel", status.lastDialedSimLabel)
    obj.put("lastMessage", status.lastMessage)
    obj.put("lastError", status.lastError)

    val simArr = JSONArray()
    for (sim in status.simSlots) {
      val sObj = JSONObject()
      sObj.put("id", sim.id)
      sObj.put("slotNumber", sim.slotNumber)
      sObj.put("label", sim.label)
      sObj.put("carrierName", sim.carrierName)
      simArr.put(sObj)
    }
    obj.put("simSlots", simArr)

    val contactsArr = JSONArray()
    for (c in status.contacts) {
      val cObj = JSONObject()
      cObj.put("id", c.id)
      cObj.put("name", c.name)
      cObj.put("phoneNumber", c.phoneNumber)
      contactsArr.put(cObj)
    }
    obj.put("contacts", contactsArr)

    val recentArr = JSONArray()
    for (r in status.recentCalls) {
      val rObj = JSONObject()
      rObj.put("id", r.id)
      rObj.put("number", r.number)
      rObj.put("contactName", r.contactName)
      rObj.put("simLabel", r.simLabel)
      rObj.put("timestampLabel", r.timestampLabel)
      recentArr.put(rObj)
    }
    obj.put("recentCalls", recentArr)
    obj.put("todayCallCount", status.todayCallLogs.size)
    return obj.toString()
  }
}
