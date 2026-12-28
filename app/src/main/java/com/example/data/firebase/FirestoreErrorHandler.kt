package com.example.data.firebase

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

object FirestoreErrorHandler {
    private const val TAG = "FirestoreError"
    const val QUOTA_EXCEEDED_MESSAGE_AR = "تم تجاوز الحد اليومي المجاني، حاول لاحقاً"

    private val _isQuotaExceeded = MutableStateFlow(false)
    val isQuotaExceeded: StateFlow<Boolean> = _isQuotaExceeded.asStateFlow()

    private val _retryTick = MutableStateFlow(0)
    val retryTick: StateFlow<Int> = _retryTick.asStateFlow()

    fun isQuotaExceededError(throwable: Throwable?): Boolean {
        var current: Throwable? = throwable
        var depth = 0
        while (current != null && depth < 6) {
            if (current is FirebaseFirestoreException &&
                current.code == FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED
            ) {
                return true
            }
            val msg = current.message.orEmpty()
            if (msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                msg.contains("Quota limit exceeded", ignoreCase = true) ||
                msg.contains("quota exceeded", ignoreCase = true)
            ) {
                return true
            }
            current = current.cause
            depth++
        }
        return false
    }

    fun markQuotaExceeded() {
        _isQuotaExceeded.value = true
    }

    fun clearQuotaExceeded() {
        _isQuotaExceeded.value = false
        _retryTick.value = _retryTick.value + 1
    }

    fun handleFirestoreError(
        exception: Exception,
        operationType: OperationType,
        path: String?
    ) {
        if (isQuotaExceededError(exception)) {
            markQuotaExceeded()
        }
        val currentUser = Firebase.auth.currentUser
        val providerArray = JSONArray()
        currentUser?.providerData?.forEach { info ->
            providerArray.put(
                JSONObject().apply {
                    put("providerId", info.providerId)
                    put("displayName", info.displayName ?: JSONObject.NULL)
                    put("email", info.email ?: JSONObject.NULL)
                    put("photoUrl", info.photoUrl?.toString() ?: JSONObject.NULL)
                }
            )
        }

        val errInfo = JSONObject().apply {
            put("error", exception.message ?: exception.toString())
            put("operationType", operationType.value)
            put("path", path ?: JSONObject.NULL)
            put("quotaExceeded", isQuotaExceededError(exception))
            if (BuildConfig.DEBUG) {
                put(
                    "authInfo",
                    JSONObject().apply {
                        put("userId", currentUser?.uid ?: JSONObject.NULL)
                        put("email", currentUser?.email ?: JSONObject.NULL)
                        put("emailVerified", currentUser?.isEmailVerified ?: false)
                        put("isAnonymous", currentUser?.isAnonymous ?: false)
                        put("tenantId", currentUser?.tenantId ?: JSONObject.NULL)
                        put("providerInfo", providerArray)
                    }
                )
            } else {
                put("signedIn", currentUser != null)
            }
        }

        Log.e(TAG, "Firestore Error: $errInfo", exception)
    }
}
