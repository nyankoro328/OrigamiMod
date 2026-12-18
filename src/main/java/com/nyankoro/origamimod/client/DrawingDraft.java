package com.nyankoro.origamimod.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.UUID;

final class DrawingDraft {
    private Path file;
    private byte[] previous;
    private int revision = 1;

    void update(Path folder, DrawingDocument document, byte[] saved) throws IOException {
        if (revision == document.revision()) return;
        byte[] data = document.toCp();
        if (Arrays.equals(data, saved)) {
            clear();
        } else if (!Arrays.equals(data, previous)) {
            Files.createDirectories(folder);
            Path temp = Files.createTempFile(folder, "drawing-", ".tmp");
            try {
                Files.write(temp, data);
                Path next = folder.resolve("autosave-" + UUID.randomUUID().toString().substring(0,12) + ".cp");
                Files.move(temp, next);
                clear();
                file = next;
                previous = data;
            } finally {
                Files.deleteIfExists(temp);
            }
        }
        revision = document.revision();
    }

    void saved(String name) {
        if (file != null && LocalPatterns.name(file).equalsIgnoreCase(name)) {
            file = null;
            previous = null;
        } else {
            clear();
        }
    }

    void clear() {
        if (file == null) return;
        try {
            if (Files.exists(file) && Arrays.equals(previous, LocalPatterns.read(file))) Files.delete(file);
        } catch (IOException e) {
            System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING, "Cannot remove draft", e);
        }
        file = null;
        previous = null;
    }
}
