package dev.nova.deck;

import static org.junit.Assert.*;

import android.media.AudioDeviceInfo;
import org.junit.Test;

public class AudioOutputsTest {
    @Test public void namesWhatPlays() {
        assertEquals("Speaker", AudioOutputs.label(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER));
        assertEquals("Bluetooth", AudioOutputs.label(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP));
        assertEquals("Headphones", AudioOutputs.label(AudioDeviceInfo.TYPE_WIRED_HEADSET));
        assertEquals("HDMI", AudioOutputs.label(AudioDeviceInfo.TYPE_HDMI));
        assertTrue(AudioOutputs.rank(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP) > AudioOutputs.rank(AudioDeviceInfo.TYPE_HDMI));
    }
}
