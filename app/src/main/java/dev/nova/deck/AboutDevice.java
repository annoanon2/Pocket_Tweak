package dev.nova.deck;

import java.util.Locale;
import java.util.Map;

/** Pure formatting for the About device page (kept apart so it can be unit-tested). */
final class AboutDevice {
    private AboutDevice() {}

    private static final String[][] SOCS = {
        {"SM8250", "Snapdragon 865"}, {"SM8250-AC", "Snapdragon 870"}, {"SM8150", "Snapdragon 855"},
        {"SM8350", "Snapdragon 888"}, {"SM8450", "Snapdragon 8 Gen 1"}, {"SM8475", "Snapdragon 8+ Gen 1"},
        {"SM8550", "Snapdragon 8 Gen 2"}, {"QCS8550", "Snapdragon 8 Gen 2"}, {"SM8650", "Snapdragon 8 Gen 3"},
        {"SM8750", "Snapdragon 8 Elite"}, {"SM7325", "Snapdragon 778G"}, {"SM7250", "Snapdragon 765G"},
        {"SM7450", "Snapdragon 7 Gen 1"}, {"SM6115", "Snapdragon 662"}, {"SM6225", "Snapdragon 680"},
        {"SM6375", "Snapdragon 695"}, {"SM4350", "Snapdragon 480"}, {"QCS6490", "QCS6490"},
        {"MT6891", "Dimensity 1100"}, {"MT6893", "Dimensity 1200"}, {"MT6877", "Dimensity 900"},
        {"MT6789", "Helio G99"}, {"T618", "Unisoc T618"}, {"T820", "Unisoc T820"},
    };

    static String socMarketing(String model) {
        if (model == null)
            return "";
        for (String[] soc : SOCS)
            if (soc[0].equalsIgnoreCase(model.trim()))
                return soc[1];
        return "";
    }

    /** UFS specification_version (e.g. 0x0310) → "UFS 3.1". */
    static String ufsVersion(String raw) {
        long v = number(raw);
        if (v <= 0)
            return "";
        long major = (v >> 8) & 0xff, minor = (v >> 4) & 0xf;
        if (major < 1 || major > 9)
            return "";
        return String.format(Locale.ROOT, "UFS %d.%d", major, minor);
    }

    /**
     * When the UFS descriptor can't be read: the boot device still says UFS or eMMC, and the
     * Retroid Pocket 5 / Mini spec sheets list UFS 3.1.
     */
    static String storageType(String bootDevice, String model) {
        String boot = bootDevice == null ? "" : bootDevice.toLowerCase(Locale.ROOT);
        String device = model == null ? "" : model.toLowerCase(Locale.ROOT);
        boolean retroid = device.contains("pocket 5") || device.contains("pocket mini") || device.contains("rp5");
        if (boot.contains("ufs") || boot.isEmpty() && retroid)
            return retroid ? "UFS 3.1 (spec sheet)" : "UFS";
        if (boot.contains("sdhci") || boot.contains("mmc"))
            return "eMMC";
        return "";
    }

    /**
     * "cpu-1-0-usr:41200 gpuss-0-usr:39800 battery:31000" → hottest reading per group, in °C:
     * {cpu, gpu, battery, skin}; empty strings where there's none.
     */
    static String[] temperatures(String raw) {
        double[] hottest = {Double.NaN, Double.NaN, Double.NaN, Double.NaN};
        if (raw != null)
            for (String item : raw.trim().split("\\s+")) {
                int colon = item.lastIndexOf(':');
                if (colon <= 0)
                    continue;
                String type = item.substring(0, colon).toLowerCase(Locale.ROOT);
                String reading = item.substring(colon + 1);
                if (!reading.matches("-?\\d+"))
                    continue;
                long value = Long.parseLong(reading);
                double celsius = Math.abs(value) > 1000 ? value / 1000d : value;
                if (celsius < -40 || celsius > 150)
                    continue;
                int group = type.startsWith("cpu") ? 0 : type.startsWith("gpu") ? 1 : type.equals("battery") ? 2
                        : type.startsWith("skin") || type.startsWith("xo-therm") ? 3 : -1;
                if (group >= 0 && (Double.isNaN(hottest[group]) || celsius > hottest[group]))
                    hottest[group] = celsius;
            }
        String[] result = new String[4];
        for (int i = 0; i < 4; i++)
            result[i] = Double.isNaN(hottest[i]) ? "" : String.format(Locale.ROOT, "%.0f °C", hottest[i]);
        return result;
    }

    /** "mq-deadline [kyber] none" → "kyber". */
    static String selected(String raw) {
        if (raw == null)
            return "";
        int open = raw.indexOf('['), close = raw.indexOf(']');
        return open >= 0 && close > open ? raw.substring(open + 1, close) : raw.trim();
    }

    /** Bytes → "4.0 GB" / "512 MB". */
    static String size(long bytes) {
        if (bytes <= 0)
            return "";
        double gb = bytes / 1_073_741_824d;
        return gb >= 1 ? String.format(Locale.ROOT, "%.1f GB", gb) : Math.round(bytes / 1_048_576d) + " MB";
    }

    /** JEDEC life-time estimate (0x01 = 0–10 % used … 0x0B = past its rated life). */
    static String wear(String raw) {
        long v = number(raw);
        if (v <= 0)
            return "";
        if (v >= 11)
            return "Past rated life";
        return String.format(Locale.ROOT, "%d–%d%% used", (v - 1) * 10, v * 10);
    }

    static String ddr(String raw) {
        if (raw == null)
            return "";
        String value = raw.trim().toUpperCase(Locale.ROOT);
        return value.startsWith("LPDDR") || value.startsWith("DDR") ? value : "";
    }

    /** µAh (or mAh) → "5000 mAh". */
    static String mah(long value) {
        long mah = value > 100_000 ? Math.round(value / 1000d) : value;
        return mah + " mAh";
    }

    /** Parses decimal or 0x-prefixed hex; -1 when it is neither. */
    static long number(String raw) {
        if (raw == null)
            return -1;
        String value = raw.trim();
        try {
            if (value.startsWith("0x") || value.startsWith("0X"))
                return Long.parseLong(value.substring(2), 16);
            return Long.parseLong(value);
        } catch (NumberFormatException notNumber) {
            return -1;
        }
    }

    /** "8 (4× 1.80 + 3× 2.42 + 1× 2.84 GHz)" from max kHz → core count. */
    static String clusters(int cores, Map<Long, Integer> byMaxKhz) {
        if (byMaxKhz == null || byMaxKhz.isEmpty())
            return String.valueOf(cores);
        StringBuilder text = new StringBuilder();
        int counted = 0;
        for (Map.Entry<Long, Integer> cluster : byMaxKhz.entrySet()) {
            if (text.length() > 0)
                text.append(" + ");
            text.append(cluster.getValue()).append("× ")
                    .append(String.format(Locale.ROOT, "%.2f", cluster.getKey() / 1_000_000d));
            counted += cluster.getValue();
        }
        return Math.max(cores, counted) + " (" + text + " GHz)";
    }

    static String vulkanVersion(int encoded) {
        int major = encoded >>> 22, minor = (encoded >>> 12) & 0x3ff;
        return major + "." + minor;
    }

    /** "OpenGL ES 3.2 V@0502.0 (GIT@…)" → "3.2 (driver V@0502.0)". */
    static String glesVersion(String raw) {
        if (raw == null)
            return null;
        String value = raw.trim();
        if (value.startsWith("OpenGL ES"))
            value = value.substring(9).trim();
        String[] parts = value.split("\\s+");
        if (parts.length == 0)
            return raw;
        String driver = parts.length > 1 && parts[1].startsWith("V@") ? parts[1] : "";
        return driver.isEmpty() ? parts[0] : parts[0] + " (driver " + driver + ")";
    }

    /** Marketing size from usable bytes: 7.3 GB usable → 8. */
    static int nominalGb(long bytes) {
        double gb = bytes / 1073741824d;
        int[] sizes = {1, 2, 3, 4, 6, 8, 10, 12, 16, 18, 24, 32, 48, 64};
        for (int size : sizes)
            if (gb <= size)
                return size;
        return (int) Math.ceil(gb);
    }
}
