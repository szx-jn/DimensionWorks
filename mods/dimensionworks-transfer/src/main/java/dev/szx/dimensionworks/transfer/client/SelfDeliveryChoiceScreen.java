package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** The full-charge action is explicit: jump as before, or pick an online recipient. */
final class SelfDeliveryChoiceScreen extends Screen {
    private final List<ElasticNetwork.SelfTarget> targets;

    SelfDeliveryChoiceScreen(List<ElasticNetwork.SelfTarget> targets) {
        super(Component.translatable("screen.dimensionworks_transfer.self_delivery.title"));
        this.targets = targets;
    }

    @Override
    protected void init() {
        int panelWidth = Math.min(206, (width - 50) / 2);
        int gap = 14;
        int left = width / 2 - panelWidth - gap / 2;
        int right = width / 2 + gap / 2;
        int top = height / 2 - 8;
        int buttonHeight = 28;
        addRenderableWidget(Button.builder(
            Component.translatable("screen.dimensionworks_transfer.self_delivery.super_jump"),
            button -> {
                ElasticNetwork.chooseSuperJump();
                Minecraft.getInstance().setScreen(null);
            }).bounds(left, top, panelWidth, buttonHeight).build());
        Button send = Button.builder(
            Component.translatable("screen.dimensionworks_transfer.self_delivery.send_to_player"),
            button -> Minecraft.getInstance().setScreen(new SelfDeliveryTargetScreen(this, targets)))
            .bounds(right, top, panelWidth, buttonHeight).build();
        send.active = !targets.isEmpty();
        addRenderableWidget(send);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xB9000508);
        int panelWidth = Math.min(206, (width - 50) / 2);
        int gap = 14;
        int left = width / 2 - panelWidth - gap / 2;
        int right = width / 2 + gap / 2;
        int top = height / 2 - 70;
        drawPanel(graphics, left - 8, top, panelWidth + 16, 114, 0xFF83C957);
        drawPanel(graphics, right - 8, top, panelWidth + 16, 114, 0xFF7EDB8B);
        graphics.drawCenteredString(font, title, width / 2, top - 25, 0xFFE7FFCF);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.choose_action"),
            width / 2, top - 9, 0xFFB7C7B1);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.jump_hint"),
            left + panelWidth / 2, top + 48, 0xFFC7D7BF);
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.player_count", targets.size()),
            right + panelWidth / 2, top + 48, targets.isEmpty() ? 0xFF888888 : 0xFFC7D7BF);
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private static void drawPanel(GuiGraphics graphics, int left, int top, int width, int height, int accent) {
        graphics.fill(left, top, left + width, top + height, 0xDF101A18);
        graphics.fill(left, top, left + width, top + 2, accent);
        graphics.fill(left, top + height - 2, left + width, top + height, 0xFF314334);
    }

    @Override
    public void onClose() {
        ElasticNetwork.cancelSelfDelivery();
        SelfDeliveryClient.finish();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return true; }

    static void drawPlayerFace(GuiGraphics graphics, java.util.UUID uuid, int x, int y, int size) {
        var mc = Minecraft.getInstance();
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(uuid);
        var skin = info == null
            ? net.minecraft.client.resources.DefaultPlayerSkin.get(uuid).texture()
            : info.getSkin().texture();
        graphics.blit(skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        graphics.blit(skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }
}
