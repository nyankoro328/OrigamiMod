package com.nyankoro.origamimod.client;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

abstract class OrigamiScreen extends Screen {
    protected OrigamiScreen(Component title) {
        super(title);
    }

    @Override public boolean isPauseScreen() { return false; }

    protected static final class Confirmation extends ConfirmScreen {
        Confirmation(BooleanConsumer callback, Component title, Component message) {
            super(callback, title, message);
        }

        Confirmation(BooleanConsumer callback, Component title, Component message, Component yes, Component no) {
            super(callback, title, message, yes, no);
        }

        @Override public boolean isPauseScreen() { return false; }
    }
}
