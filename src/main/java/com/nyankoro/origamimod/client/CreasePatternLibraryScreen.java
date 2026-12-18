package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.network
        .CreasePatternListPayload;
import com.nyankoro.origamimod.network
        .RequestCreasePatternListPayload;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.resources.language.I18n;

import net.neoforged.neoforge.client.network
        .ClientPacketDistributor;

import java.util.List;

import com.nyankoro.origamimod.network
        .RequestCreasePatternPayload;

import net.minecraft.client.input.MouseButtonEvent;

import net.minecraft.client.gui.components.EditBox;

import java.util.Locale;


public final class CreasePatternLibraryScreen extends OrigamiScreen {
    private static final int LIST_TOP = 68;
    private static final int ROW_HEIGHT = 26;
    private static final int BOTTOM_RESERVED = 46;

    private final Screen parent;


    private List<CreasePatternListPayload.Entry>
            entries =
            List.of();

    /*
     * 検索後に実際に画面へ表示する一覧。
     */
    private List<CreasePatternListPayload.Entry>
            filteredEntries =
            List.of();


    private EditBox searchBox;


    private String searchText =
            "";


    private boolean loading =
            true;

    private String status =
            I18n.get("gui.origamimod.library.loading");

    private int page =
            0;

    private int getRowsPerPage() {

        int listBottom =
                this.height
                        - BOTTOM_RESERVED;


        int availableHeight =
                listBottom
                        - LIST_TOP;


        return Math.max(
                1,
                availableHeight
                        / ROW_HEIGHT
        );
    }


    private Button previousButton;

    private Button nextButton;

    private String loadingPatternId;

    public CreasePatternLibraryScreen(
            Screen parent
    ) {

        super(
                Component.translatable("gui.origamimod.library.title")
        );

        this.parent =
                parent;
    }


    @Override
    protected void init() {
        searchBox = addRenderableWidget(new EditBox(font, 30, 26, width - 60, 20,
                Component.translatable("gui.origamimod.library.search")));
        searchBox.setMaxLength(128);
        searchBox.setHint(Component.translatable("gui.origamimod.library.hint"));
        searchBox.setValue(searchText);
        searchBox.setResponder(this::applySearch);

        int bottomY = height - 28;
        int buttonWidth = Math.min(80, (width - 35) / 4);
        int step = buttonWidth + 5;
        int left = (width - (4 * buttonWidth + 15)) / 2;
        previousButton = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.library.previous"), button -> {
            page--;
            updatePageButtons();
        }).pos(left, bottomY).size(buttonWidth, 20).build());
        nextButton = addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.library.next"), button -> {
            page++;
            updatePageButtons();
        }).pos(left + step, bottomY).size(buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.library.reload"), button -> requestList())
                .pos(left + 2 * step, bottomY).size(buttonWidth, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.origamimod.back"), button -> returnToParent())
                .pos(left + 3 * step, bottomY).size(buttonWidth, 20).build());

        page = Math.min(page, getMaxPage());
        updatePageButtons();
        if (loading) requestList();
    }

    private void requestList() {

        loading =
                true;

        status =
                I18n.get("gui.origamimod.library.loading");


        ClientPacketDistributor.sendToServer(
                RequestCreasePatternListPayload.INSTANCE
        );
    }


    public void acceptList(
            CreasePatternListPayload payload
    ) {

        loading =
                false;


        if (!payload.success()) {
            status = I18n.get("gui.origamimod.library.failed");

            entries =
                    List.of();

            filteredEntries =
                    List.of();

            page =
                    0;

            updatePageButtons();

            return;
        }


        entries =
                List.copyOf(
                        payload.entries()
                );


        applySearch(searchText);
    }

    public void acceptDownloadedPattern(
            String creasePatternId,
            String fileName,
            byte[] cpData
    ) {

        if (loadingPatternId == null
                || !loadingPatternId.equals(
                creasePatternId
        )) {

            return;
        }


        loadingPatternId =
                null;


        if (!(parent
                instanceof OrigamiEditorScreen editor)) {

            status =
                    I18n.get("gui.origamimod.library.editor_error");

            return;
        }


        if (!editor.loadCreasePattern(
                fileName,
                cpData
        )) {

            status =
                    I18n.get("gui.origamimod.library.load_error");

            return;
        }


        this.minecraft.gui
                .setScreen(
                        editor
                );
    }


    private int getMaxPage() {

        if (filteredEntries.isEmpty()) {

            return 0;
        }


        return (
                filteredEntries.size()
                        - 1
        ) / getRowsPerPage();
    }


    private void updatePageButtons() {

        if (previousButton != null) {

            previousButton.active =
                    !loading
                            && page > 0;
        }


        if (nextButton != null) {

            nextButton.active =
                    !loading
                            && page < getMaxPage();
        }
    }


    private void returnToParent() {

        this.minecraft.gui
                .setScreen(
                        parent
                );
    }

    private void selectEntry(
            CreasePatternListPayload.Entry entry
    ) {

        if (loadingPatternId != null) {

            return;
        }


        loadingPatternId =
                entry.creasePatternId();


        status = I18n.get("gui.origamimod.library.opening", entry.fileName());


        ClientPacketDistributor.sendToServer(
                new RequestCreasePatternPayload(
                        entry.creasePatternId()
                )
        );
    }

    private void applySearch(
            String text
    ) {

        searchText =
                text == null
                        ? ""
                        : text;


        String query =
                searchText
                        .strip()
                        .toLowerCase(
                                Locale.ROOT
                        );


        /*
         * 空欄なら全件表示。
         */
        if (query.isEmpty()) {

            filteredEntries =
                    entries;

        } else {

            filteredEntries =
                    entries
                            .stream()
                            .filter(
                                    entry ->
                                            entry.fileName()
                                                    .toLowerCase(
                                                            Locale.ROOT
                                                    )
                                                    .contains(
                                                            query
                                                    )
                            )
                            .toList();
        }


        /*
         * 検索条件が変わったら
         * 必ず1ページ目へ戻す。
         */
        page =
                0;


        updateStatus();
        updatePageButtons();
    }

    private void updateStatus() {

        if (loading) {

            status =
                    I18n.get("gui.origamimod.library.loading");

            return;
        }


        if (searchText
                .strip()
                .isEmpty()) {

            status = I18n.get("gui.origamimod.library.count", filteredEntries.size());

        } else {

            status = I18n.get("gui.origamimod.library.matches", filteredEntries.size(), entries.size());
        }
    }

    @Override
    public void onClose() {

        returnToParent();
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


        int centerX =
                this.width / 2;


        graphics.centeredText(font, getTitle(), centerX, 10, 0xFFFFFFFF);


        graphics.text(
                font,
                font.plainSubstrByWidth(status, width - 60), 30, 52,
                0xFFBBBBBB
        );


        if (loading) {

            return;
        }


        if (filteredEntries.isEmpty()) {

            graphics.text(
                    font,
                    Component.literal(
                            searchText
                                    .strip()
                                    .isEmpty()
                                    ? I18n.get("gui.origamimod.library.empty")
                                    : I18n.get("gui.origamimod.library.no_results")
                    ),
                    30,
                    LIST_TOP,
                    0xFFAAAAAA
            );

            return;
        }


        int rowsPerPage =
                getRowsPerPage();


        int start =
                page
                        * rowsPerPage;

        int end =
                Math.min(
                        start
                                + rowsPerPage,
                        filteredEntries.size()
                );


        int y =
                LIST_TOP;


        for (int i = start;
             i < end;
             i++) {

            CreasePatternListPayload.Entry entry =
                    filteredEntries.get(
                            i
                    );


            graphics.fill(
                    25,
                    y - 2,
                    this.width - 25,
                    y + 21,
                    0x66000000
            );


            graphics.text(
                    font,
                    font.plainSubstrByWidth(entry.fileName(), width - 70),
                    35,
                    y,
                    0xFFFFFFFF
            );


            graphics.text(
                    font,
                    Component.literal(
                            "ID: "
                                    + entry
                                    .creasePatternId()
                                    .substring(
                                            0,
                                            12
                                    )
                    ),
                    35,
                    y + 10,
                    0xFF888888
            );


            y +=
                    ROW_HEIGHT;
        }


        graphics.centeredText(font, Component.translatable("gui.origamimod.library.page", page + 1, getMaxPage() + 1),
                centerX, height - 43, 0xFFAAAAAA);
    }

    @Override
    public boolean mouseClicked(
            MouseButtonEvent event,
            boolean doubleClick
    ) {

        if (super.mouseClicked(
                event,
                doubleClick
        )) {

            return true;
        }


        if (event.button() != 0
                || loading
                || loadingPatternId != null) {

            return false;
        }


        int rowsPerPage =
                getRowsPerPage();


        int start =
                page
                        * rowsPerPage;

        int end =
                Math.min(
                        start
                                + rowsPerPage,
                        filteredEntries.size()
                );


        int y =
                LIST_TOP;


        for (int i = start;
             i < end;
             i++) {

            int top =
                    y - 2;

            int bottom =
                    y + 21;


            if (event.x() >= 25
                    && event.x() <= this.width - 25
                    && event.y() >= top
                    && event.y() <= bottom) {

                selectEntry(
                        filteredEntries.get(
                                i
                        )
                );

                return true;
            }


            y +=
                    ROW_HEIGHT;
        }


        return false;
    }
}
