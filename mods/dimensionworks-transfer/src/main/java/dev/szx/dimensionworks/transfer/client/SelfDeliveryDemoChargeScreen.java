package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Charge-stage plate used by the isolated self-delivery visual fixture. */
final class SelfDeliveryDemoChargeScreen extends Screen {
    SelfDeliveryDemoChargeScreen() {
        super(Component.translatable("screen.dimensionworks_transfer.self_delivery.demo_charge"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, 52, 0x9A07100D);
        graphics.fill(0, 50, width, 52, 0xC279CF59);
        graphics.drawCenteredString(font, title, width / 2, 10, 0xFFE7FFCF);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.demo_hint"),
            width / 2, 27, 0xFFC4DDB2);
        var mc = net.minecraft.client.Minecraft.getInstance();
        ParcelChargeHud.renderElastic(graphics, SelfDeliveryClient.phaseAge() / 50f,
            Math.max(mc.gui.leftHeight, mc.gui.rightHeight));
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
}
