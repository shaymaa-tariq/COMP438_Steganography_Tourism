package com.birzeit.comp438.stego.controller;

import com.birzeit.comp438.stego.dto.CapacityReport;
import com.birzeit.comp438.stego.dto.EmbedOutcome;
import com.birzeit.comp438.stego.dto.ExtractionResult;
import com.birzeit.comp438.stego.http.FormData;
import com.birzeit.comp438.stego.http.HttpResponse;
import com.birzeit.comp438.stego.http.Model;
import com.birzeit.comp438.stego.http.MultipartFile;
import com.birzeit.comp438.stego.service.LsbSteganographyService;
import com.birzeit.comp438.stego.service.ResultStore;
import com.birzeit.comp438.stego.template.TemplateEngine;
import com.birzeit.comp438.stego.util.ImageUtil;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;


public class StegoController {

    private final LsbSteganographyService stego;
    private final ResultStore results;
    private final TemplateEngine templates;

    public StegoController(LsbSteganographyService stego, ResultStore results,
                           TemplateEngine templates) {
        this.stego = stego;
        this.results = results;
        this.templates = templates;
    }

    /** GET /hide */
    public HttpResponse hideForm() {
        Model model = new Model();
        model.addAttribute("active", "hide");
        return HttpResponse.html(templates.render("hide", model));
    }

    /** POST /hide */
    public HttpResponse hide(FormData form) {
        Model model = new Model();
        model.addAttribute("active", "hide");
        try {
            MultipartFile cover = form.file("cover");
            String secretText = form.field("secretText");
            MultipartFile secretFile = form.file("secretFile");

            BufferedImage coverImage = ImageUtil.read(cover);

            byte[] payload;
            String fileName;
            boolean isFile;

            if (secretFile != null && !secretFile.isEmpty()) {
                payload = secretFile.getBytes();
                fileName = ImageUtil.sanitiseFileName(secretFile.getOriginalFilename());
                isFile = true;
            } else if (secretText != null && !secretText.isBlank()) {
                payload = secretText.getBytes(StandardCharsets.UTF_8);
                fileName = "";
                isFile = false;
            } else {
                throw new IllegalArgumentException(
                        "Nothing to hide: type a confidential note or attach a file.");
            }

            CapacityReport capacity = stego.analyseCapacity(coverImage, payload.length, fileName.length());
            if (!capacity.fits()) {
                throw new IllegalArgumentException(String.format(
                        "This secret needs %s but the chosen photo only holds %s. "
                                + "Pick a larger photo or a smaller file.",
                        capacity.requiredHuman(), CapacityReport.humanBytes(capacity.rawCapacityBytes())));
            }

            BufferedImage stegoImage = stego.embed(coverImage, payload, fileName, isFile);

            double psnr = stego.computePsnr(coverImage, stegoImage);
            double changed = stego.computeChangedChannelRatio(coverImage, stegoImage);

            byte[] png = ImageUtil.toPngBytes(stegoImage);
            String baseName = ImageUtil.sanitiseFileName(cover.getOriginalFilename());
            String downloadName = ImageUtil.withPngExtension(
                    stripExtension(baseName) + "-stego", "destination-photo-stego");
            String token = results.put(png, downloadName, "image/png");

            EmbedOutcome outcome = new EmbedOutcome(
                    ImageUtil.toDataUri(stegoImage),
                    ImageUtil.toDataUri(coverImage),
                    downloadName,
                    payload.length,
                    capacity,
                    psnr,
                    changed);

            model.addAttribute("outcome", outcome);
            model.addAttribute("downloadToken", token);
            model.addAttribute("secretKind", isFile ? "file (" + fileName + ")" : "text note");
            return HttpResponse.html(templates.render("hide", model));

        } catch (IllegalArgumentException | SecurityException e) {
            model.addAttribute("error", e.getMessage());
            return HttpResponse.html(templates.render("hide", model));
        } catch (OutOfMemoryError e) {
            model.addAttribute("error",
                    "That image is too large for the server to process. Try one under 20 megapixels.");
            return HttpResponse.html(templates.render("hide", model));
        }
    }

    /** GET /reveal */
    public HttpResponse revealForm() {
        Model model = new Model();
        model.addAttribute("active", "reveal");
        return HttpResponse.html(templates.render("reveal", model));
    }

    /** POST /reveal */
    public HttpResponse reveal(FormData form) {
        Model model = new Model();
        model.addAttribute("active", "reveal");
        try {
            BufferedImage image = ImageUtil.read(form.file("stego"));
            ExtractionResult result = stego.extract(image);

            model.addAttribute("found", true);
            model.addAttribute("isFile", result.isFile());
            model.addAttribute("payloadSize", CapacityReport.humanBytes(result.size()));
            model.addAttribute("preview", ImageUtil.toDataUri(image));

            if (result.isFile()) {
                String name = ImageUtil.sanitiseFileName(result.fileName());
                String token = results.put(result.payload(), name, "application/octet-stream");
                model.addAttribute("secretFileName", name);
                model.addAttribute("downloadToken", token);
            } else {
                model.addAttribute("secretText", result.asText());
            }
            return HttpResponse.html(templates.render("reveal", model));

        } catch (IllegalArgumentException | SecurityException e) {
            model.addAttribute("error", e.getMessage());
            return HttpResponse.html(templates.render("reveal", model));
        }
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }
}
