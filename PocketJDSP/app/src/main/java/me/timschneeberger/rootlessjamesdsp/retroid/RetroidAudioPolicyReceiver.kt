package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import me.timschneeberger.rootlessjamesdsp.service.RootAudioProcessorService
import me.timschneeberger.rootlessjamesdsp.utils.Constants

/**
 * Retroid private build: called by the temp-root setup script after audioserver/media restart.
 *
 * The stable delayed session-0 reopen + silent MEDIA warmup is preserved, but every stage now
 * respects the explicit JamesDSP power state. This prevents a late AudioPolicy broadcast from
 * reviving JamesDSP after the Quick Settings tile has been switched OFF.
 */
class RetroidAudioPolicyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pending = goAsync()
        val app = context.applicationContext

        Thread {
            try {
                Log.w(
                    TAG,
                    "Audio-policy restart receiver invoked: action=${intent?.action}"
                )

                RetroidDspSettingsGuard.init(app)

                if (!isPoweredOn(app)) {
                    Log.i(TAG, "JamesDSP power is OFF; skipping AudioPolicy recovery")
                    return@Thread
                }

                // Preserve the proven v37 settle window.
                Thread.sleep(2300L)

                if (!isPoweredOn(app)) {
                    Log.i(TAG, "JamesDSP switched OFF during settle delay; reopen cancelled")
                    return@Thread
                }

                requestLegacyReopen(
                    app,
                    "audio policy receiver delayed single legacy reopen 2300ms"
                )

                Thread.sleep(450L)

                if (!isPoweredOn(app)) {
                    Log.i(TAG, "JamesDSP switched OFF after reopen; stopping root service")
                    RootAudioProcessorService.stopService(app)
                    return@Thread
                }

                RetroidAudioWarmup.playMediaWarmup(
                    "audio policy receiver delayed legacy reopen"
                )

                Thread.sleep(900L)

                if (isPoweredOn(app)) {
                    RetroidDspSettingsGuard.restoreIfNeeded(
                        app,
                        "audio policy receiver verify after media warmup",
                        force = false
                    )
                }
            } catch (t: Throwable) {
                Log.e(TAG, "Audio-policy receiver failed", t)
            } finally {
                pending.finish()
            }
        }.start()
    }

    private fun isPoweredOn(context: Context): Boolean =
        context.getSharedPreferences(Constants.PREF_APP, Context.MODE_PRIVATE)
            .getBoolean("powered_on", true)

    private fun requestLegacyReopen(context: Context, reason: String) {
        try {
            Log.w(TAG, "Requesting delayed safe root legacy session reopen after $reason")
            RootAudioProcessorService.updateLegacyMode(context, true)
        } catch (t: Throwable) {
            Log.e(TAG, "Delayed safe root legacy session reopen failed after $reason", t)
        }
    }

    private companion object {
        private const val TAG = "RetroidAudioPolicy"
    }
}
