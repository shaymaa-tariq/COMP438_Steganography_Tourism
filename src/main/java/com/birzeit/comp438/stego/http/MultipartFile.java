package com.birzeit.comp438.stego.http;

import java.nio.charset.StandardCharsets;

/**
 * Plain-Java replacement for Spring's {@code MultipartFile}.
 *
 * <p>Holds one part of a {@code multipart/form-data} request in memory. The
 * accessor names are kept identical to the Spring interface so that the
 * controller code that used to receive a Spring {@code MultipartFile} continues
 * to compile and behave in exactly the same way.</p>
 */
public final class MultipartFile {

    private final String fieldName;
    private final String originalFilename;
    private final String contentType;
    private final byte[] bytes;

    public MultipartFile(String fieldName, String originalFilename,
                         String contentType, byte[] bytes) {
        this.fieldName = fieldName;
        this.originalFilename = originalFilename;
        this.contentType = contentType;
        this.bytes = bytes == null ? new byte[0] : bytes;
    }

    public String getFieldName() {
        return fieldName;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getContentType() {
        return contentType;
    }

    /** Mirrors Spring's checked-exception signature; nothing here does I/O. */
    public byte[] getBytes() {
        return bytes;
    }

    public long getSize() {
        return bytes.length;
    }

    /**
     * A part counts as empty when no file was chosen: the browser still sends
     * the part, but with a blank filename and no content.
     */
    public boolean isEmpty() {
        return bytes.length == 0
                && (originalFilename == null || originalFilename.isBlank());
    }

    public String asString() {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}
