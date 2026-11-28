package com.birzeit.comp438.stego.dto;

import java.nio.charset.StandardCharsets;

public record ExtractionResult(byte[] payload, String fileName, boolean isFile) {

    public String asText() {
        return new String(payload, StandardCharsets.UTF_8);
    }

    public int size() {
        return payload.length;
    }
}
