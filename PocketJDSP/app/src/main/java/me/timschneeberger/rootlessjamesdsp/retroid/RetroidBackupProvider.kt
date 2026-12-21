package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

/**
 * Lets PocketTweak include PocketJDSP's profiles in its configuration backup. Guarded by a
 * signature permission, so only apps signed with the same key (PocketTweak) can call it.
 */
class RetroidBackupProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val context = context ?: return Bundle()
        return when (method) {
            "export" -> Bundle().apply { putString("json", RetroidCustomProfiles.backup(context)) }
            "import" -> Bundle().apply {
                val ok = runCatching { RetroidCustomProfiles.restore(context, extras?.getString("json") ?: "{}") }.isSuccess
                putBoolean("ok", ok)
            }
            else -> Bundle()
        }
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int = 0
}
