package dev.nova.deck;

import android.os.IBinder;
import android.os.Parcel;
import java.nio.charset.StandardCharsets;

/**
 * Retroid's privileged PServerBinder service: runs one shell command as root. This is how
 * OdinTools applies SurfaceFlinger saturation and how Jesty RP Charging Separation writes the
 * charge limit; it needs neither wireless debugging nor the PocketTweak helper.
 */
final class RootShell {
    private RootShell() {}

    static boolean available() {
        try {
            return binder() != null;
        } catch (Exception unavailable) {
            return false;
        }
    }

    /** Runs a command (transaction 0, {command, "1"}) and returns its output, or throws. */
    static String exec(String command) throws Exception {
        return exec(command, "1");
    }

    /** Same, with PServer's second argument: "1" as OdinTools/RetroidJamesDSP, "0" as Jesty. */
    static String exec(String command, String mode) throws Exception {
        IBinder binder = binder();
        if (binder == null)
            throw new IllegalStateException("PServerBinder unavailable");
        Parcel request = Parcel.obtain(), reply = Parcel.obtain();
        try {
            request.writeStringArray(new String[] {command, mode});
            if (!binder.transact(0, request, reply, 0))
                throw new IllegalStateException("PServerBinder rejected the command");
            byte[] output = reply.createByteArray();
            return output == null ? "" : new String(output, StandardCharsets.UTF_8).trim();
        } finally {
            request.recycle();
            reply.recycle();
        }
    }

    private static IBinder binder() throws Exception {
        Class<?> serviceManager = Class.forName("android.os.ServiceManager");
        try {
            return (IBinder) serviceManager.getMethod("getService", String.class)
                    .invoke(null, "PServerBinder");
        } catch (ReflectiveOperationException restricted) {
            return (IBinder) org.lsposed.hiddenapibypass.HiddenApiBypass.invoke(
                    serviceManager, null, "getService", "PServerBinder");
        }
    }
}
