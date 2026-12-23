package dev.nova.deck;

import android.view.SurfaceControl;
import android.view.View;

/**
 * Keeps a window on the handheld screen only: a mirrored second screen (the Dual Screen Add-on
 * without desktop mode, or a TV) and screenshots leave it out. Same mechanism as the dashboard.
 */
final class MirrorExclusion {
    private MirrorExclusion() {}

    static void apply(View view) {
        apply(view, 0);
    }

    private static void apply(View view, int attempt) {
        if (view == null || android.os.Build.VERSION.SDK_INT < 33)
            return;
        view.post(() -> {
            Object transaction = null;
            try {
                Object root = view.getRootSurfaceControl();
                if (root == null) {
                    if (attempt < 5) view.postDelayed(() -> apply(view, attempt + 1), 80);
                    return;
                }
                Object surface = org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(root.getClass(), root, "getSurfaceControl");
                if (!((SurfaceControl) surface).isValid()) {
                    if (attempt < 5) view.postDelayed(() -> apply(view, attempt + 1), 80);
                    return;
                }
                Class<?> txClass = Class.forName("android.view.SurfaceControl$Transaction");
                transaction = txClass.getConstructor().newInstance();
                org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(txClass, transaction, "setSkipScreenshot", surface, true);
                txClass.getMethod("apply").invoke(transaction);
            } catch (Exception unavailable) {
                android.util.Log.w("NovaDeck", "Mirror exclusion unavailable: " + unavailable);
            } finally {
                if (transaction != null)
                    try { transaction.getClass().getMethod("close").invoke(transaction); } catch (Exception ignored) {}
            }
        });
    }
}
