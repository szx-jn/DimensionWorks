package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** Full-charge dispatch plate. Rendering and hit testing share the same pixel-aligned layout. */
final class SelfDeliveryChoiceScreen extends Screen {
    private final List<ElasticNetwork.SelfTarget> targets;
    private int selected;

    SelfDeliveryChoiceScreen(List<ElasticNetwork.SelfTarget> targets) {
        super(ParcelUiDrawing.text("title"));
        this.targets = List.copyOf(targets);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Layout box = layout();
        ParcelUiDrawing.backdrop(g, width, height);
        ParcelUiDrawing.plate(g, box.x, box.y, box.width, box.height);
        ParcelUiDrawing.centered(g, font, title, width / 2, box.y + 15, ParcelUiDrawing.PAPER);
        ParcelUiDrawing.centered(g, font, ParcelUiDrawing.text("choose_action"),
            width / 2, box.y + 30, ParcelUiDrawing.MUTED);
        drawCard(g, box, 0);
        drawCard(g, box, 1);
        ParcelUiDrawing.centered(g, font, ParcelUiDrawing.text("choice_controls"),
            width / 2, box.y + box.height - 19, ParcelUiDrawing.MUTED);
        g.flush();
        // Screen.render draws a blurred background before native widgets. Everything here is
        // self-drawn, so invoking it after the lettering would blur our already completed UI.
    }

    private void drawCard(GuiGraphics g, Layout box, int index) {
        int x = box.x + 14 + index * (box.cardWidth + 10);
        int y = box.y + 49;
        int cardHeight = box.height - 82;
        int center = x + box.cardWidth / 2;
        boolean enabled = index == 0 || !targets.isEmpty();
        ParcelUiDrawing.inset(g, x, y, box.cardWidth, cardHeight, selected == index, enabled);
        g.drawString(font, index == 0 ? "01" : "02", x + 10, y + 9, ParcelUiDrawing.MUTED, false);
        var badge = index == 0 ? ParcelUiDrawing.text("power_badge")
            : ParcelUiDrawing.text("player_count", targets.size());
        int badgeWidth = font.width(badge) + 10;
        ParcelUiDrawing.tag(g, font, badge, x + box.cardWidth - badgeWidth - 8, y + 6,
            enabled ? ParcelUiDrawing.GREEN : ParcelUiDrawing.MUTED);
        int iconScale = cardHeight >= 143 ? 2 : 1;
        int iconTop = y + 26;
        if (index == 0) ParcelUiDrawing.springIcon(g, center, iconTop, iconScale);
        else ParcelUiDrawing.deliveryIcon(g, center, iconTop, iconScale);
        int labelY = y + (iconScale == 2 ? 91 : 61);
        ParcelUiDrawing.wrappedCentered(g, font,
            ParcelUiDrawing.text(index == 0 ? "super_jump" : "send_to_player"),
            center, labelY, box.cardWidth - 20,
            enabled ? ParcelUiDrawing.PAPER : ParcelUiDrawing.MUTED, 2);
        int hintY = labelY + 27;
        if (hintY + 19 < y + cardHeight) {
            ParcelUiDrawing.wrappedCentered(g, font,
                ParcelUiDrawing.text(index == 0 ? "jump_hint" : enabled ? "send_hint" : "no_players"),
                center, hintY, box.cardWidth - 24, ParcelUiDrawing.MUTED, 2);
        }
        if (selected == index && enabled) {
            int markerY = y + cardHeight - 10;
            g.fill(center - 12, markerY, center + 12, markerY + 2, ParcelUiDrawing.GREEN);
            g.fill(center - 7, markerY + 3, center + 7, markerY + 4, 0xFF698654);
        }
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        int card = cardAt(mouseX, mouseY);
        if (card >= 0) selected = card;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int card = cardAt(mouseX, mouseY);
        if (button == 0 && card >= 0) {
            selected = card;
            activate();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_A) {
            selected = 0;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_RIGHT || keyCode == GLFW.GLFW_KEY_D) {
            selected = 1;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_TAB) {
            selected = 1 - selected;
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            activate();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void activate() {
        if (selected == 1 && targets.isEmpty()) return;
        ParcelUiDrawing.click();
        if (selected == 0) {
            if (SelfDeliveryClient.isDemo()) return;
            ElasticNetwork.chooseSuperJump();
            Minecraft.getInstance().setScreen(null);
        } else {
            Minecraft.getInstance().setScreen(new SelfDeliveryTargetScreen(this, targets));
        }
    }

    private int cardAt(double mouseX, double mouseY) {
        Layout box = layout();
        int top = box.y + 49;
        if (mouseY < top || mouseY >= box.y + box.height - 33) return -1;
        for (int index = 0; index < 2; index++) {
            int left = box.x + 14 + index * (box.cardWidth + 10);
            if (mouseX >= left && mouseX < left + box.cardWidth) return index;
        }
        return -1;
    }

    private Layout layout() {
        int panelWidth = Math.min(436, width - 20);
        int panelHeight = Math.min(252, height - 12);
        return new Layout((width - panelWidth) / 2, (height - panelHeight) / 2,
            panelWidth, panelHeight, (panelWidth - 38) / 2);
    }

    @Override
    public void onClose() {
        if (!SelfDeliveryClient.isDemo()) ElasticNetwork.cancelSelfDelivery();
        SelfDeliveryClient.finish();
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return true; }

    static void drawPlayerFace(GuiGraphics graphics, UUID uuid, int x, int y, int size) {
        var mc = Minecraft.getInstance();
        var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(uuid);
        var skin = info == null
            ? net.minecraft.client.resources.DefaultPlayerSkin.get(uuid).texture()
            : info.getSkin().texture();
        graphics.blit(skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        graphics.blit(skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    private record Layout(int x, int y, int width, int height, int cardWidth) {}
}
