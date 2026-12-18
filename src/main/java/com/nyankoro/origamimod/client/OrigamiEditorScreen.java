package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.OrigamiMod;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;


import java.nio.file.Files;
import java.nio.file.Path;

import java.util.List;


public final class OrigamiEditorScreen
        extends Screen {

    private byte[] cpData;

    private String cpFileName =
            I18n.get("gui.origamimod.editor.none");

    private String status =
            I18n.get("gui.origamimod.editor.hint");


    /*
     * 折る前の展開図プレビュー。
     */
    private CreasePatternPreviewTexture cpPreview;


    private Button foldButton;
    private Button editButton;


    /*
     * init()時に画面サイズから決定する。
     */
    private int previewX;

    private int previewY;

    private int previewSize;

    private int controlsX;

    private int controlsWidth;

    private int libraryButtonY;


    public OrigamiEditorScreen() {

        super(
                Component.translatable("gui.origamimod.editor.title")
        );
    }


    @Override
    protected void init() {

        /*
         * 画面右側を操作欄、
         * 左側をプレビュー欄にする。
         */
        int margin =
                18;

        controlsWidth =
                Math.max(
                        190,
                        Math.min(
                                280,
                                width / 3
                        )
                );

        int previewAreaWidth =
                width
                        - controlsWidth
                        - margin * 3;

        int previewAreaHeight =
                height
                        - margin * 2
                        - 20;

        previewSize =
                Math.max(
                        96,
                        Math.min(
                                previewAreaWidth,
                                previewAreaHeight
                        )
                );

        previewX =
                margin
                        + Math.max(
                        0,
                        (
                                previewAreaWidth
                                        - previewSize
                        ) / 2
                );

        previewY =
                margin
                        + Math.max(
                        0,
                        (
                                previewAreaHeight
                                        - previewSize
                        ) / 2
                );


        controlsX =
                width
                        - margin
                        - controlsWidth;


        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.fit.title"),
                        b -> EquipmentFitScreen.open(this))
                .pos(previewX, height - 35).size((previewSize - 4) / 2, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.finished.library"),
                        b -> minecraft.gui.setScreen(new FinishedScreen(this)))
                .pos(previewX + (previewSize + 4) / 2, height - 35).size((previewSize - 4) / 2, 20).build());

        int buttonY =
                height - 60;
        libraryButtonY = buttonY - 25;
        int newWidth = (controlsWidth - 4) / 2;
        this.addRenderableWidget(
                Button.builder(Component.translatable("gui.origamimod.editor.new"),
                                button -> this.minecraft.gui.setScreen(new OrigamiDrawingScreen(this)))
                        .pos(controlsX, libraryButtonY)
                        .size(newWidth, 20)
                        .build()
        );

        /*
         * 保存済みCPライブラリ。
         */
        int right = controlsX + newWidth + 4;
        int rightWidth = controlsWidth - newWidth - 4;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.editor.saved"),
                        b -> minecraft.gui.setScreen(new LocalPatternScreen(this)))
                .pos(right, libraryButtonY).size(rightWidth, 20).build());
        editButton = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.editor.edit"),
                        b -> editPattern())
                .pos(controlsX, buttonY).size(newWidth, 20).build());
        foldButton = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.editor.fold"),
                        b -> foldCp())
                .pos(right, buttonY).size(rightWidth, 20).build());
        editButton.active = foldButton.active = cpData != null;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.work.gallery"),
                        b -> minecraft.gui.setScreen(new GalleryScreen(this)))
                .pos(controlsX, buttonY + 25).size(newWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.editor.close"), b -> onClose())
                .pos(right, buttonY + 25).size(rightWidth, 20).build());
    }

    private void editPattern() {
        try {
            minecraft.gui.setScreen(new OrigamiDrawingScreen(this, cpFileName, cpData));
        } catch (RuntimeException ex) {
            status = I18n.get("gui.origamimod.editor.unsupported");
            OrigamiMod.LOGGER.warn("Cannot edit CP", ex);
        }
    }

    @Override
    public void onFilesDrop(
            List<Path> files
    ) {

        if (files.size() != 1) {

            status =
                    I18n.get("gui.origamimod.editor.only_one");

            return;
        }


        Path file =
                files.getFirst();


        String fileName =
                file.getFileName()
                        .toString();


        if (!fileName
                .toLowerCase()
                .endsWith(
                        ".cp"
                )) {

            status =
                    I18n.get("gui.origamimod.editor.type");

            return;
        }


        try {

            byte[] newCpData =
                    Files.readAllBytes(
                            file
                    );

            if (loadCreasePattern(fileName, newCpData)) {
                OrigamiMod.LOGGER.info("CP loaded from {}", file);
            }

        } catch (Exception e) {

            status =
                    I18n.get("gui.origamimod.editor.error");

            OrigamiMod.LOGGER.error(
                    "Failed to load CP file",
                    e
            );
        }
    }


    private void foldCp() {
        if (cpData != null) minecraft.gui.setScreen(new DrawingFoldScreen(this, cpFileName, cpData));
    }

    /*
     * DynamicTexture解放。
     */
    private void closeCpPreview() {

        if (cpPreview != null) {

            cpPreview.close();

            cpPreview =
                    null;
        }
    }


    @Override
    public void onClose() {

        closeCpPreview();

        super.onClose();
    }


    @Override
    public void extractBackground(
            GuiGraphicsExtractor graphics,
            int mouseX,
            int mouseY,
            float partialTicks
    ) {

        super.extractBackground(
                graphics,
                mouseX,
                mouseY,
                partialTicks
        );


        // =========================================================
        // 左側：展開図プレビュー
        // =========================================================

        /*
         * 枠線。
         */
        graphics.fill(
                previewX - 3,
                previewY - 3,
                previewX + previewSize + 3,
                previewY + previewSize + 3,
                0xFF202020
        );


        /*
         * 背景。
         */
        graphics.fill(
                previewX,
                previewY,
                previewX + previewSize,
                previewY + previewSize,
                0xFFF5F5F5
        );


        if (cpPreview != null) {

            graphics.blit(
                    cpPreview.textureId(),

                    previewX,
                    previewY,

                    previewX + previewSize,
                    previewY + previewSize,

                    0.0F,
                    1.0F,
                    0.0F,
                    1.0F
            );

        } else {

            String message =
                    I18n.get("gui.origamimod.editor.drop");


            int textWidth =
                    font.width(
                            message
                    );


            graphics.text(
                    font,
                    Component.literal(
                            message
                    ),

                    previewX
                            + (
                            previewSize
                                    - textWidth
                    ) / 2,

                    previewY
                            + previewSize / 2,

                    0xFF777777
            );
        }


        // =========================================================
        // 右側：情報・操作
        // =========================================================

        // 先頭ボタンまでの高さに合わせて情報を7行に収める。
        int top = Math.min(25, height / 14);
        int step = Math.min(24, (libraryButtonY - top - font.lineHeight - 8) / 6);
        graphics.text(font, getTitle(), controlsX, top, 0xFFFFFFFF);
        graphics.text(font, "CP:", controlsX, top + step, 0xFFAAAAAA);
        graphics.text(font, font.plainSubstrByWidth(cpFileName, controlsWidth), controlsX, top + 2 * step, 0xFFFFFFFF);
        graphics.text(font, font.plainSubstrByWidth(status, controlsWidth), controlsX, top + 3 * step, 0xFFAAAAAA);

        if (cpPreview != null) {
            graphics.text(font, I18n.get("gui.origamimod.editor.lines", cpPreview.lineCount()), controlsX, top + 4 * step, 0xFFFFFFFF);

            int secondColumn = controlsX + controlsWidth / 2;
            int legendY = top + 5 * step;
            int nextLine = legendY + Math.min(step, 15);
            graphics.text(font, I18n.get("gui.origamimod.editor.red"), controlsX, legendY, 0xFFFF7777);
            graphics.text(font, I18n.get("gui.origamimod.editor.blue"), secondColumn, legendY, 0xFF7799FF);
            graphics.text(font, I18n.get("gui.origamimod.editor.black"), controlsX, nextLine, 0xFFFFFFFF);
            graphics.text(font, I18n.get("gui.origamimod.editor.gray"), secondColumn, nextLine, 0xFFBBBBBB);
        }
    }

    public boolean loadCreasePattern(
            String fileName,
            byte[] newCpData
    ) {

        if (fileName == null
                || fileName.isBlank()
                || !fileName
                .toLowerCase()
                .endsWith(
                        ".cp"
                )
                || newCpData == null
                || newCpData.length == 0) {

            status =
                    I18n.get("gui.origamimod.editor.invalid");

            return false;
        }


        try {

            // 生成に失敗したときは直前の展開図とプレビューを残す。
            CreasePatternPreviewTexture newPreview =
                    new CreasePatternPreviewTexture(
                            newCpData
                    );


            closeCpPreview();


            cpPreview =
                    newPreview;

            cpData =
                    newCpData.clone();

            cpFileName =
                    fileName;


            status =
                    I18n.get("gui.origamimod.editor.loaded", fileName);


            if (foldButton != null) {

                editButton.active = foldButton.active = true;
            }


            return true;


        } catch (Exception e) {

            status =
                    I18n.get("gui.origamimod.editor.error");


            OrigamiMod.LOGGER.error(
                    "Failed to load crease pattern",
                    e
            );


            return false;
        }
    }
}
