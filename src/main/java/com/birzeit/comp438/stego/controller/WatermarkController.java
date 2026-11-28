package com.birzeit.comp438.stego.controller;

import com.birzeit.comp438.stego.dto.WatermarkVerification;
import com.birzeit.comp438.stego.http.FormData;
import com.birzeit.comp438.stego.http.HttpResponse;
import com.birzeit.comp438.stego.http.Model;
import com.birzeit.comp438.stego.service.LsbSteganographyService;
import com.birzeit.comp438.stego.service.ResultStore;
import com.birzeit.comp438.stego.service.WatermarkService;
import com.birzeit.comp438.stego.template.TemplateEngine;
import com.birzeit.comp438.stego.util.ImageUtil;

import java.awt.image.BufferedImage;


public class WatermarkController {

    private final WatermarkService watermark;
    private final LsbSteganographyService stego;
    private final ResultStore results;
    private final TemplateEngine templates;

    public WatermarkController(WatermarkService watermark,
                               LsbSteganographyService stego,
                               ResultStore results,
                               TemplateEngine templates) {
        this.watermark = watermark;
        this.stego = stego;
        this.results = results;
        this.templates = templates;
    }

    /** GET /watermark */
    public HttpResponse watermarkForm() {
        Model model = new Model();
        model.addAttribute("active", "watermark");
        return HttpResponse.html(templates.render("watermark", model));
    }

    /** POST /watermark */
    public HttpResponse applyWatermark(FormData form) {
        Model model = new Model();
        model.addAttribute("active", "watermark");
        try {
            String owner = form.field("owner");
            String assetId = form.field("assetId");
            String mode = form.field("mode", "BOTH");
            int opacity = form.intField("opacity", 25);

            if (owner == null || owner.isBlank()) {
                throw new IllegalArgumentException(
                        "Enter the property or operator name that owns this photograph.");
            }
            String asset = (assetId == null || assetId.isBlank()) ? "UNSPECIFIED" : assetId.trim();

            BufferedImage source = ImageUtil.read(form.file("photo"));
            BufferedImage result = source;

            boolean wantVisible = "VISIBLE".equals(mode) || "BOTH".equals(mode);
            boolean wantInvisible = "INVISIBLE".equals(mode) || "BOTH".equals(mode);

            if (wantVisible) {
                result = watermark.applyVisibleWatermark(result, owner.trim(), opacity / 100.0);
            }
            if (wantInvisible) {
                result = watermark.applyInvisibleWatermark(result, owner.trim(), asset);
            }

            byte[] png = ImageUtil.toPngBytes(result);
            String downloadName = ImageUtil.withPngExtension(
                    stripExtension(ImageUtil.sanitiseFileName(form.file("photo").getOriginalFilename()))
                            + "-watermarked",
                    "promotional-photo-watermarked");
            String token = results.put(png, downloadName, "image/png");

            model.addAttribute("original", ImageUtil.toDataUri(source));
            model.addAttribute("watermarked", ImageUtil.toDataUri(result));
            model.addAttribute("downloadToken", token);
            model.addAttribute("downloadName", downloadName);
            model.addAttribute("mode", mode);
            model.addAttribute("owner", owner.trim());
            model.addAttribute("assetId", asset);
            model.addAttribute("tiles", wantInvisible ? watermark.tileCountFor(source) : 0);
            model.addAttribute("psnr", formatPsnr(stego.computePsnr(source, result)));
            return HttpResponse.html(templates.render("watermark", model));

        } catch (IllegalArgumentException | SecurityException e) {
            model.addAttribute("error", e.getMessage());
            return HttpResponse.html(templates.render("watermark", model));
        }
    }

    /** GET /verify */
    public HttpResponse verifyForm() {
        Model model = new Model();
        model.addAttribute("active", "verify");
        return HttpResponse.html(templates.render("verify", model));
    }

    /** POST /verify */
    public HttpResponse verify(FormData form) {
        Model model = new Model();
        model.addAttribute("active", "verify");
        try {
            BufferedImage image = ImageUtil.read(form.file("photo"));
            WatermarkVerification verification = watermark.verifyInvisibleWatermark(image);
            model.addAttribute("verification", verification);
            model.addAttribute("preview", ImageUtil.toDataUri(image));
            model.addAttribute("scannedTiles", watermark.tileCountFor(image));
            return HttpResponse.html(templates.render("verify", model));
        } catch (IllegalArgumentException e) {
            model.addAttribute("error", e.getMessage());
            return HttpResponse.html(templates.render("verify", model));
        }
    }

    private static String formatPsnr(double psnr) {
        if (Double.isInfinite(psnr)) {
            return "identical";
        }
        if (Double.isNaN(psnr)) {
            return "n/a";
        }
        return String.format("%.2f dB", psnr);
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
