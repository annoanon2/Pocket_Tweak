package dev.nova.deck;

import android.content.Context;
import android.os.IBinder;
import android.os.Parcel;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Retroid's privileged PServerBinder service: runs one shell command as root. This is how
 * OdinTools applies SurfaceFlinger saturation and how Jesty RP Charging Separation writes the
 * charge limit; it needs neither wireless debugging nor the PocketTweak helper.
 */
final class RootShell {
    /** The service copies a command into 256 bytes and silently cuts off the rest. */
    static final int LONGEST = 240;
    /** The app's own folder: longer commands are written here and run from the file. */
    private static volatile File folder;
    private static final AtomicInteger count = new AtomicInteger();

    private RootShell() {}

    static void prepare(Context context) {
        folder = context.getApplicationContext().getFilesDir();
    }

    static boolean fits(String command) {
        return command.getBytes(StandardCharsets.UTF_8).length <= LONGEST;
    }

    /** Writes a script only this app can change and returns its file. */
    static File script(File folder, String name, String text) throws java.io.IOException {
        File file = new File(folder, name);
        try (FileOutputStream out = new FileOutputStream(file)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
        return file;
    }

    static boolean available() {
        try {
            return binder() != null;
        } catch (Exception unavailable) {
            return false;
        }
    }

    /** Runs a command (transaction 0, {command, "1"}) and returns the first line it prints, or throws. */
    static String exec(String command) throws Exception {
        return exec(command, "1");
    }

    /** Same, with PServer's second argument: "1" as OdinTools/RetroidJamesDSP, "0" as Jesty. */
    static String exec(String command, String mode) throws Exception {
        if (!fits(command)) {
            if (folder == null)
                throw new IllegalStateException("Command too long");
            File file = script(folder, "root-" + count.incrementAndGet() + ".sh", command + "\n");
            try {
                return exec("sh " + file.getPath(), mode);
            } finally {
                file.delete();
            }
        }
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
