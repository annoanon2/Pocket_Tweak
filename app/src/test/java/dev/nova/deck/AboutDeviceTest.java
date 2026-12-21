package dev.nova.deck;

import static org.junit.Assert.assertEquals;

import java.util.TreeMap;
import org.junit.Test;

public class AboutDeviceTest {
    @Test public void ufsSpecificationVersions() {
        assertEquals("UFS 3.1", AboutDevice.ufsVersion("0x0310"));
        assertEquals("UFS 2.2", AboutDevice.ufsVersion("0x0220"));
        assertEquals("UFS 4.0", AboutDevice.ufsVersion("0x400"));
        assertEquals("", AboutDevice.ufsVersion("garbage"));
    }

    @Test public void wearAndCapacity() {
        assertEquals("0–10% used", AboutDevice.wear("0x01"));
        assertEquals("Past rated life", AboutDevice.wear("0x0B"));
        assertEquals("5000 mAh", AboutDevice.mah(5_000_000));
        assertEquals("5000 mAh", AboutDevice.mah(5000));
    }

    @Test public void processorAndGraphics() {
        assertEquals("Snapdragon 865", AboutDevice.socMarketing("SM8250"));
        assertEquals("", AboutDevice.socMarketing("XYZ"));
        TreeMap<Long, Integer> clusters = new TreeMap<>();
        clusters.put(1_804_800L, 4);
        clusters.put(2_419_200L, 3);
        clusters.put(2_841_600L, 1);
        assertEquals("8 (4× 1.80 + 3× 2.42 + 1× 2.84 GHz)", AboutDevice.clusters(8, clusters));
        assertEquals("1.3", AboutDevice.vulkanVersion((1 << 22) | (3 << 12)));
        assertEquals("3.2 (driver V@0502.0)", AboutDevice.glesVersion("OpenGL ES 3.2 V@0502.0 (GIT@abc)"));
        assertEquals(8, AboutDevice.nominalGb(7_800_000_000L));
        assertEquals(12, AboutDevice.nominalGb(11_500_000_000L));
    }

    @Test public void enthusiastDetails() {
        String[] temps = AboutDevice.temperatures("cpu-0-0-usr:41200 cpu-1-0-usr:45800 gpuss-0-usr:39800 battery:31000 xo-therm:33500 bogus");
        assertEquals("46 °C", temps[0]);
        assertEquals("40 °C", temps[1]);
        assertEquals("31 °C", temps[2]);
        assertEquals("34 °C", temps[3]);
        assertEquals("", AboutDevice.temperatures("")[0]);
        assertEquals("kyber", AboutDevice.selected("mq-deadline [kyber] none"));
        assertEquals("4.0 GB", AboutDevice.size(4_294_967_296L));
        assertEquals("UFS 3.1 (spec sheet)", AboutDevice.storageType("1d84000.ufshc", "Retroid Pocket 5"));
        assertEquals("UFS", AboutDevice.storageType("1d84000.ufshc", "Odin2"));
        assertEquals("eMMC", AboutDevice.storageType("4744000.sdhci", "Phone"));
    }
}
