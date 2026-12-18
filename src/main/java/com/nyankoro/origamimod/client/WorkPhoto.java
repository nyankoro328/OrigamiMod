package com.nyankoro.origamimod.client;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

record WorkPhoto(String path, byte[] png) {
    private static final int INPUT_LIMIT = 20 << 20;
    private static final int SIDE = 1024;

    static WorkPhoto load(Path file) throws IOException {
        if (!Files.isRegularFile(file) || Files.size(file) > INPUT_LIMIT) throw new IOException("Invalid photo size");
        try (var in = Files.newInputStream(file)) {
            return load(in);
        }
    }

    static WorkPhoto load(InputStream in) throws IOException {
        byte[] data = in.readNBytes(INPUT_LIMIT + 1);
        if (data.length > INPUT_LIMIT) throw new IOException("Photo too large");
        return convert(data);
    }

    // Decode only bounded PNG/JPEG inputs. Re-encoding also strips camera metadata.
    static WorkPhoto convert(byte[] data) throws IOException {
        return convert(data, SIDE);
    }

    static WorkPhoto convert(byte[] data, int side) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Unknown image format");
            var reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!format.equalsIgnoreCase("png") && !format.equalsIgnoreCase("jpeg"))
                    throw new IOException("Expected PNG or JPEG");
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || Math.max(w, h) > 16384 || (long) w * h > 50_000_000)
                    throw new IOException("Invalid dimensions");
                int sample = Math.max(1, Math.max(w, h) / side);
                var params = reader.getDefaultReadParam();
                params.setSourceSubsampling(sample, sample, 0, 0);
                var source = reader.read(0, params);
                double scale = Math.min(1, (double) side / Math.max(w, h));
                var image = new BufferedImage(Math.max(1, (int) Math.round(w * scale)),
                        Math.max(1, (int) Math.round(h * scale)), BufferedImage.TYPE_INT_ARGB);
                var g = image.createGraphics();
                try {
                    g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                    g.drawImage(source, 0, 0, image.getWidth(), image.getHeight(), null);
                } finally {
                    g.dispose();
                }
                var out = new ByteArrayOutputStream();
                if (!ImageIO.write(image, "png", out) || out.size() > WorkArchive.MAX_IMAGE)
                    throw new IOException("Photo exceeds archive limit");
                byte[] png = out.toByteArray();
                var hash = MessageDigest.getInstance("SHA-256").digest(png);
                return new WorkPhoto("photos/" + HexFormat.of().formatHex(hash) + ".png", png);
            } catch (NoSuchAlgorithmException e) {
                throw new AssertionError(e);
            } finally {
                reader.dispose();
            }
        }
    }
}
