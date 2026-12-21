package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.Context
import me.timschneeberger.rootlessjamesdsp.utils.Constants
import org.json.JSONArray
import org.json.JSONObject

/**
 * User profiles: the current DSP settings saved under a name, exported to a file to share, and
 * imported from someone else's file (keeping the name they gave it). Stored next to the
 * built-in speaker profiles and applied (and locked) the same way.
 */
object RetroidCustomProfiles {
    private const val KEY = "custom_profiles"
    /** Active-profile id while the user edits freely in the full equalizer: nothing is locked. */
    const val MANUAL_ID = "custom"
    const val FORMAT = "pocketjdsp-profile"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): List<RetroidPreset> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { fromJson(array.optJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    /** Built-in and user profiles. */
    fun find(context: Context, id: String?): RetroidPreset? =
        RetroidPresets.all.firstOrNull { it.id == id } ?: all(context).firstOrNull { it.id == id }

    fun save(context: Context, preset: RetroidPreset) {
        val list = all(context).filter { it.id != preset.id } + preset
        prefs(context).edit().putString(KEY, JSONArray(list.map { toJson(it) }).toString()).apply()
    }

    fun remove(context: Context, id: String) {
        val list = all(context).filter { it.id != id }
        prefs(context).edit().putString(KEY, JSONArray(list.map { toJson(it) }).toString()).apply()
    }

    /** Lets the user edit in the full equalizer without the profile lock undoing it. */
    fun enterManual(context: Context) {
        prefs(context).edit()
            .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, MANUAL_ID)
            .putString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, "Your own settings")
            .commit()
    }

    fun isManual(context: Context): Boolean =
        prefs(context).getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, null) == MANUAL_ID

    /** The DSP settings in use right now, as a profile. */
    fun fromCurrent(context: Context, title: String): RetroidPreset {
        val app = context.applicationContext
        val output = app.getSharedPreferences(Constants.PREF_OUTPUT, Context.MODE_PRIVATE)
        val geq = app.getSharedPreferences(Constants.PREF_GEQ, Context.MODE_PRIVATE)
        val eq = app.getSharedPreferences(Constants.PREF_EQ, Context.MODE_PRIVATE)
        val wide = app.getSharedPreferences(Constants.PREF_STEREOWIDE, Context.MODE_PRIVATE)
        val live = app.getSharedPreferences(Constants.PREF_LIVEPROG, Context.MODE_PRIVATE)
        val cross = app.getSharedPreferences(Constants.PREF_CROSSFEED, Context.MODE_PRIVATE)
        val bass = app.getSharedPreferences(Constants.PREF_BASS, Context.MODE_PRIVATE)
        return RetroidPreset(
            id = "user_" + Integer.toHexString((title + System.currentTimeMillis()).hashCode()),
            title = title,
            subtitle = "Your profile",
            graphicEq = if (geq.getBoolean("geq_enable", false)) geq.getString("geq_nodes", "") ?: "" else "",
            postGain = output.getFloat("output_postgain", 0f),
            stereoWide = wide.getBoolean("stereowide_enable", false),
            eqBands = if (eq.getBoolean("eq_enable", false)) eq.getString("eq_bands", null) else null,
            liveprogFile = if (live.getBoolean("liveprog_enable", false)) live.getString("liveprog_file", null) else null,
            crossfeedMode = if (cross.getBoolean("bs2b_crossfeed_enable", false)) cross.getString("bs2b_crossfeed_mode", null)?.toIntOrNull() else null,
            bassBoost = if (bass.getBoolean("bass_enable", false)) bass.getFloat("bass_max_gain", 5f) else null
        )
    }

    fun toJson(preset: RetroidPreset): JSONObject = JSONObject().apply {
        put("id", preset.id)
        put("title", preset.title)
        put("subtitle", preset.subtitle)
        put("graphicEq", preset.graphicEq)
        put("postGain", preset.postGain.toDouble())
        put("stereoWide", preset.stereoWide)
        preset.eqBands?.let { put("eqBands", it) }
        preset.liveprogFile?.let { put("liveprogFile", it) }
        preset.crossfeedMode?.let { put("crossfeedMode", it) }
        preset.bassBoost?.let { put("bassBoost", it.toDouble()) }
    }

    fun fromJson(json: JSONObject?): RetroidPreset? {
        if (json == null) return null
        val title = json.optString("title").trim().take(40)
        if (title.isEmpty()) return null
        return RetroidPreset(
            id = json.optString("id").ifEmpty { "user_" + Integer.toHexString(title.hashCode()) },
            title = title,
            subtitle = json.optString("subtitle").ifEmpty { "Your profile" }.take(40),
            graphicEq = json.optString("graphicEq"),
            postGain = json.optDouble("postGain", 0.0).toFloat().coerceIn(-15f, 15f),
            stereoWide = json.optBoolean("stereoWide", false),
            eqBands = json.optString("eqBands").ifEmpty { null },
            liveprogFile = json.optString("liveprogFile").ifEmpty { null }?.takeIf { !it.contains("..") },
            crossfeedMode = if (json.has("crossfeedMode")) json.optInt("crossfeedMode").coerceIn(0, 5) else null,
            bassBoost = if (json.has("bassBoost")) json.optDouble("bassBoost", 5.0).toFloat().coerceIn(3f, 15f) else null
        )
    }

    /** A shareable file for one profile. */
    fun exportFile(preset: RetroidPreset): String = JSONObject().apply {
        put("format", FORMAT)
        put("version", 1)
        put("profile", toJson(preset).apply { remove("id"); put("subtitle", "Shared profile") })
    }.toString(2)

    /** Adds a shared profile file under the name its author gave it. */
    fun importFile(context: Context, text: String): RetroidPreset {
        val root = JSONObject(text)
        require(root.optString("format") == FORMAT) { "Not a PocketJDSP profile" }
        val parsed = fromJson(root.getJSONObject("profile")) ?: error("The profile has no name")
        val preset = parsed.copy(id = "user_" + Integer.toHexString((parsed.title + text.length + System.currentTimeMillis()).hashCode()),
            subtitle = "Imported")
        save(context, preset)
        return preset
    }

    /** Everything PocketTweak's configuration backup needs from PocketJDSP. */
    fun backup(context: Context): String = JSONObject().apply {
        put("profiles", JSONArray(all(context).map { toJson(it) }))
        put("active", prefs(context).getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, null) ?: "")
        put("applyOnBoot", prefs(context).getBoolean(RetroidPreferenceApplier.KEY_APPLY_ON_BOOT, true))
    }.toString()

    fun restore(context: Context, text: String) {
        val root = JSONObject(text)
        val profiles = root.optJSONArray("profiles") ?: JSONArray()
        for (i in 0 until profiles.length()) fromJson(profiles.optJSONObject(i))?.let { save(context, it) }
        prefs(context).edit().putBoolean(RetroidPreferenceApplier.KEY_APPLY_ON_BOOT, root.optBoolean("applyOnBoot", true)).apply()
        find(context, root.optString("active"))?.let { RetroidPreferenceApplier.applyPreset(context, it, enableStereoWide = true) }
    }
}
