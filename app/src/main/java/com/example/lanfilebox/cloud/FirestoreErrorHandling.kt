package com.example.lanfilebox.cloud

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
  CREATE,
  UPDATE,
  DELETE,
  LIST,
  GET,
  WRITE,
}

fun handleFirestoreError(
  error: Exception,
  operationType: OperationType,
  path: String,
) {
  val auth = runCatching { Firebase.auth }.getOrNull()
  val user = auth?.currentUser
  val providers =
    JSONArray().apply {
      user?.providerData?.forEach { info ->
        put(
          JSONObject().apply {
            put("providerId", info.providerId)
            put("email", info.email ?: "")
          }
        )
      }
    }

  val payload =
    JSONObject().apply {
      put("error", error.message ?: error.javaClass.simpleName)
      put("operationType", operationType.name.lowercase())
      put("path", path)
      put(
        "authInfo",
        JSONObject().apply {
          put("userId", user?.uid ?: "unauthenticated")
          put("email", user?.email ?: "")
          put("emailVerified", user?.isEmailVerified ?: false)
          put("isAnonymous", user?.isAnonymous ?: false)
          put("providerInfo", providers)
        },
      )
    }
  Log.e("FirestoreError", payload.toString(), error)
}

fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? {
  return generateSequence(error) { it.cause }
    .filterIsInstance<FirebaseFirestoreException>()
    .firstOrNull()
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
  val listener = FirebaseAuth.AuthStateListener { auth -> trySend(auth.currentUser) }
  addAuthStateListener(listener)
  trySend(currentUser)
  awaitClose { removeAuthStateListener(listener) }
}

tailrec fun Context?.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
