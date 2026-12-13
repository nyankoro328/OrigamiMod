package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;

final class DrawingSaveScreen extends Screen {
    private final OrigamiDrawingScreen parent;
    private final byte[] data;
    private final Path folder;
    private String name;
    private String status = I18n.get("gui.origamimod.save.extension");
    private boolean error;
    private EditBox input;

    DrawingSaveScreen(OrigamiDrawingScreen parent, String name, byte[] data) {
        super(Component.translatable("gui.origamimod.save.title"));
        this.parent = parent;
        this.name = name;
        this.data = data;
        this.folder = minecraft.gameDirectory.toPath().resolve("origami");
    }

    @Override
    protected void init() {
        int x = width / 2 - 120;
        int y = height / 2;
        input = addRenderableWidget(new EditBox(font, x, y - 36, 240, 20, Component.translatable("gui.origamimod.save.name")));
        input.setMaxLength(252);
        input.setValue(name);
        input.setResponder(value -> {
            name = value;
            error = false;
            status = I18n.get("gui.origamimod.save.extension");
        });
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.save"), b -> save())
                .pos(x, y + 8).size(78, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.save.open"), b -> openFolder())
                .pos(x + 82, y + 8).size(158, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.drawing.back"), b -> onClose())
                .pos(x, y + 34).size(240, 20).build());
        setInitialFocus(input);
    }

    private void save() {
        save(false);
    }

    private void save(boolean replace) {
        try {
            String savedName = DrawingCp.fileName(name);
            if (replace) LocalPatterns.replace(folder.resolve(savedName), data);
            else DrawingCp.save(folder, name, data);
            parent.saved(savedName, data);
            error = false;
            status = I18n.get("gui.origamimod.save.success", savedName);
        } catch (FileAlreadyExistsException e) {
            minecraft.gui.setScreen(new ConfirmScreen(confirmed -> {
                minecraft.gui.setScreen(this);
                if (confirmed) save(true);
            }, Component.translatable("gui.origamimod.local.overwrite"),
                    Component.translatable("gui.origamimod.local.backup", DrawingCp.fileName(name))));
        } catch (IllegalArgumentException e) {
            error = true;
            status = I18n.get("gui.origamimod.save.invalid");
        } catch (IOException | SecurityException e) {
            error = true;
            status = I18n.get("gui.origamimod.save.failed");
            OrigamiMod.LOGGER.error("Failed to save drawing", e);
        }
    }

    private void openFolder() {
        try {
            Files.createDirectories(folder);
            Util.getPlatform().openPath(folder);
        } catch (IOException | SecurityException e) {
            error = true;
            status = I18n.get("gui.origamimod.save.open_failed");
            OrigamiMod.LOGGER.error("Failed to open drawing folder", e);
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTicks) {
        super.extractBackground(graphics, mouseX, mouseY, partialTicks);
        graphics.centeredText(font, title, width / 2, height / 2 - 70, 0xFFFFFFFF);
        graphics.text(font, I18n.get("gui.origamimod.save.location"), width / 2 - 120, height / 2 - 51, 0xFFCCCCCC);
        graphics.text(font, font.plainSubstrByWidth(status, 240), width / 2 - 120,
                height / 2 - 9, error ? 0xFFFF9999 : 0xFFD0FFD0);
    }
}
