package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiFoldResult;
import com.nyankoro.origamimod.origami.OrigamiUseType;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;

import java.util.List;
import java.util.Locale;

import com.nyankoro.origamimod.origami.OrigamiAppearance;

import com.nyankoro.origamimod.network.CreateOrigamiItemPayload;
import com.nyankoro.origamimod.network.VisualAssetQuery;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;

import com.nyankoro.origamimod.OrigamiMod;

import java.io.IOException;

public final class OrigamiSettingsScreen
        extends Screen {

    /*
     * 最初は簡単なプリセット方式。
     *
     * 将来的にはRGB入力や
     * カラーピッカーへ置き換えられる。
     */
    private static final int[] COLOR_PRESETS = {
            0xFFF5F5F5, 0xFF202020, 0xFFE05A5A, 0xFF4EA5D9, 0xFF63B66C,
            0xFFFFC857, 0xFFFF9F43, 0xFF9B72CF, 0xFFFF8FB1, 0xFF62D0E8
    };

    private final Screen parent;

    private final String cpFileName;
    private EditBox nameInput;
    private Button createItemButton;
    private record Pending(long id, OrigamiPngExporter.ExportResult images, CreateOrigamiItemPayload item) {}
    private Pending pending;
    private int waitTicks;

    private final OrigamiFoldResult front;

    private final OrigamiFoldResult back;

    private final byte[] cpData;

    /*
     * 折り紙の用途。
     */
    private OrigamiUseType useType =
            OrigamiUseType.WALL;

    /*
     * false = 表
     * true  = 裏
     */
    private boolean showBack =
            false;

    /*
     * UIプレビュー専用設定。
     *
     * 装備位置調整用の3D Transformとは
     * 完全に別物として扱う。
     */
    private double previewZoom =
            1.0;

    private int previewAngle =
            0;

    /*
     * 現在編集中の見た目設定。
     */
    private OrigamiAppearance appearance =
            OrigamiAppearance.DEFAULT;

    /*
     * COLOR_PRESETS内の現在位置。
     *
     * DEFAULTと同じになるよう、
     * 表 = 黄
     * 裏 = 青
     * 輪郭 = 黒
     */
    private int frontColorIndex =
            5;

    private int backColorIndex =
            3;

    private int edgeColorIndex =
            1;

    private int nextColorIndex(
            int current
    ) {

        return (current + 1)
                % COLOR_PRESETS.length;
    }

    /*
     * Rasterizerが生成した
     * 横方向の描画Span。
     */
    private List<OrigamiPreviewRasterizer.Span>
            previewSpans =
            List.of();

    /*
     * プレビュー枠。
     */
    private int previewLeft;

    private int previewTop;

    private int previewWidth;

    private int previewHeight;

    /*
     * 右側操作パネル。
     */
    private int controlsLeft;

    private int zoomLabelY;

    private int angleLabelY;

    private Button useTypeButton;

    private Button sideButton;


    public OrigamiSettingsScreen(
            Screen parent,
            String cpFileName,
            byte[] cpData,
            OrigamiFoldResult front,
            OrigamiFoldResult back
    ) {

        super(
                Component.translatable("gui.origamimod.settings.title")
        );

        this.parent =
                parent;

        this.cpFileName =
                cpFileName;

        this.front =
                front;

        this.back =
                back;

        this.cpData =
                cpData.clone();
    }

    @Override
    public void onClose() {
        if (parent instanceof OrigamiDrawingScreen) {
            minecraft.gui.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    @Override
    protected void init() {

        // 下部の操作欄を確保し、残りをプレビューと設定パネルで共有する。
        int margin = 10;
        int gap = 10;
        boolean compact = height < 230;
        int bottomButtonY = height - (compact ? 26 : 30);

        previewLeft = margin;
        previewTop = compact ? 24 : 32;
        if (parent instanceof OrigamiDrawingScreen drawing) {
            int nameWidth = Math.min(220, width - 2 * margin - font.width(getTitle()) - 50);
            int nameX = width - margin - nameWidth;
            Component label = Component.translatable("gui.origamimod.settings.name");
            nameInput = addRenderableWidget(new EditBox(font, nameX, compact ? 3 : 5, nameWidth, 18, label));
            nameInput.setMaxLength(CreateOrigamiItemPayload.MAX_FILE_NAME_LENGTH - 3);
            nameInput.setHint(label);
            nameInput.setTooltip(Tooltip.create(Component.translatable("gui.origamimod.settings.name_hint")));
            nameInput.setValue(drawing.trialName(cpFileName));
            nameInput.setResponder(drawing::setTrialName);
        }
        previewHeight = bottomButtonY - (compact ? 6 : 10) - previewTop;

        int availableWidth = width - margin * 2 - gap;
        int preferredWidth = Math.clamp(width / 3, 140, 220);
        int controlsWidth = Math.min(preferredWidth, Math.max(110, availableWidth - 100));
        previewWidth = Math.max(1, availableWidth - controlsWidth);
        controlsLeft = previewLeft + previewWidth + gap;

        // 用途、表裏、ズーム、角度、リセット、色の6行と、ズーム・角度の見出し2つ。
        int rows = 6;
        int labelHeight = font.lineHeight + 4;
        int rowSpace = previewHeight - 2 * labelHeight;
        int rowGap = Math.clamp((rowSpace - rows * 20) / (rows - 1), 2, 12);
        int buttonHeight = Math.clamp((rowSpace - (rows - 1) * rowGap) / rows, 14, 20);
        int rowStep = buttonHeight + rowGap;

        // =========================================================
        // 用途
        // =========================================================

        int y =
                previewTop;

        useTypeButton =
                this.addRenderableWidget(
                        Button.builder(
                                        getUseTypeText(),
                                        button -> {

                                            useType =
                                                    useType.next();

                                            button.setMessage(
                                                    getUseTypeText()
                                            );
                                        }
                                )
                                .pos(
                                        controlsLeft,
                                        y
                                )
                                .size(
                                        controlsWidth,
                                        buttonHeight
                                )
                                .build()
                );


        // =========================================================
        // 表裏切り替え
        // =========================================================

        y += rowStep;

        sideButton =
                this.addRenderableWidget(
                        Button.builder(
                                        getSideText(),
                                        button -> {

                                            showBack =
                                                    !showBack;

                                            button.setMessage(
                                                    getSideText()
                                            );

                                            rebuildPreview();
                                        }
                                )
                                .pos(
                                        controlsLeft,
                                        y
                                )
                                .size(
                                        controlsWidth,
                                        buttonHeight
                                )
                                .build()
                );


        // =========================================================
        // Zoom
        // =========================================================

        zoomLabelY = y + rowStep;
        y = zoomLabelY + labelHeight;

        int halfWidth =
                (controlsWidth - 4)
                        / 2;

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.out"),
                                button ->
                                        changeZoom(
                                                -0.1
                                        )
                        )
                        .pos(
                                controlsLeft,
                                y
                        )
                        .size(
                                halfWidth,
                                buttonHeight
                        )
                        .build()
        );

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.in"),
                                button ->
                                        changeZoom(
                                                0.1
                                        )
                        )
                        .pos(
                                controlsLeft
                                        + halfWidth
                                        + 4,
                                y
                        )
                        .size(
                                halfWidth,
                                buttonHeight
                        )
                        .build()
        );


        // =========================================================
        // 2D Angle
        // =========================================================

        angleLabelY = y + rowStep;
        y = angleLabelY + labelHeight;

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.left"),
                                button ->
                                        changeAngle(
                                                -15
                                        )
                        )
                        .pos(
                                controlsLeft,
                                y
                        )
                        .size(
                                halfWidth,
                                buttonHeight
                        )
                        .build()
        );

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.right"),
                                button ->
                                        changeAngle(
                                                15
                                        )
                        )
                        .pos(
                                controlsLeft
                                        + halfWidth
                                        + 4,
                                y
                        )
                        .size(
                                halfWidth,
                                buttonHeight
                        )
                        .build()
        );


        // =========================================================
        // 表示リセット
        // =========================================================

        y += rowStep;

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.reset"),
                                button ->
                                        resetPreview()
                        )
                        .pos(
                                controlsLeft,
                                y
                        )
                        .size(
                                controlsWidth,
                                buttonHeight
                        )
                        .build()
        );

        // =========================================================
// 色設定
// =========================================================

        y += rowStep;

        /*
         * 3個のボタンを右側パネル内に横並びする。
         *
         * [ 表色 ][ 裏色 ][ 輪郭 ]
         */
        int colorButtonGap =
                3;

        int colorButtonWidth =
                (controlsWidth
                        - colorButtonGap * 2)
                        / 3;


        /*
         * 表色
         */
        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.front"),
                                button ->
                                        changeFrontColor()
                        )
                        .pos(
                                controlsLeft,
                                y
                        )
                        .size(
                                colorButtonWidth,
                                buttonHeight
                        )
                        .build()
        );


        /*
         * 裏色
         */
        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.back"),
                                button ->
                                        changeBackColor()
                        )
                        .pos(
                                controlsLeft
                                        + colorButtonWidth
                                        + colorButtonGap,
                                y
                        )
                        .size(
                                colorButtonWidth,
                                buttonHeight
                        )
                        .build()
        );


        /*
         * 輪郭色
         */
        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.settings.edge"),
                                button ->
                                        changeEdgeColor()
                        )
                        .pos(
                                controlsLeft
                                        + (colorButtonWidth
                                        + colorButtonGap)
                                        * 2,
                                y
                        )
                        .size(
                                colorButtonWidth,
                                buttonHeight
                        )
                        .build()
        );


        // =========================================================
        // 戻る
        // =========================================================

        int bottomButtonWidth =
                100;

        this.addRenderableWidget(
                Button.builder(
                                Component.translatable("gui.origamimod.back"),
                                button ->
                                        this.minecraft.gui
                                                .setScreen(
                                                        parent
                                                )
                        )
                        .pos(
                                this.width / 2
                                        - bottomButtonWidth
                                        - 4,
                                bottomButtonY
                        )
                        .size(
                                bottomButtonWidth,
                                20
                        )
                        .build()
        );


        // =========================================================
        // アイテム化
        // =========================================================

        createItemButton =
                this.addRenderableWidget(
                        Button.builder(
                                        Component.translatable("gui.origamimod.settings.create"),
                                        button ->
                                                createOrigamiItem()
                                )
                                .pos(
                                        this.width / 2
                                                + 4,
                                        bottomButtonY
                                )
                                .size(
                                        bottomButtonWidth,
                                        20
                                )
                                .build()
                );


        /*
         * 現在の画面サイズに合わせて
         * 最初のプレビューを作る。
         */
        rebuildPreview();
    }


    // =========================================================
    // Preview操作
    // =========================================================

    private void changeZoom(
            double amount
    ) {

        previewZoom =
                clamp(
                        previewZoom
                                + amount,
                        0.25,
                        3.0
                );

        rebuildPreview();
    }


    private void changeAngle(
            int amount
    ) {

        previewAngle =
                normalizeAngle(
                        previewAngle
                                + amount
                );

        rebuildPreview();
    }

    private void changeFrontColor() {

        frontColorIndex =
                nextColorIndex(
                        frontColorIndex
                );

        updateAppearance();
    }


    private void changeBackColor() {

        backColorIndex =
                nextColorIndex(
                        backColorIndex
                );

        updateAppearance();
    }


    private void changeEdgeColor() {

        edgeColorIndex =
                nextColorIndex(
                        edgeColorIndex
                );

        updateAppearance();
    }

    private void createOrigamiItem() {
        if (pending != null) return;
        String cpFileName = this.cpFileName;
        if (nameInput != null) {
            try {
                cpFileName = DrawingCp.fileName(nameInput.getValue());
            } catch (IllegalArgumentException e) {
                showCreateItemError(I18n.get("gui.origamimod.save.invalid"));
                setFocused(nameInput);
                return;
            }
        }

        if (cpFileName == null || cpFileName.length() <= 3
                || cpFileName.isBlank()) {

            showCreateItemError(
                    I18n.get("gui.origamimod.settings.invalid")
            );

            return;
        }


        if (cpFileName.length()
                > CreateOrigamiItemPayload.MAX_FILE_NAME_LENGTH) {

            showCreateItemError(
                    I18n.get("gui.origamimod.settings.long")
            );

            return;
        }


        if (!cpFileName
                .toLowerCase(
                        Locale.ROOT
                )
                .endsWith(
                        ".cp"
                )) {

            showCreateItemError(
                    I18n.get("gui.origamimod.settings.type")
            );

            return;
        }


        if (cpData.length == 0) {

            showCreateItemError(
                    I18n.get("gui.origamimod.settings.empty")
            );

            return;
        }

        OrigamiPngExporter.ExportResult exportResult;


        try {

            exportResult =
                    OrigamiPngExporter.export(
                            front,
                            back,
                            appearance
                    );


            OrigamiMod.LOGGER.debug("Generated asset {} (front {} bytes, back {} bytes)",
                    exportResult.visualAssetId(), exportResult.frontByteLength(), exportResult.backByteLength());

        } catch (IOException e) {

            OrigamiMod.LOGGER.error(
                    "Failed to export origami PNG",
                    e
            );


            showCreateItemError(
                    I18n.get("gui.origamimod.settings.export")
            );

            return;
        }

        try {
            var local = LocalPatterns.keep(minecraft.gameDirectory.toPath().resolve("origami"), cpFileName, cpData);
            String saved = LocalPatterns.name(local);
            if (parent instanceof OrigamiDrawingScreen drawing) {
                drawing.saved(saved, cpData);
                nameInput.setValue(saved.substring(0, saved.length() - 3));
            }
            if (!saved.equals(cpFileName) && minecraft.player != null) {
                minecraft.player.sendSystemMessage(Component.translatable("gui.origamimod.save.success", saved));
            }
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            OrigamiMod.LOGGER.error("Failed to keep local drawing", e);
            showCreateItemError(I18n.get("gui.origamimod.settings.upload"));
            return;
        }

        var item = new CreateOrigamiItemPayload(cpFileName.substring(0, cpFileName.length() - 3),
                exportResult.visualAssetId(), useType, appearance.frontColor(), appearance.backColor(),
                appearance.edgeColor(), showBack, previewAngle);
        pending = new Pending(System.nanoTime(), exportResult, item);
        waitTicks = 200;
        createItemButton.active = false;
        createItemButton.setMessage(Component.translatable("gui.origamimod.settings.checking"));
        ClientPacketDistributor.sendToServer(new VisualAssetQuery(exportResult.visualAssetId(), pending.id()));
    }

    @Override
    public void tick() {
        super.tick();
        if (pending != null && --waitTicks <= 0) {
            pending = null;
            showCreateItemError(I18n.get("gui.origamimod.settings.image"));
        }
        if (pending == null && !createItemButton.active) {
            createItemButton.active = true;
            createItemButton.setMessage(Component.translatable("gui.origamimod.settings.create"));
        }
    }

    void assetChecked(VisualAssetQuery.Result result) {
        if (pending == null || pending.id() != result.requestId()) return;
        var request = pending;
        pending = null;
        try {
            if (!result.stored()) OrigamiVisualAssetUploader.upload(request.images());
            ClientPacketDistributor.sendToServer(request.item());
        } catch (IllegalArgumentException ex) {
            OrigamiMod.LOGGER.error("Failed to upload origami visual asset", ex);
            showCreateItemError(I18n.get("gui.origamimod.settings.image"));
        }
    }

    private void showCreateItemError(
            String message
    ) {

        if (this.minecraft != null
                && this.minecraft.player != null) {

            this.minecraft.player
                    .sendSystemMessage(
                            Component.literal(
                                    message
                            )
                    );
        }
    }


    private void resetPreview() {

        showBack =
                false;

        previewZoom =
                1.0;

        previewAngle =
                0;

        if (sideButton != null) {

            sideButton.setMessage(
                    getSideText()
            );
        }

        rebuildPreview();
    }


    private void rebuildPreview() {

        OrigamiFoldResult result =
                showBack
                        ? back
                        : front;

        previewSpans =
                OrigamiPreviewRasterizer
                        .rasterize(
                                result,
                                previewWidth,
                                previewHeight,
                                previewZoom,
                                previewAngle,
                                appearance
                        );
    }

    private void updateAppearance() {

        appearance =
                new OrigamiAppearance(
                        COLOR_PRESETS[
                                frontColorIndex
                                ],

                        COLOR_PRESETS[
                                backColorIndex
                                ],

                        COLOR_PRESETS[
                                edgeColorIndex
                                ]
                );

        rebuildPreview();
    }




    // =========================================================
    // 表示テキスト
    // =========================================================

    private Component getUseTypeText() {
        return Component.translatable("gui.origamimod.settings.use",
                Component.translatable("gui.origamimod.use." + useType.name().toLowerCase(Locale.ROOT)));
    }

    private Component getSideText() {
        return showBack ? Component.translatable("gui.origamimod.settings.show_back") : Component.translatable("gui.origamimod.settings.show_front");
    }

    private Component getZoomText() {
        return Component.translatable("gui.origamimod.settings.zoom", Math.round(previewZoom * 100));
    }

    private Component getAngleText() {
        return Component.translatable("gui.origamimod.settings.angle", previewAngle);
    }

    // =========================================================
    // Rendering
    // =========================================================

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

        graphics.text(font, getTitle(), previewLeft, 10, 0xFFFFFFFF);
        if (nameInput != null) {
            Component label = Component.translatable("gui.origamimod.settings.name");
            graphics.text(font, label, nameInput.getX() - font.width(label) - 5, 10, 0xFFCCCCCC);
        } else {
            int nameWidth = width - previewLeft * 2 - font.width(getTitle()) - 10;
            String name = "CP: " + cpFileName;
            if (font.width(name) > nameWidth) {
                name = font.plainSubstrByWidth(name, nameWidth - font.width("…")) + "…";
            }
            graphics.text(font, name, width - previewLeft - font.width(name), 10, 0xFFAAAAAA);
        }


        // =========================================================
        // Preview panel
        // =========================================================

        /*
         * 黒い1pxの枠。
         */
        graphics.fill(
                previewLeft - 1,
                previewTop - 1,
                previewLeft
                        + previewWidth
                        + 1,
                previewTop
                        + previewHeight
                        + 1,
                0xFF202020
        );

        /*
         * DEFOXに近い白背景。
         */
        graphics.fill(
                previewLeft,
                previewTop,
                previewLeft
                        + previewWidth,
                previewTop
                        + previewHeight,
                0xFFF4F4F4
        );

        /*
         * Rasterizerで作った折り紙。
         */
        for (OrigamiPreviewRasterizer.Span span :
                previewSpans) {

            graphics.fill(
                    previewLeft
                            + span.xStart(),
                    previewTop
                            + span.y(),
                    previewLeft
                            + span.xEnd()
                            + 1,
                    previewTop
                            + span.y()
                            + 1,
                    span.color()
            );
        }


        // =========================================================
        // Right control panel text
        // =========================================================

        graphics.text(font, getZoomText(), controlsLeft, zoomLabelY, 0xFFFFFFFF);
        graphics.text(font, getAngleText(), controlsLeft, angleLabelY, 0xFFFFFFFF);
    }


    // =========================================================
    // Utilities
    // =========================================================

    private int normalizeAngle(
            int angle
    ) {

        int result =
                angle % 360;

        if (result < 0) {
            result +=
                    360;
        }

        return result;
    }


    private double clamp(
            double value,
            double min,
            double max
    ) {

        return Math.max(
                min,
                Math.min(
                        max,
                        value
                )
        );
    }
}
