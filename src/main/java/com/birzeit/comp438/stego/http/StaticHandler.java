package com.birzeit.comp438.stego.http;

import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

/**
 * Serves {@code /css/**} and {@code /js/**} out of the classpath.
 *
 * <p>Replaces the static-resource handling Spring Boot did automatically for
 * {@code src/main/resources/static}. The path is checked before use so that a
 * crafted URL cannot escape the static directory.</p>
 */
public final class StaticHandler {

    private static final String ROOT = "static";

    private StaticHandler() {
    }

    /** @return the file response, or {@code null} when the path is not a static asset */
    public static HttpResponse serve(String path) {
        if (path == null || !(path.startsWith("/css/") || path.startsWith("/js/"))) {
            return null;
        }
        // Reject traversal attempts outright.
        if (path.contains("..") || path.contains("//")) {
            return null;
        }

        String resource = ROOT + path;
        try (InputStream in = StaticHandler.class.getClassLoader()
                .getResourceAsStream(resource)) {
            if (in == null) {
                return null;
            }
            return HttpResponse.bytes(200, contentTypeOf(path), in.readAllBytes());
        } catch (IOException e) {
            return null;
        }
    }

    private static String contentTypeOf(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".css")) {
            return "text/css; charset=UTF-8";
        }
        if (lower.endsWith(".js")) {
            return "application/javascript; charset=UTF-8";
        }
        if (lower.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        return "application/octet-stream";
    }
}
