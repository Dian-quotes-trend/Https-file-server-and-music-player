package com.example.lanfilebox.cloud

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import com.example.BuildConfig
import com.example.R
import com.example.ensureFirebaseAppInitialized
import com.example.lanfilebox.TelemetryAndReportManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(
  private val db: FirebaseFirestore,
  private val auth: FirebaseAuth = Firebase.auth,
) {

  constructor(context: Context) : this(resolveNamedFirestore(context.applicationContext))

  private fun requireUserId(): String {
    return auth.currentUser?.uid
      ?: throw IllegalStateException("Please sign in with Google in Settings to use personal cloud sync.")
  }

  // -------------------------------------------------------------------------
  // Signed-in Owner-Scoped Collections (/users/{uid}/...)
  // -------------------------------------------------------------------------

  suspend fun ensureSignedInProfile(user: FirebaseUser): Result<Unit> {
    val uid = user.uid
    val path = "users/$uid"
    return try {
      val docRef = db.collection("users").document(uid)
      val existing = docRef.get().await()
      val displayName =
        user.displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(120)
          ?: user.email?.substringBefore('@')?.takeIf { it.isNotEmpty() }?.take(120)
          ?: "LAN FileBox User"
      val email = user.email?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
      val photoUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

      if (existing.exists()) {
        val updates =
          linkedMapOf<String, Any?>(
            "displayName" to displayName,
            "email" to email,
            "photoUrl" to photoUrl,
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.update(updates).await()
      } else {
        val created =
          linkedMapOf<String, Any?>(
            "userId" to uid,
            "displayName" to displayName,
            "email" to email,
            "photoUrl" to photoUrl,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          ).filterValues { it != null }
        docRef.set(created).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, path)
      Result.failure(e)
    }
  }

  fun observeEntitlement(uid: String): Flow<UserEntitlementDoc> = flow {
    val activeUid = requireUserId()
    require(activeUid == uid) { "Authenticated user mismatch for entitlement stream." }
    val path = "users/$uid/entitlements/${CloudLimits.ENTITLEMENT_DOC_CURRENT}"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("entitlements")
        .document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
        .snapshots()
        .map { snapshot ->
          if (!snapshot.exists()) {
            UserEntitlementDoc(id = CloudLimits.ENTITLEMENT_DOC_CURRENT)
          } else {
            snapshot.toObject(
              UserEntitlementDoc::class.java,
              DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
            ) ?: UserEntitlementDoc(id = snapshot.id)
          }
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreError(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeSettingsBackups(uid: String): Flow<List<SettingsBackupDoc>> = flow {
    val activeUid = requireUserId()
    require(activeUid == uid) { "Authenticated user mismatch for settings backup stream." }
    val path = "users/$uid/settings_backups"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("settings_backups")
        .orderBy("updatedAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            SettingsBackupDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreError(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun uploadSettingsBackup(context: Context, note: String = ""): Result<String> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings_backups"
    return try {
      val uid = requireUserId()
      val cleanNote = note.trim().take(CloudLimits.MAX_NOTE_CHARS).ifBlank { null }
      val settingsMap = SafeSettingsBackupCodec.exportFromContext(context)
      val deviceName = TelemetryAndReportManager.buildDeviceDisplayName().ifBlank { "Android Device" }.take(120)
      val docRef = db.collection("users").document(uid).collection("settings_backups").document()
      docPath = docRef.path

      val payload =
        linkedMapOf<String, Any?>(
          "deviceName" to deviceName,
          "appVersion" to BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
          "versionCode" to BuildConfig.VERSION_CODE.coerceIn(0, 1_000_000),
          "note" to cleanNote,
          "settings" to settingsMap,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

      docRef.set(payload).await()
      Result.success(docRef.id)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun restoreSettingsBackup(context: Context, backup: SettingsBackupDoc): Result<Int> {
    return try {
      require(backup.settings.isNotEmpty()) { "Backup snapshot contains no settings." }
      val count = SafeSettingsBackupCodec.applyToContext(context, backup.settings)
      Result.success(count)
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteSettingsBackup(backupId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings_backups/$backupId"
    return try {
      val uid = requireUserId()
      require(backupId.isNotBlank()) { "Backup ID cannot be blank." }
      val docRef =
        db.collection("users").document(uid).collection("settings_backups").document(backupId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  fun observeCloudFiles(uid: String): Flow<List<CloudUploadedFileDoc>> = flow {
    val activeUid = requireUserId()
    require(activeUid == uid) { "Authenticated user mismatch for cloud files stream." }
    val path = "users/$uid/cloud_files"
    emitAll(
      db.collection("users")
        .document(uid)
        .collection("cloud_files")
        .orderBy("createdAt", Query.Direction.DESCENDING)
        .snapshots()
        .map { snapshot ->
          snapshot.toObjects(
            CloudUploadedFileDoc::class.java,
            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
          )
        }
        .catch { error ->
          val firestoreError = unwrapFirestoreError(error)
          if (firestoreError == null && error is CancellationException) throw error
          val exceptionToLog = firestoreError ?: (error as? Exception)
          if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun uploadSmallFileFromUri(
    context: Context,
    uri: Uri,
    note: String = "",
  ): Result<String> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloud_files"
    return try {
      val uid = requireUserId()
      val resolver = context.contentResolver
      var displayName = "uploaded_file"
      var reportedSize = -1L

      resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) {
            cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }?.let { displayName = it }
          }
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
            reportedSize = cursor.getLong(sizeIdx)
          }
        }
      }

      if (reportedSize > CloudLimits.MAX_CLOUD_FILE_BYTES) {
        return Result.failure(
          IllegalArgumentException(
            "File exceeds the 512 KB Firestore document limit. Larger files require enabling Firebase Storage in Firebase Console."
          )
        )
      }

      val bytes =
        resolver.openInputStream(uri)?.use { input ->
          val out = ByteArrayOutputStream()
          val buf = ByteArray(16 * 1024)
          var total = 0L
          while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > CloudLimits.MAX_CLOUD_FILE_BYTES) {
              throw IllegalArgumentException(
                "File exceeds the 512 KB Firestore document limit. Enable Firebase Storage in Firebase Console for larger uploads."
              )
            }
            out.write(buf, 0, read)
          }
          out.toByteArray()
        } ?: throw IllegalStateException("Unable to read selected file.")

      if (bytes.isEmpty()) {
        return Result.failure(IllegalArgumentException("Cannot upload an empty (0 byte) file."))
      }

      val sanitizedName =
        displayName.replace(Regex("[/\\\\]"), "_").trim().ifBlank { "file" }.take(CloudLimits.MAX_FILENAME_CHARS)
      val mimeType =
        (resolver.getType(uri)?.trim()?.takeIf { it.isNotEmpty() } ?: "application/octet-stream")
          .take(120)
      val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
      val cleanNote = note.trim().take(CloudLimits.MAX_NOTE_CHARS).ifBlank { null }
      val deviceName = TelemetryAndReportManager.buildDeviceDisplayName().ifBlank { "Android Device" }.take(120)

      val docRef = db.collection("users").document(uid).collection("cloud_files").document()
      docPath = docRef.path

      val payload =
        linkedMapOf<String, Any?>(
          "fileName" to sanitizedName,
          "mimeType" to mimeType,
          "sizeBytes" to bytes.size.toLong(),
          "contentBase64" to encoded,
          "deviceName" to deviceName,
          "note" to cleanNote,
          "createdAt" to FieldValue.serverTimestamp(),
          "updatedAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

      docRef.set(payload).await()
      Result.success(sanitizedName)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  fun downloadCloudFileToDownloads(context: Context, file: CloudUploadedFileDoc): Result<String> {
    return try {
      val bytes = Base64.decode(file.contentBase64, Base64.DEFAULT)
      val cleanName =
        file.fileName.replace(Regex("[/\\\\]"), "_").trim().ifBlank { "cloud_file" }
      val mime = file.mimeType.ifBlank { "application/octet-stream" }

      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val values =
          ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, cleanName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/LANFileBox")
          }
        val uri =
          context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Unable to create entry in Downloads.")
        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
          ?: throw IllegalStateException("Unable to write to Downloads.")
        Result.success("Downloads/LANFileBox/$cleanName")
      } else {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        dir.mkdirs()
        val target = File(dir, cleanName)
        target.writeBytes(bytes)
        Result.success(target.absolutePath)
      }
    } catch (e: Exception) {
      Result.failure(e)
    }
  }

  suspend fun deleteCloudFile(fileId: String): Result<Unit> {
    var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/cloud_files/$fileId"
    return try {
      val uid = requireUserId()
      require(fileId.isNotBlank()) { "File ID cannot be blank." }
      val docRef = db.collection("users").document(uid).collection("cloud_files").document(fileId)
      docPath = docRef.path
      docRef.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  // -------------------------------------------------------------------------
  // Open-Access Write-Only Public Bucket (No Sign-In Required)
  // -------------------------------------------------------------------------

  suspend fun uploadPublicDeviceMetric(context: Context): Result<Unit> {
    if (DeviceEnvironmentFilter.isRunningInEmulatorOrBuildTool()) {
      return Result.success(Unit)
    }
    val snap = TelemetryAndReportManager.getSnapshot(context)
    val installId = PublicMetricPayloadBuilder.sanitizeId(snap.installId, "install-unknown")
    val docPath = "public_device_metrics/$installId"
    return try {
      val currentUser = auth.currentUser
      val signedIn = currentUser != null
      val linkedUid = currentUser?.uid
      val linkedEmail = currentUser?.email?.trim()?.takeIf { it.isNotEmpty() }?.take(200)
      val activePlanTier =
        if (linkedUid != null) {
          runCatching {
            val entSnap = db.collection("users").document(linkedUid)
              .collection("entitlements").document(CloudLimits.ENTITLEMENT_DOC_CURRENT)
              .get().await()
            val entDoc = if (entSnap.exists()) {
              entSnap.toObject(UserEntitlementDoc::class.java)
            } else {
              null
            }
            ProEntitlementManager.fromEntitlement(isSignedIn = true, doc = entDoc).tier
          }.getOrDefault("free")
        } else {
          "free"
        }
      val docRef = db.collection("public_device_metrics").document(installId)
      val prefs =
        context.applicationContext.getSharedPreferences(PUBLIC_METRIC_PREFS, Context.MODE_PRIVATE)
      val createdForId = prefs.getString(KEY_CREATED_INSTALL_ID, null) == installId

      fun buildCreatePayload(): Map<String, Any> =
        PublicMetricPayloadBuilder.buildDeviceMetricMap(
          context = context,
          signedIn = signedIn,
          includeCreatedAt = true,
          linkedUserId = linkedUid,
          linkedEmail = linkedEmail,
          planTier = activePlanTier,
        ).toMutableMap().apply {
          put("createdAt", FieldValue.serverTimestamp())
          put("updatedAt", FieldValue.serverTimestamp())
        }

      fun buildUpdatePayload(): Map<String, Any> =
        PublicMetricPayloadBuilder.buildDeviceMetricMap(
          context = context,
          signedIn = signedIn,
          includeCreatedAt = false,
          linkedUserId = linkedUid,
          linkedEmail = linkedEmail,
          planTier = activePlanTier,
        ).toMutableMap().apply {
          put("updatedAt", FieldValue.serverTimestamp())
        }

      if (!createdForId) {
        try {
          docRef.set(buildCreatePayload()).await()
          prefs.edit().putString(KEY_CREATED_INSTALL_ID, installId).apply()
        } catch (createEx: FirebaseFirestoreException) {
          if (createEx.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            createEx.code == FirebaseFirestoreException.Code.ALREADY_EXISTS
          ) {
            docRef.update(buildUpdatePayload()).await()
            prefs.edit().putString(KEY_CREATED_INSTALL_ID, installId).apply()
          } else {
            throw createEx
          }
        }
      } else {
        try {
          docRef.update(buildUpdatePayload()).await()
        } catch (updateEx: FirebaseFirestoreException) {
          if (updateEx.code == FirebaseFirestoreException.Code.NOT_FOUND ||
            updateEx.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
          ) {
            docRef.set(buildCreatePayload()).await()
          } else {
            throw updateEx
          }
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.WRITE, docPath)
      Result.failure(e)
    }
  }

  suspend fun uploadPublicBugReport(
    context: Context,
    category: String,
    description: String,
    includeDeviceInfo: Boolean,
    crashTrace: String?,
    source: String = "android",
  ): Result<String> {
    val cleanDescription = description.trim().take(CloudLimits.MAX_DESCRIPTION_CHARS)
    if (cleanDescription.isEmpty()) {
      return Result.failure(IllegalArgumentException("Description cannot be empty."))
    }
    val snap = TelemetryAndReportManager.getSnapshot(context)
    val installId = PublicMetricPayloadBuilder.sanitizeId(snap.installId, "install-unknown")
    val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(20)}"
    val docPath = "public_bug_reports/$reportId"

    return try {
      val locale = Locale.getDefault()
      val sanitizedCrash =
        crashTrace?.takeIf { it.isNotBlank() }?.let {
          TelemetryAndReportManager.sanitizeCrashTrace(it).take(CloudLimits.MAX_CRASH_TRACE_CHARS)
        }
      val payload =
        linkedMapOf<String, Any?>(
          "installId" to installId,
          "category" to category.trim().ifBlank { "Other" }.take(64),
          "description" to cleanDescription,
          "appVersion" to BuildConfig.VERSION_NAME.ifBlank { "1.0" }.take(32),
          "versionCode" to BuildConfig.VERSION_CODE.coerceIn(0, 1_000_000),
          "source" to source.trim().ifBlank { "android" }.take(32),
          "includeDeviceInfo" to includeDeviceInfo,
          "deviceName" to if (includeDeviceInfo) snap.deviceName.ifBlank { "Android Device" }.take(120) else null,
          "androidVersion" to if (includeDeviceInfo) Build.VERSION.RELEASE.orEmpty().take(32) else null,
          "countryCode" to if (includeDeviceInfo) locale.country.ifBlank { "UN" }.take(16) else null,
          "totalOpens" to if (includeDeviceInfo) snap.totalOpens.coerceIn(0L, 100_000_000L) else null,
          "crashTrace" to sanitizedCrash,
          "status" to "open",
          "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }

      db.collection("public_bug_reports").document(reportId).set(payload).await()
      Result.success(reportId)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  companion object {
    private const val PUBLIC_METRIC_PREFS = "lan_filebox_cloud_metrics"
    private const val KEY_CREATED_INSTALL_ID = "created_install_id"

    fun resolveNamedFirestore(context: Context): FirebaseFirestore {
      val appCtx = context.applicationContext
      ensureFirebaseAppInitialized(appCtx)
      val dbId = appCtx.getString(R.string.firestore_database_id)
      return FirebaseFirestore.getInstance(dbId)
    }
  }
}
