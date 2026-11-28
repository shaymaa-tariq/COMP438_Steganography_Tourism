package com.birzeit.comp438.stego.http;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hand-written {@code multipart/form-data} parser (RFC 7578).
 *
 * <p>This replaces the multipart resolver that Spring Boot configured through
 * {@code spring.servlet.multipart.*}. It works on raw bytes throughout, which
 * matters because the uploaded photos and the hidden payloads are binary: any
 * detour through a String would corrupt them.</p>
 */
public final class MultipartParser {

    private static final byte[] CRLF = {'\r', '\n'};
    private static final byte[] DASHDASH = {'-', '-'};

    private MultipartParser() {
    }

    /**
     * Reads the whole body and splits it into parts.
     *
     * @param contentType the request's {@code Content-Type} header, which
     *                    carries the boundary token
     * @param maxBytes    hard ceiling on the request size, enforced the same
     *                    way {@code spring.servlet.multipart.max-request-size}
     *                    used to be
     */
    public static FormData parse(InputStream body, String contentType, long maxBytes)
            throws IOException {

        String boundary = boundaryOf(contentType);
        if (boundary == null) {
            throw new IllegalArgumentException("The upload was not sent as multipart/form-data.");
        }

        byte[] data = readAll(body, maxBytes);
        byte[] delimiter = concat(DASHDASH, boundary.getBytes(StandardCharsets.ISO_8859_1));

        List<MultipartFile> files = new ArrayList<>();
        List<String[]> fields = new ArrayList<>();

        int pos = indexOf(data, delimiter, 0);
        if (pos < 0) {
            return new FormData(fields, files);
        }
        pos += delimiter.length;

        while (pos < data.length) {
            // "--" straight after a delimiter marks the end of the body.
            if (pos + 1 < data.length && data[pos] == '-' && data[pos + 1] == '-') {
                break;
            }
            // Skip the CRLF that follows the delimiter.
            if (pos + 1 < data.length && data[pos] == '\r' && data[pos + 1] == '\n') {
                pos += 2;
            }

            int headerEnd = indexOf(data, new byte[]{'\r', '\n', '\r', '\n'}, pos);
            if (headerEnd < 0) {
                break;
            }
            String headerBlock = new String(data, pos, headerEnd - pos, StandardCharsets.UTF_8);
            int contentStart = headerEnd + 4;

            int next = indexOf(data, concat(CRLF, delimiter), contentStart);
            if (next < 0) {
                break;
            }

            byte[] content = new byte[next - contentStart];
            System.arraycopy(data, contentStart, content, 0, content.length);

            PartHeaders headers = PartHeaders.parse(headerBlock);
            if (headers.name() != null) {
                if (headers.fileName() != null) {
                    files.add(new MultipartFile(headers.name(), headers.fileName(),
                            headers.contentType(), content));
                } else {
                    fields.add(new String[]{headers.name(),
                            new String(content, StandardCharsets.UTF_8)});
                }
            }
            pos = next + CRLF.length + delimiter.length;
        }
        return new FormData(fields, files);
    }

    /** Parsed {@code Content-Disposition}/{@code Content-Type} of a single part. */
    private record PartHeaders(String name, String fileName, String contentType) {

        static PartHeaders parse(String block) {
            String name = null;
            String fileName = null;
            String type = null;

            for (String line : block.split("\r\n")) {
                String lower = line.toLowerCase(Locale.ROOT);
                if (lower.startsWith("content-disposition:")) {
                    name = attribute(line, "name");
                    fileName = attribute(line, "filename");
                } else if (lower.startsWith("content-type:")) {
                    type = line.substring("content-type:".length()).trim();
                }
            }
            return new PartHeaders(name, fileName, type);
        }

        /** Pulls {@code key="value"} out of a header line. */
        private static String attribute(String line, String key) {
            String needle = key + "=\"";
            int at = line.toLowerCase(Locale.ROOT).indexOf(needle);
            if (at < 0) {
                return null;
            }
            int start = at + needle.length();
            int end = line.indexOf('"', start);
            return end < 0 ? null : line.substring(start, end);
        }
    }

    private static String boundaryOf(String contentType) {
        if (contentType == null) {
            return null;
        }
        String lower = contentType.toLowerCase(Locale.ROOT);
        if (!lower.startsWith("multipart/form-data")) {
            return null;
        }
        int at = lower.indexOf("boundary=");
        if (at < 0) {
            return null;
        }
        String value = contentType.substring(at + "boundary=".length()).trim();
        int semi = value.indexOf(';');
        if (semi >= 0) {
            value = value.substring(0, semi).trim();
        }
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static byte[] readAll(InputStream in, long maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 16);
        byte[] buffer = new byte[1 << 16];
        long total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new UploadTooLargeException(
                        "That upload is larger than the " + (maxBytes / (1024 * 1024))
                                + " MB limit. Use a smaller photo or a smaller secret file.");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }

    private static byte[] concat(byte[] a, byte[] b) {
        byte[] out = new byte[a.length + b.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        return out;
    }

    /** Plain byte-array search; no regex, so binary content is safe. */
    private static int indexOf(byte[] haystack, byte[] needle, int from) {
        outer:
        for (int i = Math.max(0, from); i <= haystack.length - needle.length; i++) {
            for (int j = 0; j < needle.length; j++) {
                if (haystack[i + j] != needle[j]) {
                    continue outer;
                }
            }
            return i;
        }
        return -1;
    }
}
