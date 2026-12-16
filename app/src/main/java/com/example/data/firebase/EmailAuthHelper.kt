package com.example.data.firebase

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

sealed interface EmailAuthResult {
    data class Success(val user: FirebaseUser) : EmailAuthResult
    data class Failure(val message: String) : EmailAuthResult
}

object EmailAuthHelper {
    private const val TAG = "EmailAuthHelper"

    suspend fun signInWithEmail(email: String, password: String): EmailAuthResult {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            return EmailAuthResult.Failure("يرجى إدخال البريد الإلكتروني")
        }
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            return EmailAuthResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        }
        if (password.isEmpty()) {
            return EmailAuthResult.Failure("يرجى إدخال كلمة المرور")
        }

        return try {
            val result = Firebase.auth
                .signInWithEmailAndPassword(trimmedEmail, password)
                .await()
            val user = result.user
                ?: return EmailAuthResult.Failure("تعذر إكمال تسجيل الدخول، حاول مرة أخرى")
            EmailAuthResult.Success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Network error during email sign-in", e)
            EmailAuthResult.Failure("تعذر الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى")
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w(TAG, "Invalid user error: ${e.errorCode}", e)
            val msg = when (e.errorCode) {
                "ERROR_USER_DISABLED" -> "تم تعطيل هذا الحساب"
                else -> "الحساب غير موجود. تأكد من البريد الإلكتروني أو أنشئ الحساب في Firebase Console"
            }
            EmailAuthResult.Failure(msg)
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Invalid credentials error: ${e.errorCode}", e)
            val msg = when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> "صيغة البريد الإلكتروني غير صحيحة"
                "ERROR_WRONG_PASSWORD" -> "كلمة المرور غير صحيحة"
                else -> "البريد الإلكتروني أو كلمة المرور غير صحيحة"
            }
            EmailAuthResult.Failure(msg)
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException: ${e.errorCode}", e)
            val msg = when (e.errorCode) {
                "ERROR_INVALID_EMAIL" -> "صيغة البريد الإلكتروني غير صحيحة"
                "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
                    "البريد الإلكتروني أو كلمة المرور غير صحيحة"
                "ERROR_USER_NOT_FOUND" ->
                    "الحساب غير موجود. تأكد من البريد الإلكتروني أو أنشئه في Firebase Console"
                "ERROR_USER_DISABLED" -> "تم تعطيل هذا الحساب"
                "ERROR_TOO_MANY_REQUESTS" ->
                    "محاولات دخول كثيرة، انتظر قليلاً ثم أعد المحاولة"
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    "تسجيل الدخول بالإيميل وكلمة السر غير مفعّل في Firebase Console (فعّل Email/Password من Authentication)"
                else -> "فشل تسجيل الدخول: ${e.localizedMessage ?: e.errorCode}"
            }
            EmailAuthResult.Failure(msg)
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-in error", e)
            EmailAuthResult.Failure("حدث خطأ أثناء تسجيل الدخول: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            Firebase.auth.signOut()
        }
    }
}
