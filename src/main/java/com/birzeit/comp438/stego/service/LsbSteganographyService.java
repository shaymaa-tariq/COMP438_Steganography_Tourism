package com.birzeit.comp438.stego.service;

import com.birzeit.comp438.stego.dto.CapacityReport;
import com.birzeit.comp438.stego.dto.ExtractionResult;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public class LsbSteganographyService {

    private static final byte[] MAGIC = {0x53, 0x47, 0x52, 0x44};
    private static final byte VERSION = 0x01;
    private static final int FLAG_IS_FILE = 0x01;

    private static final int FIXED_HEADER_BYTES = 4 + 1 + 1 + 2 + 4;

    private static final int CHANNELS_PER_PIXEL = 3;

    public CapacityReport analyseCapacity(BufferedImage image, int payloadBytes, int fileNameLen) {
        long slots = (long) image.getWidth() * image.getHeight() * CHANNELS_PER_PIXEL;
        long capacityBytes = slots / 8;

        long overhead = FIXED_HEADER_BYTES + fileNameLen;
        long usableBytes = Math.max(0, capacityBytes - overhead);
        long requiredBytes = payloadBytes < 0 ? -1 : payloadBytes + overhead;
        double usage = payloadBytes < 0 ? -1 : Math.min(100.0, (requiredBytes * 100.0) / capacityBytes);

        return new CapacityReport(image.getWidth(), image.getHeight(),
                capacityBytes, usableBytes, requiredBytes, usage);
    }

    public BufferedImage embed(BufferedImage cover, byte[] payload, String fileName,
                               boolean isFile) {
        byte[] container = buildContainer(payload, fileName, isFile);

        long slots = (long) cover.getWidth() * cover.getHeight() * CHANNELS_PER_PIXEL;
        long neededBits = (long) container.length * 8;
        if (neededBits > slots) {
            throw new IllegalArgumentException(String.format(
                    "Payload too large for this cover photo. It needs %,d bytes of capacity but the "
                            + "image only provides %,d bytes. Use a larger photo or a smaller file.",
                    container.length, slots / 8));
        }

        BufferedImage stego = toArgb(cover);

        int width = stego.getWidth();
        for (int bitIndex = 0; bitIndex < neededBits; bitIndex++) {
            int bit = (container[bitIndex >> 3] >> (7 - (bitIndex & 7))) & 1;

            int pixelIndex = bitIndex / CHANNELS_PER_PIXEL;
            int channel = bitIndex % CHANNELS_PER_PIXEL;
            int x = pixelIndex % width;
            int y = pixelIndex / width;

            int argb = setChannelLsb(stego.getRGB(x, y), channel, bit);
            stego.setRGB(x, y, argb);
        }
        return stego;
    }

    public ExtractionResult extract(BufferedImage stegoImage) {
        Container container = readContainer(stegoImage);
        return new ExtractionResult(container.payload(), container.fileName(), container.isFile());
    }

    private record Container(byte[] payload, String fileName, boolean isFile) {
    }

    private Container readContainer(BufferedImage stegoImage) {
        BufferedImage image = toArgb(stegoImage);
        long slots = (long) image.getWidth() * image.getHeight() * CHANNELS_PER_PIXEL;
        if (slots < (long) FIXED_HEADER_BYTES * 8) {
            throw new SecurityException("This image is far too small to contain a hidden payload.");
        }

        byte[] fixed = readBytes(image, 0, FIXED_HEADER_BYTES);
        ByteBuffer bb = ByteBuffer.wrap(fixed);

        byte[] magic = new byte[4];
        bb.get(magic);
        if (magic[0] != MAGIC[0] || magic[1] != MAGIC[1]
                || magic[2] != MAGIC[2] || magic[3] != MAGIC[3]) {
            throw new SecurityException(
                    "No hidden message found in this photo. Either it carries nothing, or it "
                            + "was not produced by SafarGuard.");
        }
        byte version = bb.get();
        if (version != VERSION) {
            throw new SecurityException("Unsupported container version: " + version);
        }
        byte flags = bb.get();
        int nameLen = Short.toUnsignedInt(bb.getShort());
        int dataLen = bb.getInt();

        long totalBytes = (long) FIXED_HEADER_BYTES + nameLen + dataLen;
        if (dataLen < 0 || totalBytes * 8 > slots) {
            throw new SecurityException(
                    "The hidden header is corrupted; the image was probably re-saved, resized "
                            + "or converted to JPEG after embedding.");
        }

        byte[] rest = readBytes(image, FIXED_HEADER_BYTES, nameLen + dataLen);
        String fileName = new String(rest, 0, nameLen, StandardCharsets.UTF_8);
        byte[] payload = new byte[dataLen];
        System.arraycopy(rest, nameLen, payload, 0, dataLen);

        return new Container(payload, fileName, (flags & FLAG_IS_FILE) != 0);
    }

    public double computePsnr(BufferedImage cover, BufferedImage stego) {
        if (cover.getWidth() != stego.getWidth() || cover.getHeight() != stego.getHeight()) {
            return Double.NaN;
        }
        double squaredErrorSum = 0;
        long samples = 0;
        for (int y = 0; y < cover.getHeight(); y++) {
            for (int x = 0; x < cover.getWidth(); x++) {
                int a = cover.getRGB(x, y);
                int b = stego.getRGB(x, y);
                for (int shift = 16; shift >= 0; shift -= 8) {
                    int d = ((a >> shift) & 0xFF) - ((b >> shift) & 0xFF);
                    squaredErrorSum += (double) d * d;
                    samples++;
                }
            }
        }
        if (squaredErrorSum == 0) {
            return Double.POSITIVE_INFINITY;
        }
        double mse = squaredErrorSum / samples;
        return 10.0 * Math.log10((255.0 * 255.0) / mse);
    }

    public double computeChangedChannelRatio(BufferedImage cover, BufferedImage stego) {
        if (cover.getWidth() != stego.getWidth() || cover.getHeight() != stego.getHeight()) {
            return Double.NaN;
        }
        long changed = 0;
        long total = 0;
        for (int y = 0; y < cover.getHeight(); y++) {
            for (int x = 0; x < cover.getWidth(); x++) {
                int a = cover.getRGB(x, y);
                int b = stego.getRGB(x, y);
                for (int shift = 16; shift >= 0; shift -= 8) {
                    if (((a >> shift) & 0xFF) != ((b >> shift) & 0xFF)) {
                        changed++;
                    }
                    total++;
                }
            }
        }
        return total == 0 ? 0 : (changed * 100.0) / total;
    }

    private byte[] buildContainer(byte[] payload, String fileName, boolean isFile) {
        byte[] nameBytes = fileName == null ? new byte[0] : fileName.getBytes(StandardCharsets.UTF_8);
        if (nameBytes.length > 0xFFFF) {
            throw new IllegalArgumentException("File name is too long to store.");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes(MAGIC);
        out.write(VERSION);
        out.write(isFile ? FLAG_IS_FILE : 0);
        out.write((nameBytes.length >> 8) & 0xFF);
        out.write(nameBytes.length & 0xFF);
        out.write((payload.length >> 24) & 0xFF);
        out.write((payload.length >> 16) & 0xFF);
        out.write((payload.length >> 8) & 0xFF);
        out.write(payload.length & 0xFF);
        out.writeBytes(nameBytes);
        out.writeBytes(payload);
        return out.toByteArray();
    }

    private byte[] readBytes(BufferedImage image, int byteOffset, int count) {
        byte[] out = new byte[count];
        int width = image.getWidth();
        int startBit = byteOffset * 8;
        for (int i = 0; i < count * 8; i++) {
            int slot = startBit + i;
            int pixelIndex = slot / CHANNELS_PER_PIXEL;
            int channel = slot % CHANNELS_PER_PIXEL;
            int argb = image.getRGB(pixelIndex % width, pixelIndex / width);
            out[i >> 3] |= (byte) (getChannelLsb(argb, channel) << (7 - (i & 7)));
        }
        return out;
    }

    private static int setChannelLsb(int argb, int channel, int bit) {
        int shift = 16 - (channel * 8);
        return (argb & ~(1 << shift)) | (bit << shift);
    }

    private static int getChannelLsb(int argb, int channel) {
        int shift = 16 - (channel * 8);
        return (argb >> shift) & 1;
    }

    private static BufferedImage toArgb(BufferedImage src) {
        BufferedImage copy = new BufferedImage(
                src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = copy.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return copy;
    }
}
