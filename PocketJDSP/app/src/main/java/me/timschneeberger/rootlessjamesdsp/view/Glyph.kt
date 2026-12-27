package me.timschneeberger.rootlessjamesdsp.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.PixelFormat
import android.util.AttributeSet
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.google.android.material.slider.Slider
import me.timschneeberger.rootlessjamesdsp.R
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Glyph light language shared with Pocket_Tweak: soft-glowing capsule segments, like the lights
 * on the back of a Nothing phone, on OLED black. White ink, grey outlines, red only as a small accent.
 */
object Glyph {
    const val BACKGROUND = 0xFF000000.toInt()
    const val TILE = 0xFF111111.toInt()
    const val TILE_ON = 0xFF181818.toInt()
    const val OUTLINE = 0xFF262626.toInt()
    const val OUTLINE_ON = 0xFF3A3A3A.toInt()
    const val INK = 0xFFFFFFFF.toInt()
    const val MUTED = 0xFF9A9A9A.toInt()
    const val OFF = 0xFF2E2E2E.toInt()
    const val ACCENT = 0xFFD71921.toInt()

    /** The small indicator lights, in the logo's red. */
    const val LIGHT = 0xFFFF2A35.toInt()

    fun ui(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.tomorrow_regular) ?: Typeface.DEFAULT
    fun uiMedium(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.tomorrow_medium) ?: Typeface.DEFAULT_BOLD
    fun value(context: Context): Typeface =
        ResourcesCompat.getFont(context, R.font.jetbrainsmono) ?: Typeface.MONOSPACE

    fun withAlpha(colour: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(colour), Color.green(colour), Color.blue(colour))

    /** Blends two colours; t = 0 gives [a], t = 1 gives [b]. */
    fun blend(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        fun ch(x: Int, y: Int) = (x + (y - x) * k).roundToInt()
        return Color.argb(ch(Color.alpha(a), Color.alpha(b)), ch(Color.red(a), Color.red(b)),
            ch(Color.green(a), Color.green(b)), ch(Color.blue(a), Color.blue(b)))
    }

    /** A rounded tile with a 1dp outline, the base of every Glyph surface. */
    fun tile(context: Context, active: Boolean = false, radiusDp: Float = 18f): GradientDrawable {
        val d = context.resources.displayMetrics.density
        return GradientDrawable().apply {
            cornerRadius = radiusDp * d
            setColor(if (active) TILE_ON else TILE)
            setStroke(max(1, d.roundToInt()), if (active) OUTLINE_ON else OUTLINE)
        }
    }

    /**
     * Draws one glowing capsule. [level] 0..1 fades it from the unlit grey to fully lit with glow,
     * so the leading segment of a bar can be part-lit.
     */
    fun capsule(canvas: Canvas, rect: RectF, level: Float, paint: Paint, lit: Int = INK, off: Int = OFF, halo: Float = 1f) {
        val k = level.coerceIn(0f, 1f)
        val radius = min(rect.width(), rect.height()) / 2f
        paint.style = Paint.Style.FILL
        if (k > 0.02f) {
            val glow = min(rect.width(), rect.height())
            paint.setShadowLayer(glow * .9f, 0f, 0f, withAlpha(lit, (150 * k * halo).roundToInt()))
        } else
            paint.clearShadowLayer()
        paint.color = blend(off, lit, k)
        canvas.drawRoundRect(rect, radius, radius, paint)
        paint.clearShadowLayer()
    }

    private const val CALM_AFTER_MS = 45_000L
    private const val SETTLE_MS = 2_500f
    private const val REST = .6f
    private const val CALM = .12f
    @Volatile private var touchedAt = 0L
    @Volatile private var livelyFrom = -10_000L

    /** Any touch or button in the app: the lights are fully lively again. */
    fun touched() {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - touchedAt > CALM_AFTER_MS) livelyFrom = now
        touchedAt = now
    }

    /**
     * How much the lights move. After a while without a touch the glow settles to a movement too
     * small for Pocket_Tweak's burn-in protection to notice, so the screensaver can always start.
     */
    private fun liveliness(now: Long): Float {
        val idle = now - touchedAt - CALM_AFTER_MS
        val calm = idle > 0
        val x = ((if (calm) idle else now - livelyFrom) / SETTLE_MS).coerceIn(0f, 1f)
        val t = x * x * (3 - 2 * x)
        return if (calm) 1 + (CALM - 1) * t else CALM + (1 - CALM) * t
    }

    /**
     * A lamp's soft, uneven rise and fall, 0..1: slow waves that never line up, so it doesn't look
     * like a pulse. [seed] gives every light its own place in time and its own pace. Same as
     * Pocket_Tweak's lights.
     */
    fun flame(time: Long, seed: Int): Float {
        val mixed = seed * -0x61c8864f
        val pace = .8 + .4 * ((mixed ushr 24) / 255.0)
        val t = time / 1000.0 * pace + ((mixed ushr 8) and 0xffff) * .0021
        val wave = .56 * kotlin.math.sin(t * 1.45) + .30 * kotlin.math.sin(t * 2.53 + 1.3) + .14 * kotlin.math.sin(t * 4.9 + .4)
        val flame = (.5 + .5 * wave).toFloat()
        return REST + (flame - REST) * liveliness(time)
    }

    /** The light itself only dips a little; the halo around it moves more. */
    fun lamp(canvas: Canvas, rect: RectF, level: Float, paint: Paint, lit: Int, seed: Int) {
        val flame = flame(android.os.SystemClock.uptimeMillis(), seed)
        capsule(canvas, rect, level * (.86f + .14f * flame), paint, lit, OFF, .55f + .6f * flame)
    }

    /** True when the capsule count and pitch for a bar of [length] with [thickness]. */
    fun segments(length: Float, thickness: Float): Int =
        max(4, ((length + thickness * .55f) / max(thickness * 3.4f, 14f)).toInt())
}

/** A single vertical light, lit when its row is on: the Glyph strip used on tiles and switch rows. */
class GlyphStripView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    View(context, attrs) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var level = 0f
    private var animator: ValueAnimator? = null
    private val next = Runnable { invalidate() }
    var colour: Int = Glyph.LIGHT
        set(value) { field = value; invalidate() }

    fun setLit(lit: Boolean, animate: Boolean = true) {
        val target = if (lit) 1f else 0f
        animator?.cancel()
        if (!animate || !isAttachedToWindow) {
            level = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(level, target).apply {
            // The switch's white comes on first, then the red fades in like a lamp warming up.
            startDelay = if (lit) 140 else 0
            duration = if (lit) 480 else 180
            addUpdateListener { level = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val w = 4f * d
        val h = min(height - 8f * d, 26f * d).coerceAtLeast(10f * d)
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        rect.set(left, top, left + w, top + h)
        Glyph.lamp(canvas, rect, level, paint, colour, System.identityHashCode(this))
        // One redraw waiting at a time, however often the fade itself redraws.
        removeCallbacks(next)
        if (level > 0.02f && ValueAnimator.areAnimatorsEnabled()) postDelayed(next, 50)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density
        setMeasuredDimension(resolveSize((14 * d).toInt(), widthMeasureSpec),
            resolveSize((32 * d).toInt(), heightMeasureSpec))
    }
}

/**
 * A Material slider drawn as a row of glowing capsules (the Glyph bar). Touch, keys, labels and
 * accessibility stay Material's; only the track is replaced, and the thumb becomes a small light.
 */
class GlyphSlider @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = com.google.android.material.R.attr.sliderStyle
) : Slider(context, attrs, defStyleAttr) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        val d = resources.displayMetrics.density
        trackActiveTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
        trackInactiveTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
        tickActiveTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
        tickInactiveTintList = android.content.res.ColorStateList.valueOf(Color.TRANSPARENT)
        thumbTintList = android.content.res.ColorStateList.valueOf(Glyph.INK)
        haloTintList = android.content.res.ColorStateList.valueOf(Glyph.withAlpha(Glyph.INK, 40))
        thumbRadius = (6 * d).roundToInt()
        thumbElevation = 0f
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val side = trackSidePadding.toFloat()
        val left = side
        val right = width - side
        val thickness = 6f * d
        val cy = height / 2f
        val length = right - left
        if (length > thickness * 4) {
            val count = Glyph.segments(length, thickness)
            val gap = max(3f * d, thickness * .55f)
            val seg = (length - gap * (count - 1)) / count
            val span = (valueTo - valueFrom).takeIf { it != 0f } ?: 1f
            val fraction = ((value - valueFrom) / span).coerceIn(0f, 1f)
            val lit = fraction * count
            val alpha = if (isEnabled) 255 else 90
            paint.alpha = alpha
            for (i in 0 until count) {
                val x = left + i * (seg + gap)
                rect.set(x, cy - thickness / 2f, x + seg, cy + thickness / 2f)
                val level = (lit - i).coerceIn(0f, 1f)
                Glyph.capsule(canvas, rect, if (isEnabled) level else level * .35f, paint)
            }
        }
        super.onDraw(canvas)
    }
}

/** The pill switch of Pocket_Tweak: an empty outline while off, filled with a soft glow and a dark dot while on. */
class GlowSwitch @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = com.google.android.material.R.attr.materialSwitchStyle
) : com.google.android.material.materialswitch.MaterialSwitch(context, attrs, defStyleAttr) {
    // Null while the parent constructor runs, which already sets the checked state.
    private val paint: Paint? = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var glow = 0f
    private var animator: ValueAnimator? = null

    override fun setChecked(checked: Boolean) {
        super.setChecked(checked)
        if (paint == null) return
        val target = if (isChecked) 1f else 0f
        animator?.cancel()
        if (!isAttachedToWindow || !isLaidOut) {
            glow = target
            invalidate()
            return
        }
        animator = ValueAnimator.ofFloat(glow, target).apply {
            duration = 180
            addUpdateListener { glow = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        glow = if (isChecked) 1f else 0f
        // The glow reaches past the switch, so the row around it must not cut it off.
        var around = parent
        repeat(2) {
            (around as? android.view.ViewGroup)?.let { it.clipChildren = false; it.clipToPadding = false }
            around = around?.parent
        }
    }

    override fun onDraw(canvas: Canvas) {
        // Android's own switch stays for its size, touch and label, but only our pill is seen.
        trackDrawable?.alpha = 0
        thumbDrawable?.alpha = 0
        super.onDraw(canvas)
        val track = trackDrawable?.bounds ?: return
        val paint = paint ?: return
        val d = resources.displayMetrics.density
        val cx = track.exactCenterX()
        val cy = track.exactCenterY()
        val strength = if (isEnabled) 1f else .45f
        val half = 13f * d
        rect.set(cx - 22f * d, cy - half + d, cx + 22f * d, cy + half - d)
        paint.clearShadowLayer()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * d
        paint.color = Glyph.withAlpha(Glyph.MUTED, (150 * (1f - glow) * strength).roundToInt())
        canvas.drawRoundRect(rect, half, half, paint)
        paint.style = Paint.Style.FILL
        if (glow > 0.02f) {
            rect.set(cx - 23f * d, cy - half, cx + 23f * d, cy + half)
            paint.color = Glyph.withAlpha(Glyph.INK, (255 * glow * strength).roundToInt())
            if (isEnabled) paint.setShadowLayer(7f * d, 0f, 0f, Glyph.withAlpha(Glyph.INK, (130 * glow).roundToInt()))
            canvas.drawRoundRect(rect, half, half, paint)
            paint.clearShadowLayer()
        }
        // The dot: grey on the left while off, dark on the right while on.
        val side = if (layoutDirection == LAYOUT_DIRECTION_RTL) -1f else 1f
        paint.color = androidx.core.graphics.ColorUtils.blendARGB(Glyph.withAlpha(Glyph.MUTED, (255 * strength).roundToInt()), DOT_ON, glow)
        canvas.drawCircle(cx + side * (-10.5f + 21f * glow) * d, cy, 8f * d, paint)
    }

    private companion object {
        const val DOT_ON = 0xff000000.toInt()
    }
}

/** A drawable version of the strip, for places that take a Drawable (tile backgrounds). */
class GlyphTileDrawable(private val density: Float, var active: Boolean, var strip: Boolean = true) : Drawable() {
    private val next = Runnable { invalidateSelf() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    override fun draw(canvas: Canvas) {
        val b = bounds
        val r = 18f * density
        rect.set(b.left + .5f * density, b.top + .5f * density, b.right - .5f * density, b.bottom - .5f * density)
        paint.clearShadowLayer()
        paint.style = Paint.Style.FILL
        paint.color = if (active) Glyph.TILE_ON else Glyph.TILE
        canvas.drawRoundRect(rect, r, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = density
        paint.color = if (active) Glyph.OUTLINE_ON else Glyph.OUTLINE
        canvas.drawRoundRect(rect, r, r, paint)
        if (!strip) return
        val h = (b.height() * .42f).coerceIn(16f * density, 30f * density)
        val left = b.left + 12f * density
        val top = b.exactCenterY() - h / 2f
        rect.set(left, top, left + 4f * density, top + h)
        Glyph.lamp(canvas, rect, if (active) 1f else 0f, paint, Glyph.LIGHT, System.identityHashCode(this))
        if (active && ValueAnimator.areAnimatorsEnabled()) {
            unscheduleSelf(next)
            scheduleSelf(next, android.os.SystemClock.uptimeMillis() + 50)
        }
    }
    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        /** Left padding that clears the strip: inset, strip and a gap. */
        fun contentInset(density: Float): Int = ((12 + 4 + 12) * density).roundToInt()
    }
}

/**
 * A tappable Glyph tile with text: grey outline on black, and (when [strip] is on) a small light on
 * the left that glows while the tile is the active choice. Focus and press use a soft white ripple
 * so the gamepad cursor is always visible.
 */
class GlyphTileButton(context: Context, private val strip: Boolean = true) :
    androidx.appcompat.widget.AppCompatTextView(context) {
    private val density = resources.displayMetrics.density
    private val tile = GlyphTileDrawable(density, false, strip)
    var active: Boolean = false
        set(value) {
            field = value
            tile.active = value
            setTextColor(if (value || !strip) Glyph.INK else Glyph.withAlpha(Glyph.INK, 210))
            invalidate()
        }

    init {
        val mask = GradientDrawable().apply { cornerRadius = 18f * density; setColor(Color.WHITE) }
        background = android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(Glyph.withAlpha(Glyph.INK, 46)), tile, mask)
        isClickable = true
        isFocusable = true
        typeface = Glyph.ui(context)
        setTextColor(Glyph.INK)
        val start = if (strip) GlyphTileDrawable.contentInset(density) else (16 * density).roundToInt()
        setPaddingRelative(start, (10 * density).roundToInt(), (14 * density).roundToInt(), (10 * density).roundToInt())
        gravity = android.view.Gravity.CENTER_VERTICAL or android.view.Gravity.START
        textAlignment = TEXT_ALIGNMENT_VIEW_START
        stateListAnimator = null
        isAllCaps = false
    }
}
