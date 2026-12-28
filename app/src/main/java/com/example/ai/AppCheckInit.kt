package com.example.ai

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

// App Check contract keys defined by Firebase SDK and the runtime harness.
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

private val DEBUG_TOKEN_UUID_REGEX = Regex(
    "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
)

private fun ensureFirebaseAppInitialized(context: Context) {
    if (FirebaseApp.getApps(context).isEmpty()) {
        FirebaseApp.initializeApp(context)
    }
}

private fun getDebugAppCheckPrefs(context: Context) = run {
    ensureFirebaseAppInitialized(context)
    val persistenceKey = FirebaseApp.getInstance().persistenceKey
    context.getSharedPreferences(
        "$DEBUG_STORE_PREFIX$persistenceKey",
        Context.MODE_PRIVATE
    )
}

fun isValidAppCheckDebugToken(token: String): Boolean =
    DEBUG_TOKEN_UUID_REGEX.matches(token.trim())

/**
 * Debug-only helper that reads the active Firebase App Check debug secret.
 * If none exists yet, generates a UUID and persists it synchronously with commit()
 * so DebugAppCheckProviderFactory and the Settings UI show the exact same token.
 */
fun getAppCheckDebugToken(context: Context): String {
    if (!BuildConfig.DEBUG) return ""
    return runCatching {
        val prefs = getDebugAppCheckPrefs(context)
        val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
        if (existing.isNotEmpty()) {
            existing
        } else {
            val generated = UUID.randomUUID().toString()
            // CRITICAL: MUST use commit() instead of apply() so the secret is written
            // synchronously before DebugAppCheckProviderFactory reads it.
            prefs.edit().putString(DEBUG_SECRET_KEY, generated).commit()
            generated
        }
    }.getOrDefault("")
}

/**
 * Debug-only helper that persists a custom debug token generated in Firebase Console.
 * Uses synchronous commit() so the new token is guaranteed on disk before restart.
 */
fun saveAppCheckDebugToken(context: Context, rawToken: String): Boolean {
    if (!BuildConfig.DEBUG) return false
    val cleaned = rawToken.trim()
    if (!isValidAppCheckDebugToken(cleaned)) return false
    return runCatching {
        val prefs = getDebugAppCheckPrefs(context)
        // CRITICAL: MUST use commit() instead of apply() for App Check debug secret storage.
        prefs.edit().putString(DEBUG_SECRET_KEY, cleaned).commit()
    }.getOrDefault(false)
}

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        // 1. Ensure FirebaseApp is initialized
        ensureFirebaseAppInitialized(context)

        if (BuildConfig.DEBUG) {
            // 2. Debug: Read debug token from Intent extra or keep/create persistent secret
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val prefs = getDebugAppCheckPrefs(context)

            if (!debugToken.isNullOrEmpty() && isValidAppCheckDebugToken(debugToken)) {
                // CRITICAL: MUST use commit() instead of apply() so the secret is written
                // synchronously before DebugAppCheckProviderFactory reads it.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured successfully from Intent extra.")
            } else {
                val existing = prefs.getString(DEBUG_SECRET_KEY, null)?.trim().orEmpty()
                if (existing.isEmpty()) {
                    val generated = UUID.randomUUID().toString()
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, generated)
                        .commit()
                    Log.d(TAG, "Generated and persisted new App Check debug secret.")
                } else {
                    Log.d(TAG, "Using existing persisted App Check debug secret.")
                }
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            // 3. Release: Look up recaptcha_site_key safely without throwing Resources.NotFoundException
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}
