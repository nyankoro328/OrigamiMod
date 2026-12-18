package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.OrigamiFoldResult;
import com.nyankoro.origamimod.origami.FoldSearch;
import com.nyankoro.origamimod.origami.EquipmentLayout;
import com.nyankoro.origamimod.origami.LayerGroups;
import com.nyankoro.origamimod.origami.OrigamiUseType;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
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


    private final Screen parent;

    private final String cpFileName;
    private EditBox nameInput;
    private Button createItemButton;
    private record Pending(long id, OrigamiPngExporter.ExportResult images, CreateOrigamiItemPayload item) {}
    private Pending pending;
    private int waitTicks;

    private OrigamiFoldResult front;

    private OrigamiFoldResult back;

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

    private AngleSlider angleSlider;

    private Button useTypeButton;

    private Button sideButton;


    private final FoldVariants variants;
    private EquipmentLayout layout = EquipmentLayout.DEFAULT;
    private OrigamiUseType fittedUse;

    private WorkArchive sourceWork;

    void restore(WorkArchive archive, LayerGroups groups) {
        sourceWork = archive;
        var saved = archive.settings();
        if (groups != null) {
            variants.attach(groups);
            choose(saved.selection(), variants.applied());
        }
        appearance = saved.colors();
        fittedUse = useType = saved.use();
        layout = saved.fit();
        previewAngle = saved.angle();
        previewZoom = saved.zoom();
        showBack = saved.back();
    }

    private EquipmentLayout currentFit() {
        return fittedUse == useType ? layout : EquipmentLayout.DEFAULT;
    }

    private void saveFinished() {
        if (pending != null) return;
        String name = nameInput == null ? cpFileName.replaceFirst("(?i)\\.cp$", "") : nameInput.getValue();
        int size = FinishedPattern.SIZE;
        var image = OrigamiPreviewRasterizer.rasterize(showBack ? back : front,
                size, size, 1.0, previewAngle, appearance, showBack);
        minecraft.gui.setScreen(new FinishedSaveScreen(this, name, useType, currentFit(), (title, fit) -> {
            var pattern = new FinishedPattern(FinishedPattern.VERSION, title, variants.selection(), appearance, useType,
                    fit, showBack, previewAngle, previewZoom, image);
            WorkArchive.save(minecraft.gameDirectory.toPath().resolve("origami/finished"), pattern, cpData,
                    OrigamiPngExporter.export(front, back, appearance), sourceWork);
            fittedUse = useType;
            layout = fit;
        }));
    }
    void choose(int[] selection, FoldSearch.Solution solution) {
        variants.apply(selection,solution);
        front = solution.front();
        back = solution.back();
    }

    private void compare() {
        if (pending != null) return;
        minecraft.gui.setScreen(new FoldCompareScreen(this, variants, cpData,
                parent instanceof OrigamiDrawingScreen, appearance, previewAngle));
    }

    public OrigamiSettingsScreen(
            Screen parent,
            String cpFileName,
            byte[] cpData,
            FoldSearch.Solution solution
    ) {

        super(
                Component.translatable("gui.origamimod.settings.title")
        );

        this.parent =
                parent;

        this.cpFileName =
                cpFileName;

        variants = new FoldVariants(solution);
        front = solution.front();
        back = solution.back();

        this.cpData =
                cpData.clone();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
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


        // 角度はスライダーと微調整ボタンの2行。見出しはズームのみ。
        int rows = 7;
        int labelHeight = font.lineHeight + 4;
        int rowSpace = previewHeight - labelHeight;
        if (variants.applied().more()) {
            previewHeight -= 22;
            addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.compare.open"), b -> compare())
                    .pos(previewLeft, previewTop + previewHeight + 3).size(previewWidth, 18).build());
        }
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

                                            do {
                                                useType = useType.next();
                                            } while (useType != OrigamiUseType.WALL && useType.vanillaSlot() == null
                                                    && !com.nyankoro.origamimod.origami.WornOrigami.accessoriesEnabled());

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

        y += rowStep;
        angleSlider = addRenderableWidget(new AngleSlider(controlsLeft, y, controlsWidth, buttonHeight));
        y += rowStep;
        int[] steps = {-15, -1, 1, 15};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i];
            int left = i * (controlsWidth + 2) / steps.length;
            int right = (i + 1) * (controlsWidth + 2) / steps.length - 2;
            var label = Component.translatable("gui.origamimod.settings.angle_step", step > 0 ? "+" + step : step);
            addRenderableWidget(Button.builder(label, b -> angleSlider.adjust(step))
                    .pos(controlsLeft + left, y).size(right - left, buttonHeight).build());
        }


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

        y += rowStep;
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.colors.title"), b -> {
            if (pending == null) {
                minecraft.gui.setScreen(new OrigamiColorScreen(this, appearance, front, back,
                        previewZoom, previewAngle, showBack));
            }
        }).pos(controlsLeft, y).size(controlsWidth, buttonHeight).build());

        int bottomButtonWidth = Math.min(100, (width - 20) / 3);
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.finished.save"),
                b -> saveFinished()).pos((width - bottomButtonWidth) / 2, bottomButtonY)
                .size(bottomButtonWidth, 20).build());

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
                                        - bottomButtonWidth - bottomButtonWidth / 2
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
                                                + bottomButtonWidth / 2 + 4,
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


    private final class AngleSlider extends AbstractSliderButton {
        private static final int MAX_ANGLE = 359;

        AngleSlider(int x, int y, int width, int height) {
            super(x, y, width, height, getAngleText(), previewAngle / (double) MAX_ANGLE);
        }

        void adjust(int step) {
            setValue(Math.floorMod(previewAngle + step, 360) / (double) MAX_ANGLE);
        }

        void resetAngle() {
            value = 0;
            previewAngle = 0;
            updateMessage();
        }

        @Override protected void updateMessage() {
            setMessage(getAngleText());
        }

        @Override protected void applyValue() {
            int angle = (int) Math.round(value * MAX_ANGLE);
            if (angle != previewAngle) {
                previewAngle = angle;
                rebuildPreview();
            }
        }
    }

    void setAppearance(OrigamiAppearance colors) {
        appearance = colors;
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
                // アイテムの角度は外向きの面を基準にする。
                appearance.edgeColor(), showBack, showBack ? Math.floorMod(-previewAngle, 360) : previewAngle,
                sourceWork == null ? BundledPatterns.identify(cpData) : sourceWork.credits(cpData), currentFit());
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

        angleSlider.resetAngle();

        if (sideButton != null) {

            sideButton.setMessage(
                    getSideText()
            );
        }

        rebuildPreview();
    }


    private void rebuildPreview() {

        OrigamiFoldResult result = showBack ? back : front;

        previewSpans =
                OrigamiPreviewRasterizer
                        .rasterize(
                                result,
                                previewWidth,
                                previewHeight,
                                previewZoom,
                                previewAngle,
                                appearance,
                                showBack
                        );
    }

    // =======================================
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
    }


    // =========================================================
    // Utilities
    // =========================================================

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
