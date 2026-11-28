package com.birzeit.comp438.stego.service;

import com.birzeit.comp438.stego.dto.WatermarkVerification;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.HashMap;
import java.util.Map;

public class WatermarkService {

    private static final byte[] WM_MAGIC = {0x53, 0x47, 0x57, 0x4D};
    private static final byte WM_VERSION = 0x01;

    private static final int WM_BIT_PLANE = 1;

    private static final int TILE_SIZE = 128;

    private static final int HEADER_BYTES = 8;

    private static final int MAX_OWNER_BYTES = 120;

    private static final int MAX_ASSET_BYTES = 60;

    private static final int MIN_TS_BYTES = 20;
    private static final int MAX_TS_BYTES = 25;

    private static final String FIELD_SEP = "\u0000";

    private static final int PROBE_BYTES = 5;

    private static final DateTimeFormatter TS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");

    public BufferedImage applyVisibleWatermark(BufferedImage source, String owner, double opacity) {
        BufferedImage out = copyOf(source);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);

        int w = out.getWidth();
        int h = out.getHeight();
        float alpha = (float) Math.max(0.05, Math.min(1.0, opacity));

        int fontSize = Math.max(14, (int) (Math.min(w, h) * 0.055));
        Font font = new Font("SansSerif", Font.BOLD, fontSize);
        g.setFont(font);

        FontRenderContext frc = g.getFontRenderContext();
        Rectangle2D bounds = font.getStringBounds(owner, frc);
        int stepX = (int) bounds.getWidth() + fontSize * 3;
        int stepY = (int) bounds.getHeight() + fontSize * 4;

        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, alpha));
        AffineTransform original = g.getTransform();
        g.rotate(Math.toRadians(-30), w / 2.0, h / 2.0);

        for (int y = -h; y < h * 2; y += stepY) {
            for (int x = -w; x < w * 2; x += stepX) {
                g.setColor(new Color(0, 0, 0, 90));
                g.drawString(owner, x + 2, y + 2);
                g.setColor(Color.WHITE);
                g.drawString(owner, x, y);
            }
        }
        g.setTransform(original);

        int barFontSize = Math.max(11, (int) (Math.min(w, h) * 0.028));
        Font barFont = new Font("SansSerif", Font.PLAIN, barFontSize);
        g.setFont(barFont);
        String credit = "© " + owner + "  —  Licensed promotional image";
        Rectangle2D cb = barFont.getStringBounds(credit, g.getFontRenderContext());

        int pad = barFontSize / 2;
        int barW = (int) cb.getWidth() + pad * 2;
        int barH = (int) cb.getHeight() + pad;
        int barX = pad;
        int barY = h - barH - pad;

        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.min(1f, alpha + 0.35f)));
        g.setColor(new Color(11, 61, 46));
        g.fillRoundRect(barX, barY, barW, barH, barH / 3, barH / 3);
        g.setColor(Color.WHITE);
        g.drawString(credit, barX + pad, barY + barH - pad);

        g.dispose();
        return out;
    }

    public BufferedImage applyInvisibleWatermark(BufferedImage source, String owner, String assetId) {
        String issuedAt = ZonedDateTime.now().format(TS);
        byte[] record = buildRecord(owner, assetId, issuedAt);

        BufferedImage out = copyOf(source);
        int w = out.getWidth();
        int h = out.getHeight();

        int tilesX = Math.max(1, w / TILE_SIZE);
        int tilesY = Math.max(1, h / TILE_SIZE);
        int bitsPerTile = TILE_SIZE * TILE_SIZE;
        int neededBits = record.length * 8;

        if (neededBits > bitsPerTile) {
            throw new IllegalArgumentException(
                    "Watermark record is too large. Shorten the owner name or asset id.");
        }
        if (w < TILE_SIZE || h < TILE_SIZE) {
            throw new IllegalArgumentException(
                    "Image must be at least " + TILE_SIZE + "x" + TILE_SIZE
                            + " pixels to carry an invisible watermark.");
        }

        for (int ty = 0; ty < tilesY; ty++) {
            for (int tx = 0; tx < tilesX; tx++) {
                int originX = tx * TILE_SIZE;
                int originY = ty * TILE_SIZE;
                for (int i = 0; i < neededBits; i++) {
                    int bit = (record[i >> 3] >> (7 - (i & 7))) & 1;
                    int px = originX + (i % TILE_SIZE);
                    int py = originY + (i / TILE_SIZE);
                    int argb = out.getRGB(px, py);
                    int blue = argb & 0xFF;
                    blue = (blue & ~(1 << WM_BIT_PLANE)) | (bit << WM_BIT_PLANE);
                    out.setRGB(px, py, (argb & 0xFFFFFF00) | blue);
                }
            }
        }
        return out;
    }

    public WatermarkVerification verifyInvisibleWatermark(BufferedImage image) {
        int w = image.getWidth();
        int h = image.getHeight();
        if (w < TILE_SIZE || h < TILE_SIZE) {
            return WatermarkVerification.notFound(
                    "The image is smaller than one watermark tile (" + TILE_SIZE + "x" + TILE_SIZE
                            + " px), so no mark can be recovered.");
        }

        Alignment best = findBestAlignment(image);

        if (best == null) {
            return WatermarkVerification.notFound(
                    "No valid ownership watermark was recovered from this image. It was either "
                            + "never watermarked by this system, or it has been re-encoded (for "
                            + "example saved as JPEG) which destroys the invisible mark.");
        }

        String[] fields = best.fields();
        double confidence = best.confidence();

        String cropNote = best.cropped()
                ? " The tile grid was located at an offset of " + best.offsetX() + ","
                  + best.offsetY() + " px, so this copy has been cropped."
                : "";

        String verdict;
        if (confidence >= 90) {
            verdict = "Ownership watermark verified. The mark is intact across the whole image, "
                    + "so this file is an unmodified copy of the licensed original." + cropNote;
        } else if (confidence >= 25) {
            verdict = "Ownership watermark verified, but only " + String.format("%.0f%%", confidence)
                    + " of the image still carries an intact mark. The file has most likely been "
                    + "cropped, overlaid or partially edited after publication." + cropNote;
        } else {
            verdict = "A watermark was recovered from a small part of the image ("
                    + String.format("%.0f%%", confidence) + " of tiles). Ownership is indicated, "
                    + "but the file has been heavily altered." + cropNote;
        }

        return new WatermarkVerification(true, fields[0], fields[1], fields[2],
                confidence, true, verdict);
    }

    private byte[] buildRecord(String owner, String assetId, String issuedAt) {
        byte[] o = truncate(owner, MAX_OWNER_BYTES);
        byte[] a = truncate(assetId, MAX_ASSET_BYTES);
        byte[] t = issuedAt.getBytes(StandardCharsets.UTF_8);

        ByteArrayOutputStream record = new ByteArrayOutputStream();
        record.writeBytes(WM_MAGIC);
        record.write(WM_VERSION);
        record.write(o.length);
        record.write(a.length);
        record.write(t.length);
        record.writeBytes(o);
        record.writeBytes(a);
        record.writeBytes(t);

        return record.toByteArray();
    }

    private record Alignment(int offsetX, int offsetY, String[] fields,
                             int agreeing, int scanned) {

        double confidence() {
            return scanned == 0 ? 0 : (agreeing * 100.0) / scanned;
        }

        boolean cropped() {
            return offsetX != 0 || offsetY != 0;
        }
    }

    private Alignment findBestAlignment(BufferedImage image) {
        Alignment exact = scanAtOffset(image, 0, 0);
        if (exact != null) {
            return exact;
        }

        Alignment best = null;
        for (int oy = 0; oy < TILE_SIZE; oy++) {
            for (int ox = 0; ox < TILE_SIZE; ox++) {
                if (ox == 0 && oy == 0) {
                    continue;
                }
                if (!anyTileProbes(image, ox, oy)) {
                    continue;
                }
                Alignment candidate = scanAtOffset(image, ox, oy);
                if (candidate != null && (best == null || candidate.agreeing() > best.agreeing())) {
                    best = candidate;
                }
            }
        }
        return best;
    }

    private boolean anyTileProbes(BufferedImage image, int offsetX, int offsetY) {
        int tilesX = (image.getWidth() - offsetX) / TILE_SIZE;
        int tilesY = (image.getHeight() - offsetY) / TILE_SIZE;
        if (tilesX <= 0 || tilesY <= 0) {
            return false;
        }
        for (int ty = 0; ty < tilesY; ty++) {
            for (int tx = 0; tx < tilesX; tx++) {
                if (probeLooksLikeRecord(image,
                        offsetX + tx * TILE_SIZE, offsetY + ty * TILE_SIZE)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean probeLooksLikeRecord(BufferedImage image, int originX, int originY) {
        if (originX + TILE_SIZE > image.getWidth() || originY + TILE_SIZE > image.getHeight()) {
            return false;
        }
        try {
            byte[] head = readTileBytes(image, originX, originY, 0, PROBE_BYTES);
            for (int i = 0; i < WM_MAGIC.length; i++) {
                if (head[i] != WM_MAGIC[i]) {
                    return false;
                }
            }
            return head[WM_MAGIC.length] == WM_VERSION;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private Alignment scanAtOffset(BufferedImage image, int offsetX, int offsetY) {
        int tilesX = (image.getWidth() - offsetX) / TILE_SIZE;
        int tilesY = (image.getHeight() - offsetY) / TILE_SIZE;
        if (tilesX <= 0 || tilesY <= 0) {
            return null;
        }

        Map<String, Integer> votes = new HashMap<>();
        Map<String, String[]> decoded = new HashMap<>();
        int scanned = 0;

        for (int ty = 0; ty < tilesY; ty++) {
            for (int tx = 0; tx < tilesX; tx++) {
                scanned++;
                String[] fields = decodeTile(image,
                        offsetX + tx * TILE_SIZE, offsetY + ty * TILE_SIZE);
                if (fields != null) {
                    String key = String.join(FIELD_SEP, fields);
                    votes.merge(key, 1, Integer::sum);
                    decoded.put(key, fields);
                }
            }
        }
        if (votes.isEmpty()) {
            return null;
        }

        String bestKey = null;
        int bestVotes = 0;
        for (Map.Entry<String, Integer> e : votes.entrySet()) {
            if (e.getValue() > bestVotes) {
                bestVotes = e.getValue();
                bestKey = e.getKey();
            }
        }
        return new Alignment(offsetX, offsetY, decoded.get(bestKey), bestVotes, scanned);
    }

    private String[] decodeTile(BufferedImage image, int originX, int originY) {
        try {
            byte[] head = readTileBytes(image, originX, originY, 0, 8);
            ByteBuffer bb = ByteBuffer.wrap(head);
            byte[] magic = new byte[4];
            bb.get(magic);
            for (int i = 0; i < 4; i++) {
                if (magic[i] != WM_MAGIC[i]) {
                    return null;
                }
            }
            if (bb.get() != WM_VERSION) {
                return null;
            }
            int ownerLen = Byte.toUnsignedInt(bb.get());
            int assetLen = Byte.toUnsignedInt(bb.get());
            int tsLen = Byte.toUnsignedInt(bb.get());

            if (ownerLen == 0 || ownerLen > MAX_OWNER_BYTES
                    || assetLen == 0 || assetLen > MAX_ASSET_BYTES
                    || tsLen < MIN_TS_BYTES || tsLen > MAX_TS_BYTES) {
                return null;
            }

            int totalLen = HEADER_BYTES + ownerLen + assetLen + tsLen;
            if (totalLen * 8 > TILE_SIZE * TILE_SIZE) {
                return null;
            }

            byte[] all = readTileBytes(image, originX, originY, 0, totalLen);

            int p = HEADER_BYTES;
            String owner = decodeField(all, p, ownerLen);
            p += ownerLen;
            String assetId = decodeField(all, p, assetLen);
            p += assetLen;
            String issuedAt = decodeField(all, p, tsLen);

            if (owner == null || assetId == null || issuedAt == null
                    || !isWellFormedTimestamp(issuedAt)) {
                return null;
            }

            return new String[]{owner, assetId, issuedAt};
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String decodeField(byte[] data, int offset, int length) {
        CharsetDecoder decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        String value;
        try {
            value = decoder.decode(ByteBuffer.wrap(data, offset, length)).toString();
        } catch (CharacterCodingException e) {
            return null;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || !Character.isDefined(c)) {
                return null;
            }
        }
        return value.isBlank() ? null : value;
    }

    private static boolean isWellFormedTimestamp(String value) {
        try {
            TS.parse(value);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private byte[] readTileBytes(BufferedImage image, int originX, int originY,
                                 int byteOffset, int count) {
        byte[] out = new byte[count];
        int startBit = byteOffset * 8;
        for (int i = 0; i < count * 8; i++) {
            int idx = startBit + i;
            int px = originX + (idx % TILE_SIZE);
            int py = originY + (idx / TILE_SIZE);
            if (px >= image.getWidth() || py >= image.getHeight()) {
                throw new IllegalStateException("tile out of bounds");
            }
            int blue = image.getRGB(px, py) & 0xFF;
            int bit = (blue >> WM_BIT_PLANE) & 1;
            out[i >> 3] |= (byte) (bit << (7 - (i & 7)));
        }
        return out;
    }

    public int tileSize() {
        return TILE_SIZE;
    }

    public int tileCountFor(BufferedImage image) {
        return Math.max(1, image.getWidth() / TILE_SIZE) * Math.max(1, image.getHeight() / TILE_SIZE);
    }

    private static byte[] truncate(String value, int maxBytes) {
        String v = value == null ? "" : value.trim();
        byte[] bytes = v.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= maxBytes) {
            return bytes;
        }
        byte[] cut = new byte[maxBytes];
        System.arraycopy(bytes, 0, cut, 0, maxBytes);
        return cut;
    }

    private static BufferedImage copyOf(BufferedImage src) {
        BufferedImage copy = new BufferedImage(
                src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return copy;
    }
}
