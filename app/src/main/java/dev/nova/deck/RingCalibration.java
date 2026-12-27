package dev.nova.deck;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Lights one LED after another in red. The stick is held towards it while the light turns green, and that
 * place is remembered, so it can be done looking at the sticks or at the screen.
 */
final class RingCalibration {
    /** Recognises a stick that is held still in one direction, and waits for it to come back in between. */
    static final class Hold {
        static final long TIME = 1400;
        private boolean ready = true;
        private long since = -1;
        private double x, y;
        float progress;
        /** The stick has to come back to the middle before the next one counts. */
        boolean letGo() { return !ready; }

        /** The direction in degrees once it was held long enough, else -1. */
        int step(float stickX, float stickY, long now) {
            double far = Math.hypot(stickX, stickY);
            if (!ready) {
                if (far < .35) ready = true;
                progress = 0;
                return -1;
            }
            if (far < .7) {
                since = -1;
                progress = 0;
                return -1;
            }
            double ux = stickX / far, uy = stickY / far, length = Math.hypot(x, y);
            // More than about 15 degrees away from where the hold began is a new direction.
            if (since < 0 || (ux * x + uy * y) / length < .966) {
                since = now;
                x = ux;
                y = uy;
            } else {
                x += ux;
                y += uy;
            }
            progress = Math.min(1, (now - since) / (float) TIME);
            if (progress < 1) return -1;
            ready = false;
            since = -1;
            progress = 0;
            return Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(y, x))), 360);
        }
    }

    private RingCalibration() {}

    static void show(OverlayService host, Runnable done) {
        DashSheet sheet = new DashSheet(host.dialogContext(), "Calibrate the LEDs");
        Rings rings = fill(host, sheet, done);
        host.showSheet(sheet, 520);
        rings.requestFocus();
    }

    static Rings fill(OverlayService host, DashSheet sheet, Runnable done) {
        TextView title = SettingsKit.label(sheet.context, "", 14, ControlStyle.MUTED);
        title.setGravity(Gravity.CENTER);
        sheet.body.addView(title, new LinearLayout.LayoutParams(-1, -2));
        Banner banner = new Banner(sheet.context);
        sheet.body.addView(banner, new LinearLayout.LayoutParams(-1, sheet.dp(76)));
        Rings rings = new Rings(sheet.context, RingLights.places(host));
        rings.banner = banner;
        rings.next = (led, places) -> {
            if (led == 8) {
                RingLights.savePlaces(host, places);
                sheet.dialog.dismiss();
                host.message("LEDs calibrated");
                return;
            }
            RingLights.guide(led);
            boolean left = led < 4;
            title.setText((left ? "Left stick" : "Right stick") + "  \u00b7  " + (led % 4 + 1) + " of 4");
            banner.stick = left ? "LEFT STICK" : "RIGHT STICK";
        };
        sheet.body.addView(rings, new LinearLayout.LayoutParams(-1, sheet.dp(150)));
        LinearLayout row = new LinearLayout(sheet.context);
        android.widget.Button again = new android.widget.Button(sheet.context), cancel = new android.widget.Button(sheet.context);
        again.setText("Start over");
        cancel.setText("Cancel");
        host.styleSettingsButton(again);
        host.styleSettingsButton(cancel);
        again.setOnClickListener(v -> { rings.begin(); rings.requestFocus(); });
        cancel.setOnClickListener(v -> sheet.dialog.dismiss());
        row.addView(again, new LinearLayout.LayoutParams(0, sheet.dp(48), 1));
        row.addView(cancel, new LinearLayout.LayoutParams(0, sheet.dp(48), 1));
        sheet.body.addView(row, new LinearLayout.LayoutParams(-1, -2));
        // However the window closes, the lights go back to normal. (Its dismiss listener belongs to the host.)
        rings.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                rings.led = -1;
                RingLights.guide(-1);
                new android.os.Handler(android.os.Looper.getMainLooper()).post(done);
            }
        });
        rings.begin();
        return rings;
    }

    interface Next { void led(int led, int[] places); }

    /** Both rings with their LEDs. While calibrating it takes the stick's movement for itself. */
    static final class Rings extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ring = new RectF();
        private final int[] places;
        private final int[] found = new int[8];
        private final float[] own = new float[4];
        private Hold hold = new Hold();
        Next next;
        Banner banner;
        private boolean done;
        int led = -1;

        Rings(Context context, int[] places) {
            super(context);
            this.places = places;
            setFocusable(true);
            setFocusableInTouchMode(true);
            setDefaultFocusHighlightEnabled(false);
            setContentDescription("Stick rings");
        }

        void begin() {
            led = 0;
            done = false;
            hold = new Hold();
            next.led(0, found);
            invalidate();
        }

        private float stick(int axis) {
            return StickInput.listening ? StickInput.sticks[axis] : own[axis];
        }

        @Override public boolean onGenericMotionEvent(MotionEvent event) {
            if (led < 0 || !event.isFromSource(InputDevice.SOURCE_JOYSTICK) || event.getActionMasked() != MotionEvent.ACTION_MOVE)
                return super.onGenericMotionEvent(event);
            // The D-pad arrives this way too and has to reach the buttons.
            if (event.getAxisValue(MotionEvent.AXIS_HAT_X) != 0 || event.getAxisValue(MotionEvent.AXIS_HAT_Y) != 0) return false;
            own[0] = event.getAxisValue(MotionEvent.AXIS_X);
            own[1] = event.getAxisValue(MotionEvent.AXIS_Y);
            own[2] = event.getAxisValue(MotionEvent.AXIS_Z);
            own[3] = event.getAxisValue(MotionEvent.AXIS_RZ);
            return true;
        }

        @Override protected void onDraw(Canvas canvas) {
            if (led >= 0 && !done) {
                int side = led / 4 * 2, place = hold.step(stick(side), stick(side + 1), SystemClock.uptimeMillis());
                RingLights.guideShare(place >= 0 ? 1 : hold.progress);
                if (place >= 0) {
                    found[led] = place;
                    done = true;
                    Haptics.longPress(this);
                    // Green for a moment, so it can be seen on the stick as well.
                    postDelayed(() -> {
                        if (!done || led < 0) return;
                        done = false;
                        int now = ++led;
                        if (led == 8) led = -1;
                        next.led(now, found);
                    }, 550);
                }
            }
            if (banner != null && led >= 0) banner.show(done ? Banner.GOOD : hold.letGo() ? Banner.BACK : hold.progress > 0 ? Banner.HOLD : Banner.TILT, done ? 1 : hold.progress);
            float radius = getHeight() * .34f, line = getHeight() * .07f;
            for (int i = 0; i < 2; i++) {
                float cx = getWidth() * (i == 0 ? .28f : .72f), cy = getHeight() / 2f, x = stick(i * 2), y = stick(i * 2 + 1);
                boolean turn = led < 0 || led / 4 == i;
                ring.set(cx - radius, cy - radius, cx + radius, cy + radius);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(line);
                paint.setColor(turn ? ControlStyle.DIM : ControlStyle.ELEVATED);
                canvas.drawCircle(cx, cy, radius, paint);
                if (led >= 0 && turn && hold.progress > 0) {
                    paint.setColor(Banner.colour(hold.progress));
                    float middle = (float) Math.toDegrees(Math.atan2(y, x)), sweep = 60 * hold.progress;
                    canvas.drawArc(ring, middle - sweep / 2, sweep, false, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(turn ? ControlStyle.TEXT : ControlStyle.DIM);
                canvas.drawCircle(cx + x * radius * .4f, cy + y * radius * .4f, radius * .34f, paint);
                for (int k = 0; k < 4; k++) {
                    int number = i * 4 + k;
                    if (led >= 0 && number >= led) continue;
                    double angle = Math.toRadians(led >= 0 ? found[number] : places[number]);
                    paint.setColor(led >= 0 ? ControlStyle.RED : ControlStyle.TEXT);
                    canvas.drawCircle(cx + (float) Math.cos(angle) * radius * 1.27f, cy + (float) Math.sin(angle) * radius * 1.27f, line * .45f, paint);
                }
            }
            if (led >= 0) postInvalidateOnAnimation();
        }
    }

    /** What to do right now, large enough to notice next to the sticks: a bar that fills while holding. */
    static final class Banner extends View {
        static final int TILT = 0, HOLD = 1, GOOD = 2, BACK = 3;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        String stick = "";
        private int state;
        private float share, size = 1;

        Banner(Context context) { super(context); }

        static int colour(float share) {
            int[] light = RingLights.guideColour(share);
            return LedConfig.rgb(Math.min(255, light[0] * 5), Math.min(230, light[1] * 5), 40);
        }

        void show(int state, float share) {
            if (state != this.state) setContentDescription(text(state).toLowerCase(java.util.Locale.ROOT));
            this.state = state;
            this.share = share;
            invalidate();
        }

        private String text(int state) {
            return state == HOLD ? "HOLD" : state == GOOD ? "GOT IT" : state == BACK ? "LET GO" : "TILT " + stick + " TO THE LIGHT";
        }

        @Override protected void onDraw(Canvas canvas) {
            float d = getResources().getDisplayMetrics().density, round = 22 * d;
            box.set(0, 6 * d, getWidth(), getHeight() - 6 * d);
            paint.setColor(ControlStyle.ELEVATED);
            canvas.drawRoundRect(box, round, round, paint);
            boolean filled = state == HOLD || state == GOOD;
            if (filled) {
                canvas.save();
                canvas.clipRect(0, 0, getWidth() * Math.max(.04f, share), getHeight());
                paint.setColor(colour(share));
                canvas.drawRoundRect(box, round, round, paint);
                canvas.restore();
            }
            boolean big = state != TILT;
            // HOLD beats like a pulse until it is done.
            float wanted = state == HOLD ? 1 + .09f * (float) Math.sin(SystemClock.uptimeMillis() / 90.0) : 1;
            size += (wanted - size) * .5f;
            paint.setTypeface(ControlStyle.dot(getContext()));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize((big ? 42 : 21) * d * size);
            float widest = getWidth() - 24 * d, wide = paint.measureText(text(state));
            if (wide > widest) paint.setTextSize(paint.getTextSize() * widest / wide);
            float y = getHeight() / 2f - (paint.ascent() + paint.descent()) / 2;
            if (filled) paint.setShadowLayer(7 * d, 0, 0, 0xCC000000);
            paint.setColor(filled ? 0xFFFFFFFF : ControlStyle.TEXT);
            canvas.drawText(text(state), getWidth() / 2f, y, paint);
            paint.clearShadowLayer();
            if (state == HOLD) postInvalidateOnAnimation();
        }
    }
}
