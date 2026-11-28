package com.birzeit.comp438.stego.util;

import com.birzeit.comp438.stego.http.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;

public final class ImageUtil {

    private static final Set<String> ACCEPTED_EXTENSIONS = Set.of("png", "bmp", "gif", "jpg", "jpeg");

    private ImageUtil() {
    }

    public static BufferedImage read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please choose an image file.");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        String ext = extensionOf(name);
        if (!ACCEPTED_EXTENSIONS.contains(ext)) {
            throw new IllegalArgumentException(
                    "Unsupported image type '" + ext + "'. Use PNG or BMP (recommended), or JPG.");
        }
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(file.getBytes()));
            if (image == null) {
                throw new IllegalArgumentException(
                        "That file could not be read as an image. It may be corrupted.");
            }
            return image;
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read the image: " + e.getMessage(), e);
        }
    }

    public static byte[] toPngBytes(BufferedImage image) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not encode the image as PNG", e);
        }
    }

    public static String toDataUri(BufferedImage image) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(toPngBytes(image));
    }

    public static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String withPngExtension(String fileName, String fallback) {
        String base = (fileName == null || fileName.isBlank()) ? fallback : fileName;
        int dot = base.lastIndexOf('.');
        if (dot > 0) {
            base = base.substring(0, dot);
        }
        return base + ".png";
    }

    public static String sanitiseFileName(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "secret.bin";
        }
        String name = fileName.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\r\\n\"]", "_").trim();
        return name.isEmpty() ? "secret.bin" : name;
    }
}
