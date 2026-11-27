package com.example

import android.app.Application
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import org.maplibre.android.MapLibre

class WorldlotApp : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            MapLibre.getInstance(this)
        } catch (t: Throwable) {
            Log.w("WorldlotApp", "MapLibre native init skipped: ${t.message}")
        }
        try {
            FirebaseApp.initializeApp(this)
            if (BuildConfig.DEBUG) {
                FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
            }
        } catch (e: Exception) {
            Log.w("WorldlotApp", "Firebase/App Check initialization deferred: ${e.message}")
        }
    }
}
