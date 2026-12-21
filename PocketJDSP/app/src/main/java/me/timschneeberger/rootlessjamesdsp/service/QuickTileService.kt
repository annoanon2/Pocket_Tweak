package me.timschneeberger.rootlessjamesdsp.service

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import me.timschneeberger.rootlessjamesdsp.MainApplication
import me.timschneeberger.rootlessjamesdsp.R
import me.timschneeberger.rootlessjamesdsp.retroid.RetroidAudioWarmup
import me.timschneeberger.rootlessjamesdsp.retroid.RetroidDspSettingsGuard
import me.timschneeberger.rootlessjamesdsp.retroid.RetroidSystemPatch
import me.timschneeberger.rootlessjamesdsp.utils.Constants
import me.timschneeberger.rootlessjamesdsp.utils.EngineUtils.toggleEnginePower
import me.timschneeberger.rootlessjamesdsp.utils.SdkCheck
import me.timschneeberger.rootlessjamesdsp.utils.extensions.ContextExtensions.registerLocalReceiver
import me.timschneeberger.rootlessjamesdsp.utils.extensions.ContextExtensions.unregisterLocalReceiver
import me.timschneeberger.rootlessjamesdsp.utils.extensions.PermissionExtensions.hasProjectMediaAppOp
import me.timschneeberger.rootlessjamesdsp.utils.isRootless
import me.timschneeberger.rootlessjamesdsp.utils.preferences.Preferences
import org.koin.android.ext.android.inject
import org.koin.core.component.KoinComponent
import java.util.concurrent.atomic.AtomicInteger

class QuickTileService : TileService(),
    SharedPreferences.OnSharedPreferenceChangeListener, KoinComponent {

    private val app
        get() = application as MainApplication

    private val preferences: Preferences.App by inject()

    private val broadcastReceiver: BroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Constants.ACTION_SERVICE_STARTED,
                Constants.ACTION_SERVICE_STOPPED -> updateState()
            }
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (key == getString(R.string.key_powered_on)) {
            updateState()
        }
    }

    override fun onStartListening() {
        updateState()

        registerLocalReceiver(broadcastReceiver, IntentFilter().apply {
            addAction(Constants.ACTION_SERVICE_STARTED)
            addAction(Constants.ACTION_SERVICE_STOPPED)
        })
        preferences.registerOnSharedPreferenceChangeListener(this)

        super.onStartListening()
    }

    override fun onStopListening() {
        preferences.unregisterOnSharedPreferenceChangeListener(this)
        unregisterLocalReceiver(broadcastReceiver)
        super.onStopListening()
    }

    private fun isEffectEnabled(): Boolean {
        return (isRootless() && BaseAudioProcessorService.activeServices > 0) ||
            (!isRootless() && preferences.get<Boolean>(R.string.key_powered_on))
    }

    private fun updateState() {
        qsTile?.let { tile ->
            tile.state = if (isEffectEnabled()) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            tile.updateTile()
        }
    }

    override fun onClick() {
        super.onClick()

        val turnOn = qsTile?.let { it.state != Tile.STATE_ACTIVE } ?: return

        if (!isRootless()) {
            toggleRetroidSystemPower(turnOn)
            return
        }

        // Keep upstream rootless behavior untouched.
        toggleEnginePower(turnOn) { intent ->
            val pending = PendingIntent.getActivity(
                app,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE
            )

            if (app.mediaProjectionStartIntent == null &&
                !hasProjectMediaAppOp() &&
                !SdkCheck.isVanillaIceCream
            ) {
                if (SdkCheck.isUpsideDownCake) {
                    startActivityAndCollapse(pending)
                } else {
                    startActivityAndCollapse(intent)
                }
            } else {
                startActivity(intent)
            }
        }
    }

    /**
     * Retroid build: this tile represents the complete RetroidJamesDSP state.
     *
     * OFF restores the original vendor audio mounts and restarts audioserver/media.
     * ON installs the Retroid audio patch again. jdsp.setup.sh broadcasts
     * RetroidAudioPolicyReceiver, which owns the already-proven delayed session-0 reopen
     * and silent MEDIA warmup sequence. We deliberately do not duplicate that sequence here.
     */
    private fun toggleRetroidSystemPower(turnOn: Boolean) {
        val generation = transitionGeneration.incrementAndGet()

        // Update UI intent immediately. The worker will roll this back if the root transition fails.
        preferences.set(R.string.key_powered_on, turnOn)
        updateState()

        Thread {
            synchronized(transitionLock) {
                // If this request became stale before it even started, the newer request wins.
                if (generation != transitionGeneration.get()) {
                    Log.i(TAG, "Ignoring stale Quick Settings transition")
                    return@synchronized
                }

                if (turnOn) {
                    enableRetroidSystem(generation)
                } else {
                    disableRetroidSystem(generation)
                }
            }
        }.start()
    }

    private fun disableRetroidSystem(generation: Int) {
        try {
            Log.w(TAG, "Quick Settings OFF: releasing JamesDSP and restoring vendor audio")

            // Disable/release the active effect before removing its library and audio config.
            app.rootSessionDatabase.enabled = false
            app.rootSessionDatabase.clearSessions()
            RootAudioProcessorService.stopService(app)

            val result = RetroidSystemPatch.disable(app)

            if (generation != transitionGeneration.get()) {
                Log.i(TAG, "OFF completed, but a newer transition is pending")
                return
            }

            result.fold(
                onSuccess = {
                    Log.w(TAG, "Quick Settings OFF: original Retroid audio configuration restored")
                },
                onFailure = { error ->
                    Log.e(TAG, "Quick Settings OFF failed", error)

                    // Cleanup failed, so the Retroid patch may still be mounted.
                    // Restore logical ON state and safely recreate session 0.
                    preferences.set(R.string.key_powered_on, true)
                    app.rootSessionDatabase.enabled = true
                    recoverSessionAfterFailedDisable()
                }
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Quick Settings OFF transition failed", t)
            if (generation == transitionGeneration.get()) {
                preferences.set(R.string.key_powered_on, true)
                app.rootSessionDatabase.enabled = true
                recoverSessionAfterFailedDisable()
            }
        } finally {
            updateState()
        }
    }

    private fun enableRetroidSystem(generation: Int) {
        try {
            Log.w(TAG, "Quick Settings ON: installing Retroid audio patch")

            app.rootSessionDatabase.enabled = true
            RetroidDspSettingsGuard.restoreIfNeeded(
                app,
                "Quick Settings full-system ON",
                force = false
            )

            val result = RetroidSystemPatch.enable(app)

            if (generation != transitionGeneration.get()) {
                Log.i(TAG, "ON completed, but a newer transition is pending")
                return
            }

            result.fold(
                onSuccess = {
                    Log.w(
                        TAG,
                        "Quick Settings ON: Retroid audio patch installed; " +
                            "AudioPolicy receiver will reopen session 0"
                    )
                },
                onFailure = { error ->
                    Log.e(TAG, "Quick Settings ON failed", error)
                    preferences.set(R.string.key_powered_on, false)
                    app.rootSessionDatabase.enabled = false
                    app.rootSessionDatabase.clearSessions()
                    RootAudioProcessorService.stopService(app)
                }
            )
        } catch (t: Throwable) {
            Log.e(TAG, "Quick Settings ON transition failed", t)
            if (generation == transitionGeneration.get()) {
                preferences.set(R.string.key_powered_on, false)
                app.rootSessionDatabase.enabled = false
                app.rootSessionDatabase.clearSessions()
                RootAudioProcessorService.stopService(app)
            }
        } finally {
            updateState()
        }
    }

    private fun recoverSessionAfterFailedDisable() {
        Thread {
            try {
                Thread.sleep(500L)
                if (!preferences.get<Boolean>(R.string.key_powered_on)) return@Thread

                RootAudioProcessorService.updateLegacyMode(app, true)
                Thread.sleep(450L)

                if (!preferences.get<Boolean>(R.string.key_powered_on)) return@Thread
                RetroidAudioWarmup.playMediaWarmup(
                    "Quick Settings recovery after failed system disable"
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to recover JamesDSP after unsuccessful OFF transition", t)
            }
        }.start()
    }

    private companion object {
        private const val TAG = "RetroidQuickTile"
        private val transitionGeneration = AtomicInteger(0)
        private val transitionLock = Any()
    }
}
