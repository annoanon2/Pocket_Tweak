package me.timschneeberger.rootlessjamesdsp.retroid

data class RetroidPreset(
    val id: String,
    val title: String,
    val subtitle: String,
    val graphicEq: String,
    /** Output post-gain in dB (-15..15). */
    val postGain: Float = 15.00f,
    /** Built-in stereo widener (mode 2.0). Off for presets that widen with Liveprog instead. */
    val stereoWide: Boolean = true,
    /** Multimodal (15-band) equalizer: "freq;…;gain;…" as JamesDSP stores it, or null for off. */
    val eqBands: String? = null,
    /** Liveprog script, relative to JamesDSP's files folder, or null for off. */
    val liveprogFile: String? = null,
    /** Crossfeed preset index (0 BS2B weak … 4 Surround 2, 5 Realistic surround), or null for off. */
    val crossfeedMode: Int? = null,
    /** Dynamic bass boost maximum gain in dB (3..15), or null for off. */
    val bassBoost: Float? = null
)

object RetroidPresets {
    /**
     * PocketTweak's Retroid Pocket 5 speaker profile: limiter -0.10 dB / 500 ms, post-gain 10 dB,
     * dynamic bass boost at 6 dB, a 15-band multimodal EQ, the arbitrary-response correction
     * curve, the Liveprog stereo widener (width 2.00) and Surround 2 crossfeed.
     */
    val pocket5 = RetroidPreset(
        id = "pocket5",
        title = "Pocket Tweak Profile",
        subtitle = "Retroid Pocket 5 & More",
        graphicEq = "GraphicEQ: 480 0; 600 -5; 700 -16; 1000 -18; 1200 -10; 1670 -10; 2160 -18; 2800 -18; 3800 -28; 5000 -7; 7000 0;",
        postGain = 10.0f,
        stereoWide = false,
        eqBands = "25.0;40.0;63.0;100.0;160.0;250.0;400.0;630.0;1000.0;1600.0;2500.0;4000.0;6300.0;10000.0;16000.0;" +
            "-0.7;-0.4;-0.8;-0.1;0.4;1.2;-0.7;1.0;3.2;-0.5;-0.9;0.5;3.0;5.1;-0.8",
        liveprogFile = "Liveprog/stereowide.eel",
        crossfeedMode = 4,
        bassBoost = 6.0f
    )

    val pocket6 = RetroidPreset(
        id = "pocket6",
        title = "Retroid Pocket 6",
        subtitle = "Community Profile",
        graphicEq = "GraphicEQ: 62 -7; 125 -4.8; 250 3.4; 350 4.4; 1000 -11.6; 1500 -8.6; 2000 -10.9; 4000 -12.3; 8000 1.5; 10500 1.5; 16000 3;"
    )

    val flip2Normal = RetroidPreset(
        id = "flip2_normal",
        title = "Flip 2 Normal",
        subtitle = "Community Profile",
        graphicEq = "GraphicEQ: 347 0; 450 -4.5; 500 -8 ; 600 -4.5; 1015 -17.5; 1500 -13; 2300 -8; 4000 -8.5; 6000 -13.5; 7000 -16.5; 8500 -22.5; 11000 -12; 12000 -4; 16000 0;"
    )

    val flip2Quiet = RetroidPreset(
        id = "flip2_quiet",
        title = "Flip 2 Quiet",
        subtitle = "Community Profile · quieter",
        graphicEq = "GraphicEQ: 347 -2; 450 -6.5; 500 -10; 600 -6.5; 1015 -19.5; 1500 -15; 2300 -10; 4000 -10.5; 6000 -15.5; 7000 -18.5; 8500 -24.5; 11000 -14; 12000 -6; 16000 -2;"
    )

    val flip2Sparkle2 = RetroidPreset(
        id = "flip2_sparkle2",
        title = "Flip 2 Sparkle",
        subtitle = "Community Profile · brighter",
        graphicEq = "GraphicEQ: 25 -3.00; 63 -1.50; 100 0.00; 347 -1.48; 450 -7.385; 500 -11.285; 600 -8.00; 1015 -21.60; 1500 -16.18; 2300 -9.95; 4000 -8.75; 6000 -13.25; 7000 -16.13; 8500 -21.94; 11000 -11.42; 12000 -3.59; 16000 -0.25;"
    )

    val all = listOf(pocket5, pocket6, flip2Normal, flip2Quiet, flip2Sparkle2)
}
