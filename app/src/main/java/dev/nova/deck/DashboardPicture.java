package dev.nova.deck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.View.MeasureSpec;
import android.widget.ImageView;

/**
 * A still picture of Pocket_Dash in the current theme, with a sample song and weather, for the
 * places that offer it: setup and the home page. It is drawn once, so it costs nothing afterwards.
 */
final class DashboardPicture {
    /** The Retroid Pocket 5's own screen. */
    static final int WIDTH_DP = 960, HEIGHT_DP = 540;

    private DashboardPicture() {}

    static ImageView view(Context context, int width) { return view(context, width, HEIGHT_DP); }

    /** @param heightDp a taller screen than the real one shows more rows of widgets */
    static ImageView view(Context context, int width, int heightDp) {
        ImageView picture = new ImageView(context);
        picture.setImageBitmap(draw(context, width, heightDp));
        picture.setScaleType(ImageView.ScaleType.FIT_START);
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return picture;
    }

    static Bitmap draw(Context context, int width, int heightDp) {
        float density = context.getResources().getDisplayMetrics().density;
        DashboardPreview preview = new DashboardPreview(context, width / (WIDTH_DP * density), WIDTH_DP, heightDp);
        preview.setLayout(DashboardPresets.layout(DashboardPresets.MUSIC));
        Bitmap[] result = new Bitmap[1];
        HomeWidgets.withSample(cover(context), () -> {
            preview.refresh();
            int free = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED);
            // A few rounds: some tiles choose their text size once they know how large they are.
            for (int i = 0; i < 3; i++) {
                preview.measure(free, free);
                preview.layout(0, 0, preview.getMeasuredWidth(), preview.getMeasuredHeight());
                DashboardView.settle(preview);
            }
            Bitmap picture = Bitmap.createBitmap(Math.max(1, preview.getWidth()), Math.max(1, preview.getHeight()), Bitmap.Config.ARGB_8888);
            preview.draw(new Canvas(picture));
            result[0] = picture;
        });
        return result[0];
    }

    /** The app's own icon as the album cover, filled to the edges: the middle of the launcher artwork, without its rounding. */
    private static Bitmap cover(Context context) {
        int size = 300, whole = size * 108 / 72, out = (whole - size) / 2;
        Bitmap cover = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        cover.eraseColor(context.getColor(R.color.icon_background));
        Drawable art = context.getDrawable(R.mipmap.ic_launcher_foreground);
        art.setBounds(-out, -out, size + out, size + out);
        art.draw(new Canvas(cover));
        return cover;
    }
}
