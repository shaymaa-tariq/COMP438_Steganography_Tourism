package com.birzeit.comp438.stego.dto;

public record WatermarkVerification(
        boolean found,
        String owner,
        String assetId,
        String issuedAt,
        double confidence,
        boolean metadataComplete,
        String message) {

    public static WatermarkVerification notFound(String message) {
        return new WatermarkVerification(false, null, null, null, 0, false, message);
    }
}
