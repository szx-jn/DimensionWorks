package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Transparent HUD plate so the source world and custom flying parcel remain visible. */
final class SelfDeliveryDepartureScreen extends Screen {
    SelfDeliveryDepartureScreen() {
        super(Component.translatable("screen.dimensionworks_transfer.self_delivery.departure"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        double progress = Math.min(1, SelfDeliveryClient.phaseAge()
            / (double) dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion.DEPARTURE_MILLIS);
        int alpha = (int) (0x90 * Math.sin(Math.PI * progress));
        graphics.fill(0, 0, width, 50, alpha << 24 | 0x07100D);
        graphics.fill(0, 49, width, 51, 0xC279CF59);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFE7FFCF);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.launching",
                SelfDeliveryClient.targetName()), width / 2, 29, 0xFFC4DDB2);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
}
