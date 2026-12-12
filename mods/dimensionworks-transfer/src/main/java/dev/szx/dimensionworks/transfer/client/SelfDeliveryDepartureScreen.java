package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Transparent HUD plate so the source world and custom flying parcel remain visible. */
final class SelfDeliveryDepartureScreen extends Screen {
    private static final int PANEL_WIDTH = 340;
    private static final int PANEL_HEIGHT = 66;

    SelfDeliveryDepartureScreen() {
        super(Component.translatable("screen.dimensionworks_transfer.self_delivery.departure"));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long age = SelfDeliveryClient.phaseAge();
        double departure = Math.min(1, age / (double) dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion.DEPARTURE_MILLIS);
        double charge = dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion.chargeProgress(age);
        int panelX = width / 2 - PANEL_WIDTH / 2;
        int panelY = 18;
        int accent = age < dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion.CHARGE_MILLIS
            ? 0xFF79CF59 : 0xFFFFC96A;
        int edgeAlpha = (int) (215 * Math.sin(Math.PI * Math.min(1, departure * 1.35)));
        int edge = (Math.max(96, edgeAlpha) << 24) | (accent & 0x00FFFFFF);

        graphics.fill(panelX - 3, panelY - 3, panelX + PANEL_WIDTH + 3, panelY + PANEL_HEIGHT + 3, 0xE8060A0B);
        graphics.fill(panelX - 1, panelY - 1, panelX + PANEL_WIDTH + 1, panelY + PANEL_HEIGHT + 1, edge);
        graphics.fill(panelX + 1, panelY + 1, panelX + PANEL_WIDTH - 1, panelY + PANEL_HEIGHT - 1, 0xE9141D19);
        graphics.fill(panelX + 6, panelY + 6, panelX + 8, panelY + PANEL_HEIGHT - 6, accent);
        graphics.fill(panelX + PANEL_WIDTH - 8, panelY + 6, panelX + PANEL_WIDTH - 6,
            panelY + PANEL_HEIGHT - 6, accent);

        graphics.drawCenteredString(font, title, width / 2, panelY + 10, 0xFFF5F6E6);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.launching",
                SelfDeliveryClient.targetName()), width / 2, panelY + 25, 0xFFC7D6C0);

        int cellY = panelY + 46;
        int cellCount = 18;
        int totalWidth = 214;
        int start = width / 2 - totalWidth / 2;
        for (int i = 0; i < cellCount; i++) {
            int x = start + i * 12;
            graphics.fill(x, cellY, x + 9, cellY + 4, 0xFF26332C);
            if (charge >= 1 || age >= dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion.CHARGE_MILLIS) {
                graphics.fill(x, cellY, x + 9, cellY + 4, i % 3 == 0 ? 0xFFFFDF91 : accent);
            } else {
                int filled = (int) Math.ceil(charge * cellCount);
                if (i < filled) graphics.fill(x, cellY, x + 9, cellY + 4, accent);
            }
        }
        graphics.drawString(font, Component.literal("3×"), panelX + PANEL_WIDTH - 47, cellY - 4, 0xFF9DE879, true);
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
}
