package dev.nova.deck;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;

/** The user's own picture for the floating button, kept in the app's files. */
final class FloatingImage {
    private static Bitmap cached;
    private static long cachedStamp = -1;

    private FloatingImage() {}

    static File file(Context context) {
        return new File(context.getFilesDir(), "floating-button.png");
    }

    static boolean has(Context context) {
        return file(context).isFile();
    }

    static synchronized Bitmap bitmap(Context context) {
        File file = file(context);
        if (!file.isFile()) {
            cached = null;
            cachedStamp = -1;
            return null;
        }
        if (cached != null && cachedStamp == file.lastModified())
            return cached;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getPath(), bounds);
        while (bounds.outWidth / options.inSampleSize > 512 || bounds.outHeight / options.inSampleSize > 512)
            options.inSampleSize *= 2;
        cached = BitmapFactory.decodeFile(file.getPath(), options);
        cachedStamp = file.lastModified();
        return cached;
    }

    static synchronized void clear(Context context) {
        //noinspection ResultOfMethodCallIgnored
        file(context).delete();
        cached = null;
        cachedStamp = -1;
    }
}
