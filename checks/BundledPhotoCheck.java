package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;

// Run with an empty temporary resource directory first on the classpath and pass it as args[0].
public class BundledPhotoCheck {
    public static void main(String[] args) throws Exception {
        if (!BundledPhotoCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        var root = Path.of(args[0]).resolve("assets/origamimod/origami");
        Files.createDirectories(root.resolve("photos"));
        var cp = Files.readAllBytes(Path.of("checks/fixtures/birdbase.cp"));
        Files.write(root.resolve("example.cp"), cp, StandardOpenOption.CREATE_NEW);
        Files.writeString(root.resolve("gallery.json"), """
                [{"file":"example.cp","title":"Example",
                  "photos":["front.png","../skip.png","side.jpg","front.png"]}]
                """, StandardOpenOption.CREATE_NEW);
        ImageIO.write(new BufferedImage(40,20,BufferedImage.TYPE_INT_ARGB), "png", root.resolve("photos/front.png").toFile());
        ImageIO.write(new BufferedImage(20,40,BufferedImage.TYPE_INT_RGB), "jpg", root.resolve("photos/side.jpg").toFile());
        var pattern = BundledPatterns.PATTERNS.getFirst();
        assert pattern.photos().equals(List.of("front.png","side.jpg"));
        var settings = new FinishedPattern(2, "Example", new int[0], OrigamiAppearance.DEFAULT,
                OrigamiUseType.WALL, EquipmentLayout.DEFAULT, false, 0, 1, List.of());
        var images = OrigamiPngExporter.exportPattern(cp);
        var work = WorkArchive.open(WorkArchive.save(root, settings, cp, images, null));
        var front = BundledPatterns.photo("front.png");
        assert work.work().photos().equals(List.of(front.path(), BundledPatterns.photo("side.jpg").path()));
        assert Arrays.equals(work.image(front.path()), front.png());
        assert ProjectionImage.load(work, 3).projection().valid();
        work.savePhotos(List.of(), Map.of());
        var copy = WorkArchive.open(WorkArchive.save(root, settings, cp, images, WorkArchive.open(work.file())));
        assert copy.work().photos().isEmpty();
        assert BundledPatterns.photosFor(Arrays.copyOf(cp, cp.length + 1)).isEmpty();
        System.out.println("Bundled photo order, path filtering, import, projection and deletion OK");
    }
}
