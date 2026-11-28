package com.birzeit.comp438.stego.dto;

public record EmbedOutcome(
        String stegoBase64,
        String coverBase64,
        String downloadName,
        long payloadBytes,
        CapacityReport capacity,
        double psnrDb,
        double changedChannelPercent) {

    public String psnrDisplay() {
        if (Double.isInfinite(psnrDb)) {
            return "identical";
        }
        return String.format("%.2f dB", psnrDb);
    }

    public String changedDisplay() {
        return String.format("%.3f %%", changedChannelPercent);
    }

    public String payloadHuman() {
        return CapacityReport.humanBytes(payloadBytes);
    }
}
