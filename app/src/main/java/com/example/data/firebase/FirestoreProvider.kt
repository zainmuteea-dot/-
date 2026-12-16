package com.example.data.firebase

import android.content.Context
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

object FirestoreProvider {
    @Volatile
    private var instance: FirebaseFirestore? = null

    fun getDatabase(context: Context): FirebaseFirestore {
        return instance ?: synchronized(this) {
            instance ?: createDatabase(context.applicationContext).also { instance = it }
        }
    }

    private fun createDatabase(appContext: Context): FirebaseFirestore {
        val databaseId = appContext.getString(R.string.firestore_database_id)
        val firestore = FirebaseFirestore.getInstance(databaseId)
        runCatching {
            firestore.firestoreSettings = firestoreSettings {
                setLocalCacheSettings(
                    persistentCacheSettings {
                        setSizeBytes(100L * 1024L * 1024L)
                    }
                )
            }
        }
        return firestore
    }
}
