package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.ProjectorEntity.Projection;
import com.nyankoro.origamimod.origami.OrigamiVisualAssetId;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

record ProjectionImage(Projection projection, OrigamiPngExporter.ExportResult images) {
    static ProjectionImage load(WorkArchive archive, int mode) throws IOException {
        var work = archive.work();
        boolean back = mode == 1 && archive.settings().back();
        int angle = mode == 1 ? archive.settings().angle() : 0;
        OrigamiPngExporter.ExportResult images;
        if (mode == 0) {
            images = OrigamiPngExporter.exportPattern(archive.cp());
        } else if (mode == 1) {
            images = new OrigamiPngExporter.ExportResult(work.visualAssetId(),
                    archive.image("folded/front.png"), archive.image("folded/back.png"));
        } else {
            // Even incompressible RGBA stays below the 1 MiB per-side transport limit.
            byte[] png = WorkPhoto.convert(archive.image(work.photos().get(mode - 2)), 480).png();
            var image = ImageIO.read(new ByteArrayInputStream(png));
            int w = image.getWidth(), h = image.getHeight();
            int[] pixels = image.getRGB(0, 0, w, h, null, 0, w);
            String id = OrigamiVisualAssetId.calculate(w, h, pixels, pixels);
            images = new OrigamiPngExporter.ExportResult(id, png, png);
        }
        var projection = new Projection(work.id(), images.visualAssetId(), mode,
                back ? Math.floorMod(-angle, 360) : angle, back);
        return new ProjectionImage(projection, images);
    }
}
