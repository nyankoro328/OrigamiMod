package com.nyankoro.origamimod.client;

import com.nyankoro.origamimod.origami.WorkInfo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.net.URI;
import java.util.Locale;

final class WorkLinksScreen extends OrigamiScreen {
    private final Screen parent;
    private final WorkInfo work;

    private WorkLinksScreen(Screen parent, WorkInfo work) {
        super(Component.translatable("gui.origamimod.work.link"));
        this.parent = parent;
        this.work = work;
    }

    static Button button(Screen parent, WorkInfo work, int x, int y, int width) {
        var links = work.links();
        var label = Component.translatable("gui.origamimod.work.link");
        Button.OnPress action = links.size() == 1
                ? ConfirmLinkScreen.confirmLink(parent, links.getFirst(), false)
                : b -> net.minecraft.client.Minecraft.getInstance().gui.setScreen(new WorkLinksScreen(parent, work));
        return Button.builder(label, action).pos(x,y).size(width,20)
                .tooltip(Tooltip.create(Component.literal(String.join("\n", links)))).build();
    }

    @Override protected void init() {
        int w = Math.min(280,width-24);
        int x = (width-w)/2;
        int y = (height-work.links().size()*24)/2;
        for (String url : work.links()) {
            var uri = URI.create(url);
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            String site = switch (host) {
                case "x.com", "www.x.com" -> "X";
                case "instagram.com", "www.instagram.com" -> "Instagram";
                default -> host;
            };
            String label = site + "  " + uri.getRawPath();
            if (font.width(label) > w-12) label = font.plainSubstrByWidth(label,w-22) + "…";
            addRenderableWidget(Button.builder(Component.literal(label), ConfirmLinkScreen.confirmLink(this,url,false))
                    .pos(x,y).size(w,20).tooltip(Tooltip.create(Component.literal(url))).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
                .pos(width/2-50,y+2).size(100,20).build());
    }

    @Override public void extractBackground(GuiGraphicsExtractor g, int x, int y, float tick) {
        super.extractBackground(g,x,y,tick);
        String heading = work.title() + (work.author().isEmpty() ? "" : "   " + work.author());
        g.centeredText(font,font.plainSubstrByWidth(heading,width-24),width/2,
                (height-work.links().size()*24)/2-19,0xFFFFFFFF);
    }

    @Override public void onClose() { minecraft.gui.setScreen(parent); }
}
