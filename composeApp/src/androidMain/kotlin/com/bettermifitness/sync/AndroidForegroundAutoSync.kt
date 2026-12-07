package com.bettermifitness.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.bettermifitness.sync.data.preferences.SyncPreferences
import com.bettermifitness.sync.sync.SyncCoordinator
import com.bettermifitness.sync.sync.SyncOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

/**
 * Mirrors iOS scenePhase.active: when Auto-sync is on, run a full-range sync
 * as the app comes to foreground (user-configured range).
 */
object AndroidForegroundAutoSync {
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private var registered = false
    private lateinit var appContext: Context

    fun register(context: Context) {
        if (registered) return
        registered = true
        appContext = context.applicationContext
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    scope.launch { runIfEnabled() }
                }
            },
        )
    }

    private suspend fun runIfEnabled() {
        try {
            val prefs = KoinPlatform.getKoin().get<SyncPreferences>()
            if (!prefs.autoSync.first()) return
            offerBatteryOptimizationExemptionOnce()
            val coordinator = KoinPlatform.getKoin().get<SyncCoordinator>()
            val outcome = coordinator.run(
                rangeDaysOverride = 0,
                requireAutoSync = true,
                requestHealthPermissions = false,
                recordAsBackground = false,
                resetProgress = false,
                userInitiated = false,
            )
            // Permission UI is not available from ProcessLifecycle; user must grant on Sync screen once.
            if (outcome is SyncOutcome.Failed) {
                android.util.Log.w("AndroidForegroundAutoSync", "sync failed: ${outcome.message}")
            }
        } catch (e: Exception) {
            android.util.Log.w("AndroidForegroundAutoSync", "sync error", e)
        }
    }

    /**
     * Background sync only runs reliably when the OS does not put the app to sleep.
     * Asks once, and only after the user turned Auto-sync on, for the standard system
     * "allow background activity" exemption. The ask is remembered and never repeated.
     */
    private fun offerBatteryOptimizationExemptionOnce() {
        try {
            val prefs = appContext.getSharedPreferences(UI_PREFS, Context.MODE_PRIVATE)
            if (prefs.getBoolean(KEY_BATTERY_PROMPTED, false)) return
            val power = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            if (power.isIgnoringBatteryOptimizations(appContext.packageName)) return
            prefs.edit().putBoolean(KEY_BATTERY_PROMPTED, true).apply()
            appContext.startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                    .setData(Uri.parse("package:${appContext.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            android.util.Log.w("AndroidForegroundAutoSync", "battery exemption prompt failed", e)
        }
    }

    private const val UI_PREFS = "ui_prefs"
    private const val KEY_BATTERY_PROMPTED = "battery_opt_prompted"
}
