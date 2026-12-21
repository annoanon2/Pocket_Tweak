package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import me.timschneeberger.rootlessjamesdsp.utils.Constants
import kotlin.math.abs

/**
 * Retroid private build: keep the selected Retroid DSP profile sticky.
 *
 * The DSP parameters remain guarded, but the user's power state is intentionally not locked.
 * A missing power preference is initialized once; after that, an explicit OFF from the app or
 * Quick Settings tile is respected.
 */
object RetroidDspSettingsGuard : SharedPreferences.OnSharedPreferenceChangeListener {
    private const val TAG = "RetroidDspGuard"

    private const val OUTPUT = Constants.PREF_OUTPUT
    private const val GRAPHIC_EQ = Constants.PREF_GEQ
    private const val STEREO_WIDE = Constants.PREF_STEREOWIDE
    private const val AUDIO_FORMAT = "audio_format"
    private const val APP = Constants.PREF_APP

    private const val KEY_LIMITER_THRESHOLD = "limiter_threshold"
    private const val KEY_LIMITER_RELEASE = "limiter_release"
    private const val KEY_OUTPUT_POSTGAIN = "output_postgain"
    private const val KEY_GEQ_ENABLE = "geq_enable"
    private const val KEY_GEQ_NODES = "geq_nodes"
    private const val KEY_STEREOWIDE_ENABLE = "stereowide_enable"
    private const val KEY_STEREOWIDE_MODE = "stereowide_mode"
    private const val KEY_AUDIOFORMAT_PROCESSING = "audioformat_processing"
    private const val KEY_POWERED_ON = "powered_on"

    private const val EXPECTED_LIMITER_THRESHOLD = -0.10f
    private const val EXPECTED_LIMITER_RELEASE = 500.00f
    private const val EXPECTED_STEREOWIDE_MODE = 2.0f

    @Volatile private var appContext: Context? = null
    @Volatile private var restoring = false
    @Volatile private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        val app = context.applicationContext
        appContext = app
        register(app, OUTPUT)
        register(app, GRAPHIC_EQ)
        register(app, STEREO_WIDE)
        register(app, AUDIO_FORMAT)
        initialized = true
        Log.i(TAG, "DSP settings guard initialized")
        restoreIfNeeded(app, "init", force = true)
    }

    fun restoreIfNeeded(context: Context, reason: String, force: Boolean = false) {
        val app = context.applicationContext
        // Editing freely in the full equalizer: leave the user's settings alone.
        if (RetroidCustomProfiles.isManual(app)) return
        val preset = activePreset(app) ?: seedDefaultPreset(app, reason)

        synchronized(this) {
            if (restoring) return
            restoring = true
            try {
                var changed = false
                changed = guardOutput(app, preset, force) || changed
                changed = guardGraphicEq(app, preset, force) || changed
                changed = guardStereoWide(app, preset, force) || changed
                changed = guardAudioFormat(app, force) || changed
                changed = seedPowerStateIfMissing(app) || changed
                changed = upgradeProfile(app, preset) || changed

                if (changed) {
                    Log.w(TAG, "Restored locked DSP profile '${preset.title}' after $reason")
                    logCurrentValues(app, preset, "after restore: $reason")
                    notifyPreferencesUpdated(app)
                } else {
                    Log.i(TAG, "DSP profile '${preset.title}' already locked ($reason)")
                    logCurrentValues(app, preset, "already locked: $reason")
                }
            } finally {
                restoring = false
            }
        }
    }

    override fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences?, key: String?) {
        if (restoring || key == null) return
        if (key !in watchedKeys) return
        val ctx = appContext ?: return
        Log.w(TAG, "Observed DSP preference change: $key")
        restoreIfNeeded(ctx, "preference change '$key'", force = false)
    }

    /**
     * PocketJDSP 1.3/1.4: the Pocket Tweak Profile gained dynamic bass boost (now 6 dB). Profiles
     * picked before the update get the new values once, without the profile being picked again.
     */
    private fun upgradeProfile(context: Context, preset: RetroidPreset): Boolean {
        val prefs = context.getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE)
        if (preset.id != RetroidPresets.pocket5.id || prefs.getInt("profile_revision", 0) >= 3) return false
        RetroidPreferenceApplier.applyExtras(context, preset)
        prefs.edit().putInt("profile_revision", 3).commit()
        Log.w(TAG, "Upgraded '${preset.title}' to revision 3 (bass boost 6 dB)")
        return true
    }

    /** 1.5.1 briefly called it "pocket_tweak profile"; 1.5.2 restores the name, and saved names follow once. */
    private const val LEGACY_POCKET5_TITLE = "pocket_tweak profile"

    private fun renameLegacyTitle(context: Context, preset: RetroidPreset) {
        if (preset.id != RetroidPresets.pocket5.id) return
        val retroidPrefs = context.getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE)
        if (retroidPrefs.getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, null) == LEGACY_POCKET5_TITLE)
            retroidPrefs.edit().putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, preset.title).commit()
        val varPrefs = context.getSharedPreferences(Constants.PREF_VAR, Context.MODE_PRIVATE)
        if (varPrefs.getString("retroid_last_preset", null) == LEGACY_POCKET5_TITLE)
            varPrefs.edit().putString("retroid_last_preset", preset.title).commit()
    }

    private fun register(context: Context, name: String) {
        context.getSharedPreferences(name, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(this)
    }

    private fun seedDefaultPreset(context: Context, reason: String): RetroidPreset {
        // PocketJDSP: a Retroid Pocket 5 starts on PocketTweak's RP5 profile.
        val pocket5 = android.os.Build.MODEL?.contains("Pocket 5", ignoreCase = true) == true
        val preset = if (pocket5) RetroidPresets.pocket5 else RetroidPresets.all.firstOrNull { it.id == "flip2_quiet" }
            ?: RetroidPresets.all.first { it.title == "Flip 2 Quiet" }
        if (pocket5) RetroidPreferenceApplier.applyExtras(context, preset)
        context.getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE).edit()
            .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, preset.id)
            .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, preset.title)
            .commit()
        context.getSharedPreferences(Constants.PREF_VAR, Context.MODE_PRIVATE).edit()
            .putString("retroid_last_preset", preset.title)
            .commit()
        Log.w(TAG, "Seeded default Retroid preset '${preset.title}' ($reason)")
        return preset
    }

    private fun activePreset(context: Context): RetroidPreset? {
        val retroidPrefs = context.getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE)
        val id = retroidPrefs.getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, null)
        val byId = RetroidCustomProfiles.find(context, id)
        if (byId != null) {
            renameLegacyTitle(context, byId)
            return byId
        }

        val title = context.getSharedPreferences(Constants.PREF_VAR, Context.MODE_PRIVATE)
            .getString("retroid_last_preset", null)
        val byTitle = RetroidPresets.all.firstOrNull { it.title == title }
            ?: RetroidPresets.pocket5.takeIf { title == LEGACY_POCKET5_TITLE }
        if (byTitle != null) {
            retroidPrefs.edit()
                .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, byTitle.id)
                .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, byTitle.title)
                .commit()
            Log.w(TAG, "Recovered active Retroid preset from var namespace: ${byTitle.title}")
            return byTitle
        }

        return null
    }

    private fun guardOutput(context: Context, preset: RetroidPreset, force: Boolean): Boolean {
        val prefs = context.getSharedPreferences(OUTPUT, Context.MODE_PRIVATE)
        val needsWrite = force ||
            !floatClose(prefs.getFloat(KEY_LIMITER_THRESHOLD, Float.NaN), EXPECTED_LIMITER_THRESHOLD) ||
            !floatClose(prefs.getFloat(KEY_LIMITER_RELEASE, Float.NaN), EXPECTED_LIMITER_RELEASE) ||
            !floatClose(prefs.getFloat(KEY_OUTPUT_POSTGAIN, Float.NaN), preset.postGain)
        if (!needsWrite) return false
        prefs.edit()
            .putFloat(KEY_LIMITER_THRESHOLD, EXPECTED_LIMITER_THRESHOLD)
            .putFloat(KEY_LIMITER_RELEASE, EXPECTED_LIMITER_RELEASE)
            .putFloat(KEY_OUTPUT_POSTGAIN, preset.postGain)
            .commit()
        return true
    }

    private fun guardGraphicEq(context: Context, preset: RetroidPreset, force: Boolean): Boolean {
        val prefs = context.getSharedPreferences(GRAPHIC_EQ, Context.MODE_PRIVATE)
        val needsWrite = force ||
            !prefs.getBoolean(KEY_GEQ_ENABLE, false) ||
            prefs.getString(KEY_GEQ_NODES, null) != preset.graphicEq
        if (!needsWrite) return false
        prefs.edit()
            .putBoolean(KEY_GEQ_ENABLE, true)
            .putString(KEY_GEQ_NODES, preset.graphicEq)
            .commit()
        return true
    }

    private fun guardStereoWide(context: Context, preset: RetroidPreset, force: Boolean): Boolean {
        val prefs = context.getSharedPreferences(STEREO_WIDE, Context.MODE_PRIVATE)
        val mode = if (preset.stereoWide) EXPECTED_STEREOWIDE_MODE else 0.0f
        val needsWrite = force ||
            prefs.getBoolean(KEY_STEREOWIDE_ENABLE, !preset.stereoWide) != preset.stereoWide ||
            !floatClose(prefs.getFloat(KEY_STEREOWIDE_MODE, Float.NaN), mode)
        if (!needsWrite) return false
        prefs.edit()
            .putBoolean(KEY_STEREOWIDE_ENABLE, preset.stereoWide)
            .putFloat(KEY_STEREOWIDE_MODE, mode)
            .commit()
        return true
    }

    private fun guardAudioFormat(context: Context, force: Boolean): Boolean {
        val prefs = context.getSharedPreferences(AUDIO_FORMAT, Context.MODE_PRIVATE)
        val needsWrite = force || !prefs.getBoolean(KEY_AUDIOFORMAT_PROCESSING, false)
        if (!needsWrite) return false
        prefs.edit().putBoolean(KEY_AUDIOFORMAT_PROCESSING, true).commit()
        return true
    }

    private fun seedPowerStateIfMissing(context: Context): Boolean {
        val prefs = context.getSharedPreferences(APP, Context.MODE_PRIVATE)
        if (prefs.contains(KEY_POWERED_ON)) return false
        prefs.edit().putBoolean(KEY_POWERED_ON, true).commit()
        Log.i(TAG, "Initialized missing DSP power state to ON")
        return true
    }

    private fun notifyPreferencesUpdated(context: Context) {
        RetroidPreferenceApplier.notifyJamesDsp(context)
    }

    private fun logCurrentValues(context: Context, preset: RetroidPreset, reason: String) {
        val out = context.getSharedPreferences(OUTPUT, Context.MODE_PRIVATE)
        val geq = context.getSharedPreferences(GRAPHIC_EQ, Context.MODE_PRIVATE)
        val stereo = context.getSharedPreferences(STEREO_WIDE, Context.MODE_PRIVATE)
        val fmt = context.getSharedPreferences(AUDIO_FORMAT, Context.MODE_PRIVATE)
        val app = context.getSharedPreferences(APP, Context.MODE_PRIVATE)
        Log.i(TAG, "DSP snapshot ($reason): preset=${preset.title}, postgain=${out.getFloat(KEY_OUTPUT_POSTGAIN, Float.NaN)}, limThr=${out.getFloat(KEY_LIMITER_THRESHOLD, Float.NaN)}, limRel=${out.getFloat(KEY_LIMITER_RELEASE, Float.NaN)}, geq=${geq.getBoolean(KEY_GEQ_ENABLE, false)}, geqMatches=${geq.getString(KEY_GEQ_NODES, null) == preset.graphicEq}, stereo=${stereo.getBoolean(KEY_STEREOWIDE_ENABLE, false)}, stereoMode=${stereo.getFloat(KEY_STEREOWIDE_MODE, Float.NaN)}, processing=${fmt.getBoolean(KEY_AUDIOFORMAT_PROCESSING, false)}, powered=${app.getBoolean(KEY_POWERED_ON, false)}")
    }

    private fun floatClose(a: Float, b: Float): Boolean = !a.isNaN() && abs(a - b) < 0.0001f

    private val watchedKeys = setOf(
        KEY_LIMITER_THRESHOLD,
        KEY_LIMITER_RELEASE,
        KEY_OUTPUT_POSTGAIN,
        KEY_GEQ_ENABLE,
        KEY_GEQ_NODES,
        KEY_STEREOWIDE_ENABLE,
        KEY_STEREOWIDE_MODE,
        KEY_AUDIOFORMAT_PROCESSING
    )
}
