package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import com.nyankoro.origamimod.origami.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.io.IOException;
import java.util.List;
import static com.nyankoro.origamimod.client.FinishedScreen.label;

final class FinishedSaveScreen extends OrigamiScreen {
    interface Save {
        void write(String name, EquipmentLayout layout, boolean create) throws IOException;
    }

    private final Screen parent;
    private final Save save;
    private final EquipmentLayout original;
    private final List<WornOrigami> worn;
    private final boolean wearable;
    private int source;
    private String name;
    private Component status = label("output_hint");
    private final boolean rename;

    FinishedSaveScreen(FinishedScreen parent, String name, java.nio.file.Path file) {
        super(Component.translatable("gui.origamimod.local.rename"));
        this.parent = parent;
        this.name = name;
        rename = true;
        wearable = false;
        worn = List.of();
        original = EquipmentLayout.DEFAULT;
        status = Component.empty();
        save = (title, ignored, create) -> FinishedPattern.rename(file, title);
    }

    FinishedSaveScreen(Screen parent, String name, OrigamiUseType use, EquipmentLayout fit, Save save) {
        super(label("output"));
        rename = false;
        this.parent = parent;
        this.name = name;
        this.save = save;
        original = fit;
        wearable = use != OrigamiUseType.WALL;
        worn = !wearable || minecraft.player == null ? List.of() :
                WornOrigami.collect(minecraft.player).stream().filter(w -> w.type() == use).toList();
    }

    private Component sourceLabel() {
        if (worn.isEmpty()) return label("noFit");
        if (source == 0) return label("keep");
        var item = worn.get(source - 1);
        return label("import", source, item.stack().getHoverName());
    }

    @Override protected void init() {
        int x = width / 2 - 124, y = height / 2;
        var input = addRenderableWidget(new EditBox(font, x, y - 42, 248, 20, title));
        input.setMaxLength(128);
        input.setValue(name);
        name = input.getValue();
        input.setResponder(value -> name = value);
        setInitialFocus(input);
        if (wearable) {
            addRenderableWidget(Button.builder(sourceLabel(), b -> {
                source = (source + 1) % (worn.size() + 1);
                b.setMessage(sourceLabel());
            }).pos(x, y - 16).size(248, 20).build()).active = !worn.isEmpty();
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose())
                .pos(x, y + 32).size(122, 20).build());
        addRenderableWidget(Button.builder(rename ? title : label("only"), b -> submit(false))
                .pos(x + 126, y + 32).size(122, 20).build());
        if (!rename) {
            var create = addRenderableWidget(Button.builder(label("both"), b -> submit(true))
                    .pos(x, y + 57).size(248, 20).build());
            ItemCreation.showCost(create);
        }
    }

    private void submit(boolean create) {
        if (create && !ItemCreation.hasPaper()) {
            status = Component.translatable("gui.origamimod.paper_required");
            return;
        }
        try {
            String file = DrawingCp.fileName(name);
            var fit = source == 0 ? original : worn.get(source - 1).stack()
                    .getOrDefault(OrigamiMod.EQUIPMENT_FIT.get(), EquipmentLayout.DEFAULT);
            save.write(file.substring(0, file.length() - 3), fit, create);
            onClose();
        } catch (IllegalArgumentException e) {
            status = Component.translatable("gui.origamimod.save.invalid");
        } catch (IOException | SecurityException e) {
            OrigamiMod.LOGGER.error("Cannot save finished pattern", e);
            status = label("error");
        }
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }

    @Override public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float partial) {
        super.extractBackground(g, mx, my, partial);
        g.centeredText(font, title, width / 2, height / 2 - 62, -1);
        g.centeredText(font, status, width / 2, height / 2 + 14, -1);
    }
}
