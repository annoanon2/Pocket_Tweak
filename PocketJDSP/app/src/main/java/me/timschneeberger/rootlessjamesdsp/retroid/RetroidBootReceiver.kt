package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import me.timschneeberger.rootlessjamesdsp.utils.Constants

class RetroidBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_LOCKED_BOOT_COMPLETED
        ) return

        val retroidPrefs = context.getSharedPreferences(
            RetroidPreferenceApplier.RETROID_PREFS,
            Context.MODE_PRIVATE
        )
        val appPrefs = context.getSharedPreferences(Constants.PREF_APP, Context.MODE_PRIVATE)

        val applyAtBoot = retroidPrefs.getBoolean(
            RetroidPreferenceApplier.KEY_APPLY_ON_BOOT,
            true
        )
        val poweredOn = appPrefs.getBoolean("powered_on", true)

        if (applyAtBoot && poweredOn) {
            Log.i("RetroidBoot", "Applying Retroid audio patch at boot")
            RetroidSystemPatch.enable(context)
        } else if (applyAtBoot) {
            Log.i("RetroidBoot", "Retroid JamesDSP is OFF; boot patch intentionally skipped")
        }
    }
}
