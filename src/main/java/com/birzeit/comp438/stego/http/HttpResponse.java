package com.birzeit.comp438.stego.http;

import java.nio.charset.StandardCharsets;

/**
 * What a controller method returns: either a rendered HTML page, a JSON body,
 * or a binary file download.
 *
 * <p>Replaces both {@code ResponseEntity} and the "return a view name" style of
 * Spring MVC. The router writes whichever of these it is straight onto the
 * {@code HttpExchange}.</p>
 */
public final class HttpResponse {

    private final int status;
    private final String contentType;
    private final byte[] body;
    private final String contentDisposition;

    private HttpResponse(int status, String contentType, byte[] body,
                         String contentDisposition) {
        this.status = status;
        this.contentType = contentType;
        this.body = body;
        this.contentDisposition = contentDisposition;
    }

    public static HttpResponse html(String markup) {
        return new HttpResponse(200, "text/html; charset=UTF-8",
                markup.getBytes(StandardCharsets.UTF_8), null);
    }

    public static HttpResponse html(int status, String markup) {
        return new HttpResponse(status, "text/html; charset=UTF-8",
                markup.getBytes(StandardCharsets.UTF_8), null);
    }

    public static HttpResponse json(String body) {
        return new HttpResponse(200, "application/json; charset=UTF-8",
                body.getBytes(StandardCharsets.UTF_8), null);
    }

    /** A file download, carrying the same Content-Disposition the old controller built. */
    public static HttpResponse attachment(byte[] data, String contentType, String disposition) {
        return new HttpResponse(200, contentType, data, disposition);
    }

    public static HttpResponse bytes(int status, String contentType, byte[] data) {
        return new HttpResponse(status, contentType, data, null);
    }

    public static HttpResponse notFound() {
        return new HttpResponse(404, "text/plain; charset=UTF-8",
                "Not found".getBytes(StandardCharsets.UTF_8), null);
    }

    public int status() {
        return status;
    }

    public String contentType() {
        return contentType;
    }

    public byte[] body() {
        return body;
    }

    public String contentDisposition() {
        return contentDisposition;
    }
}
