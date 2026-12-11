package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Fades the live portal approach directly into the loading page before authorizing dimension travel. */
final class TransitDepartureScreen extends Screen {
    private long loadingPageRenderedAt = -1;
    private boolean departureSent;

    TransitDepartureScreen() {
        super(Component.translatable("screen.dimensionworks_transfer.dispatch"));
    }

    @Override
    public void tick() {
        if (!departureSent && loadingPageRenderedAt >= 0
            && Util.getMillis() - loadingPageRenderedAt >= FlightMotion.PRELOAD_PAGE_VISIBLE_MILLIS) {
            departureSent = true;
            TransferNetwork.flightDepartureReady();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        long elapsed = TransitSequence.topElapsedMillis();
        TransitFlightScreen.renderLoadingBackground(graphics, FlightMotion.loadingBackgroundProgress(elapsed));
        TransitFlightScreen.renderLoadingContent(graphics, now, 0, FlightMotion.loadingContentProgress(elapsed));
        if (elapsed >= FlightMotion.topSequenceDurationMillis() && loadingPageRenderedAt < 0) {
            loadingPageRenderedAt = now;
        }
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
