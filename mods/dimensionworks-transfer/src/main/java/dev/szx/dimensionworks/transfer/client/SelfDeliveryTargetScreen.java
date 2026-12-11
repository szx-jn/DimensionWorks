package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class SelfDeliveryTargetScreen extends Screen {
    private static final int ROW_HEIGHT = 30;
    private final SelfDeliveryChoiceScreen parent;
    private final List<ElasticNetwork.SelfTarget> targets;
    private int scroll;

    SelfDeliveryTargetScreen(SelfDeliveryChoiceScreen parent, List<ElasticNetwork.SelfTarget> targets) {
        super(Component.translatable("screen.dimensionworks_transfer.self_delivery.players"));
        this.parent = parent;
        this.targets = targets;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF3070C0D);
        graphics.fill(0, 0, width, 34, 0xFF18231D);
        graphics.fill(0, 34, width, 36, 0xFF83C957);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFE7FFCF);
        int visible = Math.max(0, (height - 64) / ROW_HEIGHT);
        int start = Math.min(scroll, Math.max(0, targets.size() - visible));
        int end = Math.min(targets.size(), start + visible);
        for (int i = start; i < end; i++) {
            int row = i - start;
            int y = 44 + row * ROW_HEIGHT;
            boolean hovered = mouseX >= width / 2 - 130 && mouseX <= width / 2 + 130
                && mouseY >= y && mouseY < y + ROW_HEIGHT - 2;
            graphics.fill(width / 2 - 130, y, width / 2 + 130, y + ROW_HEIGHT - 2,
                hovered ? 0xFF354A38 : row % 2 == 0 ? 0xD51B2920 : 0xD5142019);
            SelfDeliveryChoiceScreen.drawPlayerFace(graphics, targets.get(i).uuid(), width / 2 - 121, y + 3, 22);
            graphics.drawString(font, targets.get(i).name(), width / 2 - 92, y + 10, 0xFFE5F0DB);
            graphics.drawString(font, Component.translatable("screen.dimensionworks_transfer.self_delivery.online"),
                width / 2 + 70, y + 10, 0xFF9CCF78);
        }
        if (targets.isEmpty()) {
            graphics.drawCenteredString(font,
                Component.translatable("screen.dimensionworks_transfer.self_delivery.no_players"),
                width / 2, height / 2, 0xFFB4BBAF);
        }
        graphics.drawCenteredString(font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.back"),
            width / 2, height - 18, 0xFFBAC9B3);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= width / 2 - 130 && mouseX <= width / 2 + 130 && mouseY >= 44) {
            int visible = Math.max(0, (height - 64) / ROW_HEIGHT);
            int index = Math.min(scroll, Math.max(0, targets.size() - visible))
                + (int) ((mouseY - 44) / ROW_HEIGHT);
            if (index >= 0 && index < targets.size()
                && (mouseY - 44) % ROW_HEIGHT < ROW_HEIGHT - 2) {
                ElasticNetwork.chooseTarget(targets.get(index).uuid());
                Minecraft.getInstance().setScreen(null);
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalDelta, double verticalDelta) {
        scroll = Math.max(0, Math.min(Math.max(0, targets.size() - 1),
            scroll + (verticalDelta < 0 ? 1 : -1)));
        return true;
    }

    @Override public void onClose() { Minecraft.getInstance().setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
