package com.birzeit.comp438.stego.controller;

import com.birzeit.comp438.stego.http.HttpResponse;
import com.birzeit.comp438.stego.http.Model;
import com.birzeit.comp438.stego.service.ResultStore;
import com.birzeit.comp438.stego.service.WatermarkService;
import com.birzeit.comp438.stego.template.TemplateEngine;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;


public class HomeController {

    private final ResultStore results;
    private final WatermarkService watermark;
    private final TemplateEngine templates;

    public HomeController(ResultStore results, WatermarkService watermark,
                          TemplateEngine templates) {
        this.results = results;
        this.watermark = watermark;
        this.templates = templates;
    }

    /** GET / and /home */
    public HttpResponse home() {
        Model model = new Model();
        model.addAttribute("active", "home");
        return HttpResponse.html(templates.render("index", model));
    }

    /** GET /limits */
    public HttpResponse limits() {
        Model model = new Model();
        model.addAttribute("active", "limits");
        model.addAttribute("tileSize", watermark.tileSize());
        return HttpResponse.html(templates.render("limits", model));
    }

    /** GET /download/{token} */
    public HttpResponse download(String token) {
        ResultStore.Artefact artefact = results.get(token);
        if (artefact == null) {
            return HttpResponse.notFound();
        }
        String encoded = URLEncoder.encode(artefact.fileName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String disposition = "attachment; filename=\"" + artefact.fileName()
                + "\"; filename*=UTF-8''" + encoded;
        return HttpResponse.attachment(artefact.data(), artefact.contentType(), disposition);
    }

    /** GET /status - the same JSON body the Spring version produced. */
    public HttpResponse status() {
        String json = """
                {
                  "application": "SafarGuard",
                  "domain": "Tourism and Hospitality",
                  "course": "COMP438 - Encryption Theory, Birzeit University",
                  "steganography": "Raw payload embedded by simple sequential LSB (bit plane 0, no passphrase)",
                  "watermarking": "Redundant tiled ownership record (bit plane 1) + visible banner",
                  "pendingArtefacts": %d
                }""".formatted(results.size());
        return HttpResponse.json(json);
    }
}
