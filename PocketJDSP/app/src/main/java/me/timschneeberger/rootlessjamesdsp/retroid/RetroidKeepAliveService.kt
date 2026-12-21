package me.timschneeberger.rootlessjamesdsp.retroid

import android.app.Service
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.util.Log

/**
 * PocketTweak stays connected to this service. If Android's recents "Clear all" closes
 * PocketJDSP, the connection breaks and PocketTweak reconnects straight away, which starts
 * PocketJDSP again; its startup (MainApplication) then reopens the equalizer if it was on.
 * Only apps signed with the same key (PocketTweak) may connect.
 */
class RetroidKeepAliveService : Service() {
    private val binder = Binder()

    override fun onCreate() {
        super.onCreate()
        Log.i(TAG, "PocketTweak connected; PocketJDSP is running")
        RetroidDspSettingsGuard.init(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private companion object {
        private const val TAG = "RetroidKeepAlive"
    }
}
