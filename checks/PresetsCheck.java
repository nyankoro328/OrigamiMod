package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.*;
import com.nyankoro.origamimod.network.CreateOrigamiItemPayload;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.core.RegistryAccess;
import io.netty.buffer.Unpooled;
import java.nio.file.*;
import java.util.*;

public class PresetsCheck {
    public static void main(String[] args) throws Exception {
        if (!PresetsCheck.class.desiredAssertionStatus()) throw new IllegalStateException("Use -ea");
        var folder = Files.createTempDirectory(Path.of("build/tmp"), "finished-");
        var gallery = BundledPatterns.PATTERNS;
        assert gallery.size() == 5;
        assert gallery.stream().noneMatch(p -> p.file().startsWith("birdbase"));
        for (var piece : gallery) {
            if (!piece.file().equals("creeper.cp") && !piece.file().equals("crane.cp")) continue;
            var expected = piece.file().equals("creeper.cp")
                    ? new WorkInfo("Creeper", "にゃんころ", List.of("https://x.com/nyankoro328"))
                    : new WorkInfo("折り鶴", "", List.of());
            assert piece.work().equals(expected);
            var first = new FoldSearch().find(piece.data(),false,1,step -> {});
            var images = OrigamiPngExporter.export(first.front(),first.back(),OrigamiAppearance.DEFAULT);
            var settings = new FinishedPattern(2,"手元の名前",new int[0],OrigamiAppearance.DEFAULT,
                    OrigamiUseType.WALL,EquipmentLayout.DEFAULT,false,0,1,List.of());
            var file = WorkArchive.save(folder,settings,piece.data(),images,null);
            FinishedPattern.rename(file,"変更後");
            var opened = WorkArchive.open(file);
            assert opened.work().credits().equals(expected) && opened.credits(opened.cp()).equals(expected);
            assert Arrays.equals(opened.cp(),piece.data());
            System.out.println(piece.file()+" credits, fold, PNG, rename OK");
        }
        for (String cp : List.of("birdbase2.cp", "birdbase.cp")) {
            var data = Files.readAllBytes(Path.of("checks/fixtures", cp));
            var search = new FoldSearch();
            var result = search.find(data, false, 1, step -> {});
            int[] selection = {};
            if (cp.equals("birdbase.cp")) {
                var groups = search.groups(data, false);
                selection = new int[groups.size()];
                for (int i = 0; i < groups.size(); i++) {
                    while (!groups.complete(i) && groups.count(i) < 2) groups.advance(i, 2);
                    if (groups.count(i) > 1) selection[i] = 1;
                }
                assert Arrays.stream(selection).sum() > 0;
                result = groups.render(selection);
            }
            var fit = new EquipmentLayout(new EquipmentFit(1,2,3,4,5,6,150), EquipmentFit.DEFAULT, false, true);
            var colors = new OrigamiAppearance(0xff334455, 0xff112233, 0xff000000);
            var image = OrigamiPreviewRasterizer.rasterize(result.back(), 56, 56, 1, 37, colors, true);
            assert !image.isEmpty();
            for (int angle : new int[]{0, 54, 90, 180, 306}) {
                var normal = OrigamiPreviewRasterizer.rasterize(result.back(), 312, 180, 1, angle, colors, false);
                var mirrored = OrigamiPreviewRasterizer.rasterize(result.back(), 312, 180, 1, angle, colors, true);
                assert !normal.isEmpty() && normal.size() == mirrored.size();
                for (int i = 0; i < normal.size(); i++) {
                    var a = normal.get(i);
                    var b = mirrored.get(i);
                    assert a.y() == b.y() && a.color() == b.color();
                    assert a.xStart() + b.xEnd() == 311 && a.xEnd() + b.xStart() == 311;
                }
            }
            var legacy = new FinishedPattern(1, "旧版", selection, colors, OrigamiUseType.FEET, fit, true, 54, 1.5, image);
            assert legacy.angle() == 306 && legacy.version() == FinishedPattern.VERSION;
            var preset = new FinishedPattern(FinishedPattern.VERSION, "試作", selection, colors, OrigamiUseType.FEET, fit, true, 37, 1.5, image);
            var images = OrigamiPngExporter.export(result.front(),result.back(),colors);
            var path = WorkArchive.save(folder,preset,data,images,null);
            var archive = WorkArchive.open(path);
            assert archive.work().visualAssetId().equals(images.visualAssetId());
            assert Arrays.equals(images.frontPng(),archive.image("folded/front.png"));
            assert Arrays.equals(images.backPng(),archive.image("folded/back.png"));
            assert javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(archive.image("thumbnail.png"))).getWidth()==56;
            var copy = WorkArchive.open(WorkArchive.save(folder,preset,data,images,archive));
            assert !copy.work().id().equals(archive.work().id());
            var other = folder.resolve("legacy.origami");
            try (var out = new java.util.zip.ZipOutputStream(Files.newOutputStream(other))) {
                out.putNextEntry(new java.util.zip.ZipEntry("settings.json"));
                var json = new com.google.gson.Gson().toJsonTree(preset).getAsJsonObject();
                json.addProperty("version",1);
                json.addProperty("back",false);
                out.write(json.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.putNextEntry(new java.util.zip.ZipEntry("pattern.cp"));
                out.write(data);
            }
            assert WorkArchive.open(other).work()==null;
            assert !path.equals(other) && !FinishedPattern.load(other).back();
            var read = FinishedPattern.load(path);
            assert Arrays.equals(data, FinishedPattern.data(path));
            assert read.thumbnail().equals(image) && read.colors().equals(colors) && read.fit().equals(fit);
            var packet = new CreateOrigamiItemPayload(read.name(), "asset", read.use(), colors.frontColor(),
                    colors.backColor(), colors.edgeColor(), read.back(), read.angle(), WorkInfo.EMPTY, read.fit());
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
            CreateOrigamiItemPayload.STREAM_CODEC.encode(buffer, packet);
            assert CreateOrigamiItemPayload.STREAM_CODEC.decode(buffer).equals(packet) && !buffer.isReadable();
            buffer.release();
            assert read.angle() == 37 && read.zoom() == 1.5 && read.back() && read.use() == OrigamiUseType.FEET;
            var fresh = new FoldSearch();
            var first = fresh.find(data, false, 1, step -> {});
            var model = read.restore(fresh, data);
            assert result.equals(model == null ? first : model.render(read.selection()));
            var before = Files.readAllBytes(path);
            try {
                FinishedPattern.rename(path, "");
                throw new AssertionError("Empty name accepted");
            } catch (IllegalArgumentException expected) {
                assert Arrays.equals(before, Files.readAllBytes(path));
            }
            FinishedPattern.rename(path, "完成版");
            var renamed = FinishedPattern.load(path);
            assert WorkArchive.open(path).work().id().equals(archive.work().id());
            assert WorkArchive.open(path).work().credits().title().equals("完成版");
            assert Arrays.equals(images.frontPng(),WorkArchive.open(path).image("folded/front.png"));
            assert renamed.name().equals("完成版") && FinishedPattern.load(other).name().equals("試作");
            assert renamed.thumbnail().equals(image) && renamed.fit().equals(fit) && renamed.colors().equals(colors);
            assert Arrays.equals(renamed.selection(), selection) && Arrays.equals(data, FinishedPattern.data(path));
            FinishedPattern.rename(path, "試作");
            var archived = FinishedPattern.trash(path);
            assert archived.startsWith(folder.resolve(".trash")) && !Files.exists(path) && Files.exists(other);
            assert Arrays.equals(before, Files.readAllBytes(archived)) || FinishedPattern.load(archived).fit().equals(fit);
            assert Arrays.equals(data, FinishedPattern.data(archived));
            System.out.println(cp + " OK, groups: " + selection.length);
        }
    }
}
