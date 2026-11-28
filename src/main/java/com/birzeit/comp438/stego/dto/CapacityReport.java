package com.birzeit.comp438.stego.dto;

public record CapacityReport(
        int width,
        int height,
        long rawCapacityBytes,
        long usableBytes,
        long requiredBytes,
        double usagePercent) {

    public boolean fits() {
        return requiredBytes >= 0 && requiredBytes <= rawCapacityBytes;
    }

    public String usableHuman() {
        return humanBytes(usableBytes);
    }

    public String requiredHuman() {
        return requiredBytes < 0 ? "-" : humanBytes(requiredBytes);
    }

    public static String humanBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format("%.1f KB", bytes / 1024.0);
        }
        return String.format("%.2f MB", bytes / (1024.0 * 1024.0));
    }
}
