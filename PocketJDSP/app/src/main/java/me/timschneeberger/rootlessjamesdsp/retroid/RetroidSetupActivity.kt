package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import me.timschneeberger.rootlessjamesdsp.activity.BaseActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import me.timschneeberger.rootlessjamesdsp.view.Glyph
import me.timschneeberger.rootlessjamesdsp.view.GlowSwitch
import me.timschneeberger.rootlessjamesdsp.view.GlyphStripView
import me.timschneeberger.rootlessjamesdsp.view.GlyphTileButton

class RetroidSetupActivity : BaseActivity() {
    @Suppress("unused")
    private companion object {
        private const val REQUEST_EXPORT = 4101
        private const val REQUEST_IMPORT = 4102
        private const val HIDDEN_CREDIT = "Retroid JamesJSP Idea by Andiweli"
    }

    private lateinit var deviceStatus: TextView
    private lateinit var bootSwitch: SwitchCompat
    private val presetButtons = LinkedHashMap<String, GlyphTileButton>()
    private lateinit var customRows: LinearLayout
    private var pendingExport: RetroidPreset? = null

    /** Profiles you saved or imported, three to a row; hold one to delete it. */
    private fun rebuildCustomRows() {
        customRows.removeAllViews()
        presetButtons.keys.filter { it.startsWith("user_") }.forEach { presetButtons.remove(it) }
        val profiles = RetroidCustomProfiles.all(this)
        if (profiles.isEmpty()) {
            customRows.addView(TextView(this).apply {
                text = "Export your current EQ to save it here, or import a profile someone shared."
                textSize = 13f
                typeface = Glyph.ui(this@RetroidSetupActivity)
                setTextColor(Glyph.MUTED)
            })
            updatePresetHighlight()
            return
        }
        profiles.chunked(3).forEach { chunk ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
            chunk.forEachIndexed { index, preset ->
                val button = tileButton(twoLineText(preset.title, preset.subtitle), heightDp = 72, strip = true) {
                    RetroidPreferenceApplier.applyPreset(this, preset, enableStereoWide = true)
                    Toast.makeText(this, "Applied: ${preset.title}", Toast.LENGTH_LONG).show()
                    updatePresetHighlight()
                }.apply {
                    maxLines = 3; isSingleLine = false; textSize = 13f
                    setOnLongClickListener {
                        androidx.appcompat.app.AlertDialog.Builder(this@RetroidSetupActivity)
                            .setTitle("Delete ${preset.title}?")
                            .setPositiveButton("Delete") { _, _ -> RetroidCustomProfiles.remove(this@RetroidSetupActivity, preset.id); rebuildCustomRows() }
                            .setNegativeButton("Keep", null).show()
                        true
                    }
                }
                presetButtons[preset.id] = button
                row.addView(button, rowWeight(left = index != 0, right = index != 2))
            }
            repeat(3 - chunk.size) { row.addView(View(this), rowWeight(left = true, right = false)) }
            customRows.addView(row, full(t = 0, b = 6))
        }
        updatePresetHighlight()
    }

    private fun profileActions(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        addView(tileButton("Export current EQ", heightDp = 48) { askExportName() }, rowWeight(left = false, right = true))
        addView(tileButton("Import profile", heightDp = 48) {
            runCatching {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream")), REQUEST_IMPORT)
            }.onFailure { Toast.makeText(this@RetroidSetupActivity, "No file picker available", Toast.LENGTH_LONG).show() }
        }, rowWeight(left = true, right = false))
    }

    /** Name the current settings, save them as one of your profiles, then pick where the file goes. */
    private fun askExportName() {
        val input = android.widget.EditText(this).apply {
            hint = "Profile name"
            setSingleLine()
            setText(retroidPrefs.getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_TITLE, "")?.takeIf { it != "Your own settings" } ?: "")
        }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Export current EQ")
            .setMessage("Saves what's playing now (EQ, gain, widener, crossfeed) as a profile and as a file you can share.")
            .setView(input)
            .setPositiveButton("Export") { _, _ ->
                val name = input.text.toString().trim().ifEmpty { "My profile" }.take(40)
                val preset = RetroidCustomProfiles.fromCurrent(this, name)
                RetroidCustomProfiles.save(this, preset)
                rebuildCustomRows()
                pendingExport = preset
                runCatching {
                    startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, name.replace(Regex("[^A-Za-z0-9 _-]"), "") + ".pjdsp.json"), REQUEST_EXPORT)
                }.onFailure { Toast.makeText(this, "Saved as a profile (no file picker for the file)", Toast.LENGTH_LONG).show() }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    @Deprecated("Activity results")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) return
        when (requestCode) {
            REQUEST_EXPORT -> {
                val preset = pendingExport ?: return
                val ok = runCatching { contentResolver.openOutputStream(uri, "wt")!!.use { it.write(RetroidCustomProfiles.exportFile(preset).toByteArray()) } }.isSuccess
                Toast.makeText(this, if (ok) "Exported ${preset.title}" else "Couldn't write the file", Toast.LENGTH_LONG).show()
            }
            REQUEST_IMPORT -> {
                val result = runCatching {
                    val text = contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                    RetroidCustomProfiles.importFile(this, text)
                }
                result.onSuccess { rebuildCustomRows(); Toast.makeText(this, "Added profile: ${it.title}", Toast.LENGTH_LONG).show() }
                    .onFailure { Toast.makeText(this, "Not a PocketJDSP profile: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private val retroidPrefs by lazy {
        getSharedPreferences(RetroidPreferenceApplier.RETROID_PREFS, Context.MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        title = "PocketJDSP"
        supportActionBar?.title = "PocketJDSP"

        val scroll = ScrollView(this).apply {
            tag = HIDDEN_CREDIT
            isFillViewport = true
            setBackgroundColor(Glyph.BACKGROUND)
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }
        scroll.addView(root)

        root.addView(headerRow(), full(t = 0, b = 8))
        root.addView(actionRow(), full(t = 6, b = 2))
        root.addView(bootRow(), full(t = 0, b = 10))

        root.addView(section("Speaker profiles"), full(t = 8, b = 7))
        root.addView(presetRow(), full(t = 0, b = 0))
        root.addView(section("Your profiles"), full(t = 14, b = 7))
        customRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(customRows, full(t = 0, b = 0))
        root.addView(profileActions(), full(t = 6, b = 0))
        rebuildCustomRows()

        setContentView(scroll)
        updatePresetHighlight()
    }

    override fun onResume() {
        super.onResume()
        deviceStatus.text = buildDeviceText()
        updatePresetHighlight()
    }

    private fun headerRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL

        val titleColumn = LinearLayout(this@RetroidSetupActivity).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
        }

        titleColumn.addView(TextView(this@RetroidSetupActivity).apply {
            // Glyph look: plain Tomorrow wordmark with a small red light, like Pocket_Tweak.
            text = SpannableString("PocketJDSP \u25CF").apply {
                setSpan(android.text.style.ForegroundColorSpan(Glyph.ACCENT), length - 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                setSpan(RelativeSizeSpan(.42f), length - 1, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            textSize = 28f
            typeface = Glyph.uiMedium(this@RetroidSetupActivity)
            letterSpacing = 0.01f
            gravity = Gravity.START
            setTextColor(Glyph.INK)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        deviceStatus = TextView(this@RetroidSetupActivity).apply {
            text = buildDeviceText()
            textSize = 12.5f
            typeface = Glyph.value(this@RetroidSetupActivity)
            gravity = Gravity.START
            setPadding(0, dp(2), 0, 0)
            setTextColor(Glyph.MUTED)
        }
        titleColumn.addView(deviceStatus, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        addView(titleColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

        val buttons = LinearLayout(this@RetroidSetupActivity).apply { orientation = LinearLayout.VERTICAL }
        // The full JamesDSP editor (EQ, limiter, liveprog…). Your edits there stick: the profile
        // lock steps aside until you pick a profile again.
        buttons.addView(tileButton("Open full equalizer", heightDp = 46) {
            RetroidCustomProfiles.enterManual(this@RetroidSetupActivity)
            updatePresetHighlight()
            runCatching {
                startActivity(Intent(this@RetroidSetupActivity, Class.forName("me.timschneeberger.rootlessjamesdsp.activity.MainActivity")))
            }.onFailure {
                Toast.makeText(this@RetroidSetupActivity, "Equalizer not available: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }.apply { textSize = 13.5f; gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER },
            LinearLayout.LayoutParams(dp(214), LinearLayout.LayoutParams.WRAP_CONTENT))
        // JamesDSP's own app settings (what the old button opened).
        buttons.addView(tileButton("JamesDSP options", heightDp = 46) {
            runCatching {
                startActivity(Intent(this@RetroidSetupActivity, Class.forName("me.timschneeberger.rootlessjamesdsp.activity.SettingsActivity")))
            }.onFailure {
                Toast.makeText(this@RetroidSetupActivity, "JamesDSP options not available: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }.apply { textSize = 13.5f; gravity = Gravity.CENTER; textAlignment = View.TEXT_ALIGNMENT_CENTER },
            LinearLayout.LayoutParams(dp(214), LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
        addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun actionRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER

        addView(tileButton(twoLineText("Enable audio patch", "Route the Retroid speakers through PocketJDSP"), heightDp = 80) {
            runPatchAction("Retroid audio patch", enable = true)
        }, rowWeight(left = false, right = true))

        addView(tileButton(twoLineText("Disable / restore", "Put the original audio mounts back"), heightDp = 80) {
            runPatchAction("Retroid cleanup", enable = false)
        }, rowWeight(left = true, right = false))
    }

    private fun bootRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Glyph.tile(this@RetroidSetupActivity)
        setPadding(dp(4), dp(6), dp(12), dp(6))
        minimumHeight = dp(58)

        val strip = GlyphStripView(this@RetroidSetupActivity)
        addView(strip, LinearLayout.LayoutParams(dp(24), dp(40)))

        addView(TextView(this@RetroidSetupActivity).apply {
            text = "Apply Retroid patch at boot"
            textSize = 15f
            typeface = Glyph.ui(this@RetroidSetupActivity)
            setTextColor(Glyph.INK)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) })

        bootSwitch = GlowSwitch(this@RetroidSetupActivity).apply {
            isChecked = retroidPrefs.getBoolean(RetroidPreferenceApplier.KEY_APPLY_ON_BOOT, true)
            minWidth = dp(48)
            setPadding(dp(4), 0, 0, 0)
            setOnCheckedChangeListener { _, checked ->
                retroidPrefs.edit().putBoolean(RetroidPreferenceApplier.KEY_APPLY_ON_BOOT, checked).apply()
                strip.setLit(checked)
            }
        }
        strip.setLit(bootSwitch.isChecked, animate = false)
        addView(bootSwitch, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    private fun presetRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        presetButtons.clear()

        RetroidPresets.all.forEachIndexed { index, preset ->
            val button = tileButton(twoLineText(preset.title, preset.subtitle), heightDp = 88, strip = true) {
                RetroidPreferenceApplier.applyPreset(this@RetroidSetupActivity, preset, enableStereoWide = true)
                Toast.makeText(this@RetroidSetupActivity, "Applied: ${preset.title}", Toast.LENGTH_LONG).show()
                updatePresetHighlight()
            }.apply {
                maxLines = 4
                isSingleLine = false
                textSize = 13.5f
            }
            presetButtons[preset.id] = button
            addView(button, rowWeight(left = index != 0, right = index != RetroidPresets.all.lastIndex))
        }
    }

    private fun runPatchAction(label: String, enable: Boolean) {
        Toast.makeText(this, "$label started", Toast.LENGTH_SHORT).show()
        Thread {
            val result = if (enable) RetroidSystemPatch.enable(this) else RetroidSystemPatch.disable(this)
            runOnUiThread { showResult(label, result) }
        }.start()
    }

    private fun buildDeviceText(): String {
        val model = android.os.Build.MODEL ?: "unknown"
        return "Device: $model"
    }

    private fun showResult(label: String, result: Result<String?>) {
        val msg = if (result.isSuccess) {
            "$label command sent"
        } else {
            "$label failed: ${result.exceptionOrNull()?.message ?: "unknown error"}"
        }
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
        deviceStatus.text = buildDeviceText()
    }

    private fun updatePresetHighlight() {
        val activeId = retroidPrefs.getString(RetroidPreferenceApplier.KEY_ACTIVE_PRESET_ID, null)
        // The chosen profile lights its strip; the rest stay dark.
        presetButtons.forEach { (id, button) -> button.active = id == activeId }
    }

    private fun section(text: String): TextView = TextView(this).apply {
        this.text = text.uppercase()
        textSize = 11.5f
        typeface = Glyph.uiMedium(this@RetroidSetupActivity)
        letterSpacing = 0.14f
        setPadding(dp(2), 0, 0, 0)
        setTextColor(Glyph.MUTED)
    }

    private fun tileButton(text: CharSequence, heightDp: Int, strip: Boolean = false, onClick: (View) -> Unit): GlyphTileButton =
        GlyphTileButton(this, strip).apply {
            this.text = text
            minHeight = dp(heightDp)
            textSize = 14f
            setOnClickListener(onClick)
        }

    private fun full(t: Int = 3, b: Int = 3): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { setMargins(0, dp(t), 0, dp(b)) }

    private fun rowWeight(left: Boolean, right: Boolean): LinearLayout.LayoutParams = LinearLayout.LayoutParams(
        0,
        LinearLayout.LayoutParams.WRAP_CONTENT,
        1f
    ).apply {
        setMargins(if (left) dp(4) else 0, dp(3), if (right) dp(4) else 0, dp(3))
    }

    private fun twoLineText(title: String, subtitle: String): SpannableString {
        val text = "$title\n$subtitle"
        return SpannableString(text).apply {
            setSpan(android.text.style.TypefaceSpan(Glyph.uiMedium(this@RetroidSetupActivity)), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(1.08f), 0, title.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(RelativeSizeSpan(0.8f), title.length + 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            setSpan(android.text.style.ForegroundColorSpan(Glyph.MUTED), title.length + 1, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun colorAttr(attr: Int, fallback: Int): Int {
        val typedValue = TypedValue()
        if (!theme.resolveAttribute(attr, typedValue, true)) return fallback
        if (typedValue.resourceId != 0) {
            return runCatching {
                ContextCompat.getColorStateList(this, typedValue.resourceId)?.defaultColor
                    ?: ContextCompat.getColor(this, typedValue.resourceId)
            }.getOrDefault(fallback)
        }
        return typedValue.data
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

}
