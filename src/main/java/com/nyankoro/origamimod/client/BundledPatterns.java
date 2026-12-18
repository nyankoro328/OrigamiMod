package com.nyankoro.origamimod.client;

import com.google.gson.Gson;
import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.WorkInfo;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class BundledPatterns {
    private record Entry(String file, String title, String author, String link, List<String> links,
                         List<String> photos) {}
    record Pattern(String file, WorkInfo work, byte[] data, List<String> photos) {}
    static final List<Pattern> PATTERNS = load();
    private static InputStream open(String file) throws IOException {
        var stream = BundledPatterns.class.getResourceAsStream("/assets/origamimod/origami/" + file);
        if (stream == null) throw new IOException("Missing gallery resource: " + file);
        return stream;
    }

    private static List<Pattern> load() {
        var result = new ArrayList<Pattern>();
        try (var reader = new InputStreamReader(open("gallery.json"), StandardCharsets.UTF_8)) {
            for (var entry : new Gson().fromJson(reader, Entry[].class)) {
                if (entry == null || entry.file == null || !entry.file.matches("[a-z0-9_-]+[.]cp")) continue;
                var work = new WorkInfo(entry.title, entry.author, entry.link, entry.links);
                if (work.title().isBlank()) continue;
                try (var stream = open(entry.file)) {
                    var data = stream.readAllBytes();
                    if (result.stream().anyMatch(p -> Arrays.equals(p.data, data))) {
                        OrigamiMod.LOGGER.warn("Duplicate gallery pattern: {}", entry.file);
                        continue;
                    }
                    List<String> photos = entry.photos == null ? List.of() : entry.photos.stream()
                            .filter(p -> p != null && p.matches("[a-z0-9_-]{1,96}[.](png|jpe?g)"))
                            .distinct().limit(WorkArchive.MAX_PHOTOS).toList();
                    result.add(new Pattern(entry.file, work, data, photos));
                } catch (IOException ex) {
                    OrigamiMod.LOGGER.warn("Cannot load {}", entry.file, ex);
                }
            }
        } catch (IOException | RuntimeException ex) {
            OrigamiMod.LOGGER.warn("Cannot load origami gallery", ex);
        }
        return List.copyOf(result);
    }

    static WorkPhoto photo(String name) throws IOException {
        try (var in = open("photos/" + name)) {
            return WorkPhoto.load(in);
        }
    }

    // Only attach photos to the exact distributed CP, never to modified drawings.
    static java.util.Map<String, byte[]> photosFor(byte[] cp) {
        var images = new java.util.LinkedHashMap<String, byte[]>();
        for (var pattern : PATTERNS) {
            if (!Arrays.equals(cp, pattern.data)) continue;
            for (String name : pattern.photos) {
                try {
                    var photo = photo(name);
                    images.putIfAbsent(photo.path(), photo.png());
                } catch (IOException | RuntimeException ex) {
                    OrigamiMod.LOGGER.warn("Cannot load bundled photo {}", name, ex);
                }
            }
            break;
        }
        return images;
    }

    // ローカルに保存した同一CPも対象。編集後の別作品には作者を自動設定しない。
    static WorkInfo identify(byte[] data) {
        for (var pattern : PATTERNS) {
            if (Arrays.equals(pattern.data, data)) return pattern.work;
        }
        return WorkInfo.EMPTY;
    }
}
