package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process
import me.timschneeberger.rootlessjamesdsp.utils.Constants
import me.timschneeberger.rootlessjamesdsp.utils.extensions.ContextExtensions.sendLocalBroadcast

/**
 * Fine volume for Pocket_Tweak. Android's media volume only moves in whole levels (usually 15), so
 * Pocket_Tweak sets the nearest level above the volume you want and asks PocketJDSP for the small
 * remaining cut (a few dB). The cut lives in its own file, never in your EQ presets, and is added to
 * the output gain. Only apps signed with the same key as PocketJDSP (Pocket_Tweak) may call this.
 */
class FineVolumeProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val context = context ?: return null
        val caller = Binder.getCallingUid()
        if (caller != Process.myUid() &&
            context.packageManager.checkSignatures(caller, Process.myUid()) != PackageManager.SIGNATURE_MATCH)
            throw SecurityException("Fine volume is only for Pocket_Tweak")
        val identity = Binder.clearCallingIdentity()
        try {
            val result = Bundle()
            when (method) {
                "set" -> {
                    val trim = (extras?.getFloat("trim_db", 0f) ?: 0f).coerceIn(MIN_TRIM_DB, 0f)
                    if (trimDb(context) != trim) {
                        prefs(context).edit().putFloat(KEY_TRIM, trim).apply()
                        context.sendLocalBroadcast(Intent(Constants.ACTION_PREFERENCES_UPDATED))
                    }
                }
                "status" -> Unit
                else -> return null
            }
            result.putBoolean("powered", context.getSharedPreferences(Constants.PREF_APP, Context.MODE_PRIVATE)
                .getBoolean("powered_on", true))
            result.putFloat("trim_db", trimDb(context))
            return result
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val PREFS = "fine_volume"
        private const val KEY_TRIM = "trim_db"
        /** One Android level is never more than this many dB on the speaker curve's top half. */
        const val MIN_TRIM_DB = -12f

        private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        /** The cut to add to the output gain (0 when Pocket_Tweak is at a whole Android level). */
        fun trimDb(context: Context): Float = prefs(context).getFloat(KEY_TRIM, 0f)
    }
}
