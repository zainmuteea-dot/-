package com.example.data.firebase

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface AuthActionResult {
    data class Success(val user: FirebaseUser) : AuthActionResult
    data object Cancelled : AuthActionResult
    data object NoCredential : AuthActionResult
    data class Failure(val message: String) : AuthActionResult
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return context.getString(resId).takeIf { it.isNotBlank() }
    }

    suspend fun attemptAutoSignIn(context: Context): AuthActionResult {
        val activity = context.findActivity() ?: return AuthActionResult.NoCredential
        val webClientId = resolveWebClientId(activity) ?: return AuthActionResult.NoCredential

        return try {
            val credentialManager = CredentialManager.create(activity)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()

            val result = credentialManager.getCredential(activity, request)
            handleCredential(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: NoCredentialException) {
            AuthActionResult.NoCredential
        } catch (_: GetCredentialCancellationException) {
            AuthActionResult.Cancelled
        } catch (e: GetCredentialException) {
            Log.d(TAG, "Silent auto sign-in unavailable: ${e.message}")
            AuthActionResult.NoCredential
        } catch (e: Exception) {
            Log.w(TAG, "Silent auto sign-in failed", e)
            AuthActionResult.NoCredential
        }
    }

    suspend fun signInWithGoogle(context: Context): AuthActionResult {
        val activity = context.findActivity()
            ?: return AuthActionResult.Failure("تعذر الوصول إلى شاشة التطبيق لتسجيل الدخول")
        val webClientId = resolveWebClientId(activity)
            ?: return AuthActionResult.Failure(
                "ملف إعدادات Firebase غير مكتمل (default_web_client_id مفقود)"
            )

        return try {
            val credentialManager = CredentialManager.create(activity)
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = credentialManager.getCredential(activity, request)
            handleCredential(result.credential)
        } catch (e: CancellationException) {
            throw e
        } catch (_: GetCredentialCancellationException) {
            AuthActionResult.Cancelled
        } catch (_: NoCredentialException) {
            AuthActionResult.Failure("لا يوجد حساب Google مضاف على الجهاز. أضف حساب Google من إعدادات الهاتف ثم أعد المحاولة.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "CredentialManager Google sign-in error", e)
            AuthActionResult.Failure("تعذر تسجيل الدخول بحساب Google: ${e.localizedMessage ?: "خطأ غير متوقع"}")
        } catch (e: Exception) {
            Log.e(TAG, "Firebase Google sign-in error", e)
            AuthActionResult.Failure("فشل الاتصال بخدمة المصادقة: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    private suspend fun handleCredential(credential: androidx.credentials.Credential): AuthActionResult {
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
            val firebaseCredential = GoogleAuthProvider.getCredential(
                googleIdTokenCredential.idToken,
                null
            )
            val authResult = Firebase.auth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user
                ?: return AuthActionResult.Failure("تعذر إكمال تسجيل الدخول بحساب Google")
            return AuthActionResult.Success(user)
        }
        return AuthActionResult.Failure("نوع بيانات الاعتماد غير مدعوم")
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            Firebase.auth.signOut()
            try {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state on sign out", e)
            }
        }
    }
}
