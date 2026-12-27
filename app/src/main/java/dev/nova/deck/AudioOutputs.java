package dev.nova.deck;

import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.SystemClock;

/** The name of what is playing the sound right now, for the volume tile's Output button. */
final class AudioOutputs {
    private static long readAt;
    private static String last = "Speaker";

    private AudioOutputs() {}

    static String name(Context context) {
        long now = SystemClock.elapsedRealtime();
        if (readAt != 0 && now - readAt < 2000) return last;
        readAt = now;
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        AudioDeviceInfo[] devices = audio == null ? new AudioDeviceInfo[0] : audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
        int best = AudioDeviceInfo.TYPE_BUILTIN_SPEAKER;
        for (AudioDeviceInfo device : devices) if (rank(device.getType()) > rank(best)) best = device.getType();
        return last = label(best);
    }

    /** Android plays to the connected device with the highest rank unless the user chose otherwise. */
    static int rank(int type) {
        switch (type) {
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP: case AudioDeviceInfo.TYPE_BLE_HEADSET: case AudioDeviceInfo.TYPE_BLE_SPEAKER: return 4;
            case AudioDeviceInfo.TYPE_WIRED_HEADPHONES: case AudioDeviceInfo.TYPE_WIRED_HEADSET: return 3;
            case AudioDeviceInfo.TYPE_USB_HEADSET: case AudioDeviceInfo.TYPE_USB_DEVICE: return 2;
            case AudioDeviceInfo.TYPE_HDMI: case AudioDeviceInfo.TYPE_HDMI_ARC: return 1;
            default: return 0;
        }
    }

    static String label(int type) {
        switch (rank(type)) {
            case 4: return "Bluetooth";
            case 3: return "Headphones";
            case 2: return "USB audio";
            case 1: return "HDMI";
            default: return "Speaker";
        }
    }
}
