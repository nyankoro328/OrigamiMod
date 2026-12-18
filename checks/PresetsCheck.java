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
        for (String cp : List.of("birdbase2.cp", "birdbase.cp")) {
            var data = Files.readAllBytes(Path.of("src/main/resources/assets/origamimod/origami", cp));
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
            var path = preset.save(folder, data);
            var other = new FinishedPattern(1, "試作", selection, OrigamiAppearance.DEFAULT, OrigamiUseType.WALL,
                    EquipmentLayout.DEFAULT, false, 0, 1, List.of()).save(folder, data);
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
