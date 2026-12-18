package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public class PhotoCheck {
    public static void main(String[] args) throws Exception {
        if (!PhotoCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        var folder = Files.createTempDirectory(Path.of("build/tmp"), "photo-test-");
        var cp = Files.readAllBytes(Path.of("checks/fixtures/birdbase.cp"));
        var settings = new FinishedPattern(2, "Test", new int[0], OrigamiAppearance.DEFAULT,
                OrigamiUseType.WALL, EquipmentLayout.DEFAULT, false, 0, 1, List.of());
        var images = OrigamiPngExporter.exportPattern(cp);
        var file = WorkArchive.save(folder, settings, cp, images, null);
        var original = WorkArchive.open(file);
        assert original.settings().sameSettings(settings);
        assert !original.settings().sameSettings(settings.withName("Another"));
        assert !original.settings().sameSettings(new FinishedPattern(2, "Test", new int[]{1},
                OrigamiAppearance.DEFAULT, OrigamiUseType.WALL, EquipmentLayout.DEFAULT, false, 0, 1, List.of()));
        var input = folder.resolve("sample.png");
        var image = new BufferedImage(2048, 1024, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0x80FFFFFF);
        ImageIO.write(image, "PNG", input.toFile());
        var a = WorkPhoto.load(input);
        assert a.path().equals(WorkPhoto.load(input).path());
        var scaled = ImageIO.read(new ByteArrayInputStream(a.png()));
        assert scaled.getWidth() == 1024 && scaled.getHeight() == 512;
        assert scaled.getRGB(0, 0) >>> 24 == 128 && scaled.getRGB(20, 20) == 0;
        var jpeg = folder.resolve("sample.jpg");
        ImageIO.write(new BufferedImage(80, 120, BufferedImage.TYPE_INT_RGB), "JPEG", jpeg.toFile());
        var b = WorkPhoto.load(jpeg);
        original.savePhotos(List.of(a.path(), b.path()), Map.of(a.path(), a.png(), b.path(), b.png()));
        FinishedPattern.rename(file, "Renamed");
        var saved = WorkArchive.open(file);
        assert saved.work().id().equals(original.work().id());
        assert Arrays.equals(saved.cp(), cp) && Arrays.equals(saved.image("folded/front.png"), images.frontPng());
        assert saved.work().photos().equals(List.of(a.path(), b.path()));
        assert Arrays.equals(saved.image(a.path()), a.png()) && Arrays.equals(saved.image(b.path()), b.png());
        var pattern = ProjectionImage.load(saved, 0);
        assert pattern.projection().asset().equals(images.visualAssetId());
        var turned = new FinishedPattern(2, "Back", new int[0], OrigamiAppearance.DEFAULT,
                OrigamiUseType.WALL, EquipmentLayout.DEFAULT, true, 37, 1, List.of());
        var folded = ProjectionImage.load(new WorkArchive(saved.work(), turned, file), 1);
        assert !turned.withName(saved.settings().name()).sameSettings(saved.settings());
        assert folded.projection().back() && folded.projection().angle() == 323;
        var photo = ProjectionImage.load(saved, 2);
        var preview = ImageIO.read(new ByteArrayInputStream(photo.images().frontPng()));
        assert preview.getWidth() == 480 && preview.getHeight() == 240;
        assert photo.projection().valid() && photo.projection().work().equals(original.work().id());
        assert photo.projection().equals(ProjectionImage.load(saved, 2).projection());
        assert !photo.projection().asset().equals(ProjectionImage.load(saved, 3).projection().asset());
        System.out.println("Projection modes, back rotation, aspect ratio and deduplication OK");
        try {
            saved.savePhotos(List.of(a.path(), "photos/missing.png"), Map.of());
            throw new AssertionError("Missing photo was accepted");
        } catch (IOException expected) {
            assert WorkArchive.open(file).work().equals(saved.work());
        }
        saved.savePhotos(List.of(b.path()), Map.of());
        assert WorkArchive.open(file).work().photos().equals(List.of(b.path()));
        try {
            WorkPhoto.load(file);
            throw new AssertionError("Invalid input was accepted");
        } catch (IOException expected) {
            System.out.println("Photo conversion, transparency, archive updates and rollback OK");
        }
    }
}
