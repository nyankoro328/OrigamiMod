package com.nyankoro.origamimod.client;

import com.google.gson.Gson;
import com.nyankoro.origamimod.origami.WorkInfo;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import javax.imageio.ImageIO;

// One local edition. Settings and the archive have independent format versions.
record WorkArchive(Manifest work, FinishedPattern settings, Path file) {
    private static final Gson JSON = new Gson();
    static final int MAX_IMAGE = 4 << 20;
    static final int MAX_PHOTOS = 8;
    private static final int MAX_CP = 16 << 20;
    private static final int MAX_INFO = 2 << 20;
    private static final List<String> IMAGES = List.of("folded/front.png", "folded/back.png", "thumbnail.png");

    record Manifest(int version, UUID id, WorkInfo credits, String description,
                    String visualAssetId, List<String> photos) {
        Manifest {
            if (version != 1 || id == null || credits == null || description.length() > 4096
                    || !visualAssetId.matches("[0-9a-f]{64}") || photos.size() > MAX_PHOTOS
                    || photos.stream().anyMatch(p -> !p.matches("photos/[a-zA-Z0-9_-]{1,64}[.]png"))
                    || new HashSet<>(photos).size() != photos.size())
                throw new IllegalArgumentException("Invalid work manifest");
            photos = List.copyOf(photos);
        }
    }

    WorkInfo credits(byte[] cp) {
        var bundled = BundledPatterns.identify(cp);
        if (!bundled.title().isEmpty()) return bundled;
        return work == null ? WorkInfo.EMPTY : work.credits();
    }

    static WorkArchive open(Path file) throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            var settings = Objects.requireNonNull(JSON.fromJson(new String(read(zip,"settings.json",MAX_INFO),
                    StandardCharsets.UTF_8), FinishedPattern.class));
            // Older files have only settings.json and pattern.cp. Opening never rewrites them.
            Manifest work = zip.getEntry("work.json") == null ? null :
                    Objects.requireNonNull(JSON.fromJson(new String(read(zip,"work.json",65536),
                            StandardCharsets.UTF_8), Manifest.class));
            return new WorkArchive(work, settings, file);
        } catch (RuntimeException e) {
            throw new IOException("Invalid work archive", e);
        }
    }

    byte[] cp() throws IOException {
        try (var zip = new ZipFile(file.toFile())) {
            return read(zip, "pattern.cp", MAX_CP);
        }
    }

    byte[] image(String path) throws IOException {
        if (work == null || !(IMAGES.contains(path) || work.photos().contains(path)))
            throw new IOException("Unknown image");
        try (var zip = new ZipFile(file.toFile())) {
            return read(zip, path, MAX_IMAGE);
        }
    }

    static Path save(Path folder, FinishedPattern settings, byte[] cp, OrigamiPngExporter.ExportResult images,
                     WorkArchive source) throws IOException {
        var original = source == null ? null : source.work();
        var credits = BundledPatterns.identify(cp);
        if (credits.title().isEmpty()) {
            var previous = original == null ? WorkInfo.EMPTY : original.credits();
            credits = new WorkInfo(settings.name(), previous.author(), previous.links());
        }
        Map<String, byte[]> photos = original == null ? BundledPatterns.photosFor(cp) : Map.of();
        var manifest = new Manifest(1, UUID.randomUUID(), credits,
                original == null ? "" : original.description(), images.visualAssetId(),
                original == null ? List.copyOf(photos.keySet()) : original.photos());
        var file = folder.resolve(manifest.id() + ".origami");
        new WorkArchive(manifest, settings, file).write(cp, images, source, false, photos);
        return file;
    }

    void rename(String name) throws IOException {
        if (settings.name().equals(name)) return;
        var updated = settings.withName(name);
        var data = cp();
        var manifest = work;
        if (work != null && BundledPatterns.identify(data).title().isEmpty()) {
            var credits = new WorkInfo(name,work.credits().author(),work.credits().links());
            manifest = new Manifest(1,work.id(),credits,work.description(),work.visualAssetId(),work.photos());
        }
        new WorkArchive(manifest,updated,file).write(data,null,this,true,Map.of());
    }

    void savePhotos(List<String> paths, Map<String, byte[]> additions) throws IOException {
        if (work == null || !FinishedPattern.isFile(file) || !work.equals(open(file).work()))
            throw new IOException("Work changed or missing");
        var updated = new Manifest(1, work.id(), work.credits(), work.description(), work.visualAssetId(), paths);
        new WorkArchive(updated, settings, file).write(cp(), null, this, true, additions);
    }

    private void write(byte[] cp, OrigamiPngExporter.ExportResult images, WorkArchive source,
                       boolean replace, Map<String, byte[]> additions) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = Files.createTempFile(file.getParent(),"save-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(tmp))) {
                put(zip,"settings.json",JSON.toJson(settings).getBytes(StandardCharsets.UTF_8),MAX_INFO);
                put(zip,"pattern.cp",cp,MAX_CP);
                if (work != null) {
                    put(zip,"work.json",JSON.toJson(work).getBytes(StandardCharsets.UTF_8),65536);
                    if (images == null) {
                        for (String key : IMAGES) put(zip,key,source.image(key),MAX_IMAGE);
                    } else {
                        put(zip,IMAGES.get(0),images.frontPng(),MAX_IMAGE);
                        put(zip,IMAGES.get(1),images.backPng(),MAX_IMAGE);
                        put(zip,IMAGES.get(2),thumbnail(),MAX_IMAGE);
                    }
                    for (String key : work.photos()) {
                        byte[] added = additions.get(key);
                        put(zip, key, added == null ? source.image(key) : added, MAX_IMAGE);
                    }
                }
            }
            if (replace) {
                Files.setLastModifiedTime(tmp,Files.getLastModifiedTime(file));
                Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } else Files.move(tmp,file);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    private byte[] thumbnail() throws IOException {
        var image = new BufferedImage(FinishedPattern.SIZE,FinishedPattern.SIZE,BufferedImage.TYPE_INT_ARGB);
        for (var span : settings.thumbnail())
            for (int x = span.xStart(); x <= span.xEnd(); x++) image.setRGB(x,span.y(),span.color());
        var out = new ByteArrayOutputStream();
        if (!ImageIO.write(image,"PNG",out)) throw new IOException("Missing PNG encoder");
        return out.toByteArray();
    }

    private static void put(ZipOutputStream zip, String key, byte[] bytes, int limit) throws IOException {
        if (bytes.length == 0 || bytes.length > limit) throw new IOException("Invalid size: " + key);
        zip.putNextEntry(new ZipEntry(key));
        zip.write(bytes);
        zip.closeEntry();
    }

    private static byte[] read(ZipFile zip, String key, int limit) throws IOException {
        var entry = zip.getEntry(key);
        if (entry == null || entry.getSize() <= 0 || entry.getSize() > limit) throw new IOException(key);
        try (var in = zip.getInputStream(entry)) {
            byte[] bytes = in.readNBytes((int)entry.getSize());
            var crc = new CRC32();
            crc.update(bytes);
            if (bytes.length != entry.getSize() || crc.getValue() != entry.getCrc()) throw new IOException(key);
            return bytes;
        }
    }
}
