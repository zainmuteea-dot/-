package com.example.data.firebase

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID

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

sealed interface CashierProvisionResult {
    data object Created : CashierProvisionResult
    data object AlreadyExists : CashierProvisionResult
    data class Failure(val message: String) : CashierProvisionResult
}

sealed interface PasswordResetResult {
    data object Sent : PasswordResetResult
    data class Failure(val message: String) : PasswordResetResult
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
                else -> "الحساب غير موجود. تأكد من البريد الإلكتروني أو اضغط (إنشاء حساب جديد) إذا كنت موظفاً جديداً"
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
            EmailAuthResult.Failure(mapAuthError(e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-in error", e)
            EmailAuthResult.Failure("حدث خطأ أثناء تسجيل الدخول: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String
    ): EmailAuthResult {
        val trimmedEmail = email.trim()
        val trimmedName = displayName.trim()
        if (trimmedName.length < 2) {
            return EmailAuthResult.Failure("يرجى إدخال اسم المستخدم (حرفين على الأقل)")
        }
        if (trimmedEmail.isEmpty()) {
            return EmailAuthResult.Failure("يرجى إدخال البريد الإلكتروني")
        }
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            return EmailAuthResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        }
        if (password.length < 6) {
            return EmailAuthResult.Failure("كلمة المرور يجب أن تكون 6 أحرف على الأقل")
        }

        return try {
            val result = Firebase.auth
                .createUserWithEmailAndPassword(trimmedEmail, password)
                .await()
            val user = result.user
                ?: return EmailAuthResult.Failure("تعذر إنشاء الحساب، حاول مرة أخرى")
            runCatching {
                user.updateProfile(
                    userProfileChangeRequest { this.displayName = trimmedName.take(80) }
                ).await()
            }
            EmailAuthResult.Success(user)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Network error during email sign-up", e)
            EmailAuthResult.Failure("تعذر الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى")
        } catch (e: FirebaseAuthWeakPasswordException) {
            EmailAuthResult.Failure("كلمة المرور ضعيفة جداً، يرجى اختيار كلمة مرور أقوى (6 أحرف فأكثر)")
        } catch (e: FirebaseAuthUserCollisionException) {
            EmailAuthResult.Failure("هذا البريد الإلكتروني مسجل مسبقاً، اختر (تسجيل الدخول) بدلاً من ذلك")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            EmailAuthResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException during sign-up: ${e.errorCode}", e)
            EmailAuthResult.Failure(mapAuthError(e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected sign-up error", e)
            EmailAuthResult.Failure("حدث خطأ أثناء إنشاء الحساب: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    private fun mapAuthError(e: FirebaseAuthException): String = when (e.errorCode) {
        "ERROR_INVALID_EMAIL" -> "صيغة البريد الإلكتروني غير صحيحة"
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
            "البريد الإلكتروني أو كلمة المرور غير صحيحة"
        "ERROR_USER_NOT_FOUND" ->
            "الحساب غير موجود. تأكد من البريد أو أنشئ حساباً جديداً"
        "ERROR_EMAIL_ALREADY_IN_USE" ->
            "هذا البريد الإلكتروني مسجل مسبقاً، استخدم شاشة تسجيل الدخول"
        "ERROR_WEAK_PASSWORD" ->
            "كلمة المرور ضعيفة جداً (يجب أن تكون 6 أحرف على الأقل)"
        "ERROR_USER_DISABLED" -> "تم تعطيل هذا الحساب"
        "ERROR_TOO_MANY_REQUESTS" ->
            "محاولات كثيرة، انتظر قليلاً ثم أعد المحاولة"
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "تسجيل الدخول بالإيميل وكلمة السر غير مفعّل في Firebase Console"
        else -> "فشل المصادقة: ${e.localizedMessage ?: e.errorCode}"
    }

    /**
     * Provisions a new cashier email/password account using a temporary secondary FirebaseApp
     * so the currently signed-in manager session is never interrupted or replaced.
     * The plaintext password is never persisted or logged.
     */
    suspend fun provisionCashierAccount(
        context: Context,
        displayName: String,
        email: String,
        password: String
    ): CashierProvisionResult {
        val trimmedEmail = email.trim()
        val trimmedName = displayName.trim()
        if (trimmedEmail.isEmpty() || !trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            return CashierProvisionResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        }
        if (password.length < 6) {
            return CashierProvisionResult.Failure("كلمة المرور يجب أن تكون 6 أحرف على الأقل")
        }

        val primaryApp = try {
            FirebaseApp.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "Primary FirebaseApp unavailable", e)
            return CashierProvisionResult.Failure("تعذر الوصول لخدمة المصادقة")
        }

        val tempAppName = "cashier_provision_${UUID.randomUUID()}"
        val secondaryApp = try {
            FirebaseApp.initializeApp(context.applicationContext, primaryApp.options, tempAppName)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize secondary FirebaseApp", e)
            return CashierProvisionResult.Failure("تعذر تهيئة خدمة إنشاء الحساب")
        }

        return try {
            val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
            val result = secondaryAuth
                .createUserWithEmailAndPassword(trimmedEmail, password)
                .await()
            val user = result.user
                ?: return CashierProvisionResult.Failure("تعذر إنشاء حساب الكاشير، حاول مرة أخرى")
            if (trimmedName.isNotEmpty()) {
                runCatching {
                    user.updateProfile(
                        userProfileChangeRequest { this.displayName = trimmedName.take(80) }
                    ).await()
                }
            }
            CashierProvisionResult.Created
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Network error during cashier account provisioning", e)
            CashierProvisionResult.Failure("تعذر الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى")
        } catch (e: FirebaseAuthUserCollisionException) {
            CashierProvisionResult.AlreadyExists
        } catch (e: FirebaseAuthWeakPasswordException) {
            CashierProvisionResult.Failure("كلمة المرور ضعيفة جداً (يجب أن تكون 6 أحرف على الأقل)")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            CashierProvisionResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException during cashier provisioning: ${e.errorCode}", e)
            CashierProvisionResult.Failure(mapAuthError(e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during cashier provisioning", e)
            CashierProvisionResult.Failure("حدث خطأ أثناء إنشاء حساب الكاشير: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        } finally {
            withContext(NonCancellable) {
                runCatching { FirebaseAuth.getInstance(secondaryApp).signOut() }
                runCatching { secondaryApp.delete() }
            }
        }
    }

    suspend fun sendPasswordResetEmail(email: String): PasswordResetResult {
        val trimmedEmail = email.trim()
        if (trimmedEmail.isEmpty()) {
            return PasswordResetResult.Failure("يرجى إدخال البريد الإلكتروني أولاً")
        }
        if (!trimmedEmail.contains("@") || !trimmedEmail.contains(".")) {
            return PasswordResetResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        }
        return try {
            Firebase.auth.sendPasswordResetEmail(trimmedEmail).await()
            PasswordResetResult.Sent
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            Log.w(TAG, "Network error during password reset", e)
            PasswordResetResult.Failure("تعذر الاتصال بالإنترنت، تحقق من الشبكة وحاول مرة أخرى")
        } catch (e: FirebaseAuthInvalidUserException) {
            PasswordResetResult.Failure("لا يوجد حساب مسجل بهذا البريد الإلكتروني")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            PasswordResetResult.Failure("صيغة البريد الإلكتروني غير صحيحة")
        } catch (e: FirebaseAuthException) {
            Log.e(TAG, "FirebaseAuthException during password reset: ${e.errorCode}", e)
            PasswordResetResult.Failure(mapAuthError(e))
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected error during password reset", e)
            PasswordResetResult.Failure("تعذر إرسال رابط إعادة التعيين: ${e.localizedMessage ?: "تحقق من الإنترنت"}")
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable) {
            Firebase.auth.signOut()
        }
    }
}
