package com.example.lanfilebox

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class SmsMessageItem(
  val id: Long,
  val threadId: Long,
  val address: String,
  val senderName: String,
  val body: String,
  val dateMs: Long,
  val timeLabel: String,
  val type: String, // "inbox" or "sent"
  val read: Boolean,
  val subId: Int,
)

object HostSmsManager {

  private const val MAX_PAGE_SIZE = 100
  private const val DEFAULT_PAGE_SIZE = 50
  private const val MAX_SCAN_ROWS = 4000

  @Volatile private var testReadPermissionOverride: Boolean? = null
  @Volatile private var testSendPermissionOverride: Boolean? = null
  @Volatile private var testMessages: List<SmsMessageItem>? = null
  @Volatile private var testSendHandler: ((number: String, body: String, simId: Int?) -> Pair<Int, String>)? = null

  fun hasReadSmsPermission(context: Context): Boolean {
    testReadPermissionOverride?.let { return it }
    return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasSendSmsPermission(context: Context): Boolean {
    testSendPermissionOverride?.let { return it }
    return ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) ==
      PackageManager.PERMISSION_GRANTED
  }

  fun hasSmsPermissions(context: Context): Boolean =
    hasReadSmsPermission(context) && hasSendSmsPermission(context)

  fun getSmsInboxJson(
    context: Context,
    query: String = "",
    offset: Int = 0,
    limit: Int = DEFAULT_PAGE_SIZE,
  ): Pair<Int, String> {
    val safeOffset = offset.coerceAtLeast(0)
    val safeLimit = limit.coerceIn(1, MAX_PAGE_SIZE)
    val trimmedQuery = query.trim()
    val readGranted = hasReadSmsPermission(context)
    val sendGranted = hasSendSmsPermission(context)

    if (!readGranted) {
      val obj = JSONObject()
      obj.put("ok", false)
      obj.put("readGranted", false)
      obj.put("sendGranted", sendGranted)
      obj.put("total", 0)
      obj.put("offset", safeOffset)
      obj.put("limit", safeLimit)
      obj.put("hasMore", false)
      obj.put("items", JSONArray())
      obj.put("error", "SMS read permission is not granted on the host device.")
      return 200 to obj.toString()
    }

    val overrideList = testMessages
    if (overrideList != null) {
      val qLower = trimmedQuery.lowercase(Locale.US)
      val filtered =
        overrideList
          .sortedByDescending { it.dateMs }
          .filter { item ->
            if (qLower.isEmpty()) true
            else {
              item.address.lowercase(Locale.US).contains(qLower) ||
                item.senderName.lowercase(Locale.US).contains(qLower) ||
                item.body.lowercase(Locale.US).contains(qLower)
            }
          }
      val page = filtered.drop(safeOffset).take(safeLimit)
      val hasMore = safeOffset + page.size < filtered.size
      return 200 to buildInboxJson(
        readGranted = readGranted,
        sendGranted = sendGranted,
        total = filtered.size,
        offset = safeOffset,
        limit = safeLimit,
        hasMore = hasMore,
        items = page,
        error = "",
      )
    }

    val items = ArrayList<SmsMessageItem>(safeLimit)
    val nameCache = HashMap<String, String>()
    var totalMatched = 0
    val formatter = SimpleDateFormat("MMM dd, HH:mm", Locale.US)

    val projection =
      arrayOf(
        Telephony.Sms._ID,
        Telephony.Sms.THREAD_ID,
        Telephony.Sms.ADDRESS,
        Telephony.Sms.BODY,
        Telephony.Sms.DATE,
        Telephony.Sms.TYPE,
        Telephony.Sms.READ,
        Telephony.Sms.SUBSCRIPTION_ID,
      )

    val selectionBuilder = StringBuilder()
    val selectionArgs = ArrayList<String>()
    selectionBuilder.append("(${Telephony.Sms.TYPE} = ? OR ${Telephony.Sms.TYPE} = ?)")
    selectionArgs.add(Telephony.Sms.MESSAGE_TYPE_INBOX.toString())
    selectionArgs.add(Telephony.Sms.MESSAGE_TYPE_SENT.toString())

    if (trimmedQuery.isNotEmpty()) {
      selectionBuilder.append(" AND (${Telephony.Sms.ADDRESS} LIKE ? OR ${Telephony.Sms.BODY} LIKE ?)")
      val likeArg = "%$trimmedQuery%"
      selectionArgs.add(likeArg)
      selectionArgs.add(likeArg)
    }

    val uri = Telephony.Sms.CONTENT_URI
    val sortOrder = "${Telephony.Sms.DATE} DESC"

    val queryOk = runCatching {
      context.contentResolver.query(
        uri,
        projection,
        selectionBuilder.toString(),
        selectionArgs.toTypedArray(),
        sortOrder,
      )?.use { cursor ->
        val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
        val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
        val addrIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
        val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
        val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
        val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
        val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
        val subIdx = cursor.getColumnIndex(Telephony.Sms.SUBSCRIPTION_ID)

        var seen = 0
        while (cursor.moveToNext() && seen < MAX_SCAN_ROWS) {
          seen++
          totalMatched++
          if (totalMatched <= safeOffset) continue
          if (items.size >= safeLimit) continue

          val address = if (addrIdx >= 0) cursor.getString(addrIdx).orEmpty() else ""
          val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
          val dateMs = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
          val typeInt = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
          val readInt = if (readIdx >= 0) cursor.getInt(readIdx) else 1
          val subId = if (subIdx >= 0) cursor.getInt(subIdx) else -1
          val senderName =
            if (address.isNotBlank()) {
              nameCache.getOrPut(address) { lookupContactName(context, address) }
            } else {
              ""
            }
          items.add(
            SmsMessageItem(
              id = if (idIdx >= 0) cursor.getLong(idIdx) else 0L,
              threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else 0L,
              address = address,
              senderName = senderName,
              body = body,
              dateMs = dateMs,
              timeLabel = if (dateMs > 0L) formatter.format(Date(dateMs)) else "",
              type = if (typeInt == Telephony.Sms.MESSAGE_TYPE_SENT) "sent" else "inbox",
              read = readInt != 0,
              subId = subId,
            ),
          )
        }
      }
    }

    if (queryOk.isFailure) {
      val errMsg = queryOk.exceptionOrNull()?.message ?: "Unable to read SMS inbox."
      return 500 to buildInboxJson(
        readGranted = readGranted,
        sendGranted = sendGranted,
        total = 0,
        offset = safeOffset,
        limit = safeLimit,
        hasMore = false,
        items = emptyList(),
        error = errMsg,
      )
    }

    val hasMore = safeOffset + items.size < totalMatched
    return 200 to buildInboxJson(
      readGranted = readGranted,
      sendGranted = sendGranted,
      total = totalMatched,
      offset = safeOffset,
      limit = safeLimit,
      hasMore = hasMore,
      items = items,
      error = "",
    )
  }

  @SuppressLint("MissingPermission")
  @Suppress("DEPRECATION")
  fun sendSms(
    context: Context,
    rawNumber: String,
    messageBody: String,
    simId: Int? = null,
  ): Pair<Int, String> {
    val cleanNumber = rawNumber.trim().filter { it.isDigit() || it == '+' }
    val cleanBody = messageBody.trim()
    if (cleanNumber.length < 2) {
      return 400 to errorJson("Enter a valid recipient phone number.")
    }
    if (cleanBody.isEmpty()) {
      return 400 to errorJson("Message body cannot be empty.")
    }
    if (cleanBody.length > 1000) {
      return 400 to errorJson("Message body is too long (max 1000 characters).")
    }
    if (!hasSendSmsPermission(context)) {
      return 403 to errorJson("SMS send permission is not granted on the host device.")
    }

    val handler = testSendHandler
    if (handler != null) {
      return handler.invoke(cleanNumber, cleanBody, simId)
    }

    return runCatching {
      val smsManager = resolveSmsManager(context, simId)
      val parts = smsManager.divideMessage(cleanBody)
      if (parts.size > 1) {
        smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
      } else {
        smsManager.sendTextMessage(cleanNumber, null, cleanBody, null, null)
      }
      val obj = JSONObject()
      obj.put("ok", true)
      obj.put("to", cleanNumber)
      obj.put("parts", parts.size.coerceAtLeast(1))
      obj.put("message", "SMS sent via host SIM.")
      200 to obj.toString()
    }.getOrElse { ex ->
      500 to errorJson(ex.message ?: "Failed to send SMS via host SIM.")
    }
  }

  @SuppressLint("MissingPermission")
  fun resolveSubscriptionId(context: Context, rawSimId: String?): Int? {
    val clean = rawSimId?.trim().orEmpty()
    if (clean.isEmpty()) return null
    clean.toIntOrNull()?.let { if (it >= 0) return it }
    if (!HostPhoneManager.hasReadPhoneStatePermission(context)) return null
    return runCatching {
      val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
        ?: return null
      val subs = subMgr.activeSubscriptionInfoList.orEmpty()
      if (subs.isEmpty()) return null
      val handlePart = clean.substringAfter('|', clean)
      val direct =
        subs.firstOrNull { sub ->
          val subIdStr = sub.subscriptionId.toString()
          handlePart == subIdStr ||
            (!sub.iccId.isNullOrBlank() && handlePart.contains(sub.iccId, ignoreCase = true))
        }
      if (direct != null) return direct.subscriptionId
      val slotNum = Regex("""^sim_(\d+)$""").find(clean)?.groupValues?.getOrNull(1)?.toIntOrNull()
      if (slotNum != null) {
        return subs.firstOrNull { it.simSlotIndex == slotNum - 1 }?.subscriptionId
      }
      null
    }.getOrNull()
  }

  @Suppress("DEPRECATION")
  private fun resolveSmsManager(context: Context, simId: Int?): SmsManager {
    val defaultSub =
      runCatching { SubscriptionManager.getDefaultSmsSubscriptionId() }
        .getOrDefault(SubscriptionManager.INVALID_SUBSCRIPTION_ID)
    val chosenSub =
      if (simId != null && simId >= 0) simId else defaultSub

    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      val base =
        context.getSystemService(SmsManager::class.java)
          ?: throw IllegalStateException("SMS service is unavailable on this device.")
      if (chosenSub >= 0) base.createForSubscriptionId(chosenSub) else base
    } else {
      if (chosenSub >= 0) {
        SmsManager.getSmsManagerForSubscriptionId(chosenSub)
      } else {
        SmsManager.getDefault()
      }
    }
  }

  private fun lookupContactName(context: Context, number: String): String {
    if (!HostPhoneManager.hasContactsPermission(context)) return ""
    return runCatching {
      val lookupUri =
        Uri.withAppendedPath(
          ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
          Uri.encode(number),
        )
      context.contentResolver.query(
        lookupUri,
        arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME),
        null,
        null,
        null,
      )?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0).orEmpty() else ""
      }.orEmpty()
    }.getOrDefault("")
  }

  private fun buildInboxJson(
    readGranted: Boolean,
    sendGranted: Boolean,
    total: Int,
    offset: Int,
    limit: Int,
    hasMore: Boolean,
    items: List<SmsMessageItem>,
    error: String,
  ): String {
    val obj = JSONObject()
    obj.put("ok", error.isEmpty())
    obj.put("readGranted", readGranted)
    obj.put("sendGranted", sendGranted)
    obj.put("total", total)
    obj.put("offset", offset)
    obj.put("limit", limit)
    obj.put("hasMore", hasMore)
    obj.put("error", error)
    val arr = JSONArray()
    for (item in items) {
      val row = JSONObject()
      row.put("id", item.id)
      row.put("threadId", item.threadId)
      row.put("address", item.address)
      row.put("senderName", item.senderName)
      row.put("body", item.body)
      row.put("dateMs", item.dateMs)
      row.put("timeLabel", item.timeLabel)
      row.put("type", item.type)
      row.put("read", item.read)
      row.put("subId", item.subId)
      arr.put(row)
    }
    obj.put("items", arr)
    return obj.toString()
  }

  private fun errorJson(message: String): String {
    val obj = JSONObject()
    obj.put("ok", false)
    obj.put("error", message)
    return obj.toString()
  }

  fun setTestSmsMessages(
    messages: List<SmsMessageItem>,
    readGranted: Boolean = true,
    sendGranted: Boolean = true,
  ) {
    testMessages = messages
    testReadPermissionOverride = readGranted
    testSendPermissionOverride = sendGranted
  }

  fun setTestSmsSendHandler(
    handler: ((number: String, body: String, simId: Int?) -> Pair<Int, String>)?,
  ) {
    testSendHandler = handler
  }

  fun resetForTest() {
    testMessages = null
    testReadPermissionOverride = null
    testSendPermissionOverride = null
    testSendHandler = null
  }
}
