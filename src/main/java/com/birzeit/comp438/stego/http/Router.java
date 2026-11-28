package com.birzeit.comp438.stego.http;

import com.birzeit.comp438.stego.config.AppConfig;
import com.birzeit.comp438.stego.controller.HomeController;
import com.birzeit.comp438.stego.controller.StegoController;
import com.birzeit.comp438.stego.controller.WatermarkController;
import com.birzeit.comp438.stego.template.TemplateEngine;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Maps HTTP method + path onto a controller method.
 *
 * <p>This single class replaces three Spring pieces at once: the
 * {@code DispatcherServlet} that routed requests, the {@code @GetMapping} /
 * {@code @PostMapping} annotations that declared the routes, and the
 * {@code @ControllerAdvice} that turned exceptions into error pages.</p>
 */
public final class Router implements HttpHandler {

    private static final Logger LOG = Logger.getLogger(Router.class.getName());

    private final HomeController home;
    private final StegoController stego;
    private final WatermarkController watermark;
    private final TemplateEngine templates;
    private final AppConfig config;

    public Router(HomeController home, StegoController stego,
                  WatermarkController watermark, TemplateEngine templates,
                  AppConfig config) {
        this.home = home;
        this.stego = stego;
        this.watermark = watermark;
        this.templates = templates;
        this.config = config;
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        HttpResponse response;
        try {
            response = route(exchange);
        } catch (UploadTooLargeException e) {
            // Was MaxUploadSizeExceededException -> 413.
            response = errorPage(413, e.getMessage());
        } catch (IllegalArgumentException | SecurityException e) {
            response = errorPage(500, "Something went wrong: " + e.getMessage());
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Request failed: " + exchange.getRequestURI(), e);
            response = errorPage(500, "Something went wrong: " + e.getMessage());
        }
        send(exchange, response);
    }

    private HttpResponse route(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase();
        String path = normalise(exchange.getRequestURI().getPath());

        HttpResponse asset = StaticHandler.serve(path);
        if (asset != null) {
            return asset;
        }

        if ("GET".equals(method)) {
            switch (path) {
                case "/", "/home" -> {
                    return home.home();
                }
                case "/limits" -> {
                    return home.limits();
                }
                case "/status" -> {
                    return home.status();
                }
                case "/hide" -> {
                    return stego.hideForm();
                }
                case "/reveal" -> {
                    return stego.revealForm();
                }
                case "/watermark" -> {
                    return watermark.watermarkForm();
                }
                case "/verify" -> {
                    return watermark.verifyForm();
                }
                default -> {
                    if (path.startsWith("/download/")) {
                        String token = URLDecoder.decode(
                                path.substring("/download/".length()), StandardCharsets.UTF_8);
                        return home.download(token);
                    }
                }
            }
        } else if ("POST".equals(method)) {
            FormData form = readForm(exchange);
            switch (path) {
                case "/hide" -> {
                    return stego.hide(form);
                }
                case "/reveal" -> {
                    return stego.reveal(form);
                }
                case "/watermark" -> {
                    return watermark.applyWatermark(form);
                }
                case "/verify" -> {
                    return watermark.verify(form);
                }
                default -> { /* fall through to 404 */ }
            }
        }

        // Was NoResourceFoundException -> 404.
        return errorPage(404,
                "That page does not exist. Use the menu above to hide a secret, recover one, "
                        + "watermark a photo or verify ownership.");
    }

    private FormData readForm(HttpExchange exchange) throws IOException {
        String contentType = exchange.getRequestHeaders().getFirst("Content-Type");
        return MultipartParser.parse(exchange.getRequestBody(), contentType,
                config.maxRequestSizeBytes());
    }

    /** Renders error-page.html, the same view the Spring advice returned. */
    private HttpResponse errorPage(int status, String message) {
        Model model = new Model();
        model.addAttribute("active", "home");
        model.addAttribute("error", message);
        return HttpResponse.html(status, templates.render("error-page", model));
    }

    private static String normalise(String path) {
        if (path == null || path.isEmpty()) {
            return "/";
        }
        if (path.length() > 1 && path.endsWith("/")) {
            return path.substring(0, path.length() - 1);
        }
        return path;
    }

    private static void send(HttpExchange exchange, HttpResponse response) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", response.contentType());
        if (response.contentDisposition() != null) {
            exchange.getResponseHeaders().set("Content-Disposition", response.contentDisposition());
        }
        byte[] body = response.body();
        exchange.sendResponseHeaders(response.status(), body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }
}
