package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** A self-drawn dispatch ledger with explicit, matching mouse and keyboard row selection. */
final class SelfDeliveryTargetScreen extends Screen {
    private static final int ROW_HEIGHT = 34;
    private final SelfDeliveryChoiceScreen parent;
    private final List<ElasticNetwork.SelfTarget> targets;
    private int scroll;
    private int selected;

    SelfDeliveryTargetScreen(SelfDeliveryChoiceScreen parent, List<ElasticNetwork.SelfTarget> targets) {
        super(ParcelUiDrawing.text("players"));
        this.parent = parent;
        this.targets = List.copyOf(targets);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Layout box = layout();
        clampScroll(box);
        ParcelUiDrawing.backdrop(g, width, height);
        ParcelUiDrawing.plate(g, box.x, box.y, box.width, box.height);
        ParcelUiDrawing.centered(g, font, title, width / 2, box.y + 15, ParcelUiDrawing.PAPER);
        ParcelUiDrawing.centered(g, font, ParcelUiDrawing.text("target_hint"),
            width / 2, box.y + 30, ParcelUiDrawing.MUTED);
        ParcelUiDrawing.rule(g, box.x + 14, box.x + box.width - 14, box.y + 45);
        int left = box.x + 14;
        int right = box.x + box.width - 24;
        int top = box.y + 54;
        g.enableScissor(left, top, right, top + box.visibleRows * ROW_HEIGHT);
        for (int row = 0; row < box.visibleRows && scroll + row < targets.size(); row++) {
            int index = scroll + row;
            int y = top + row * ROW_HEIGHT;
            var target = targets.get(index);
            ParcelUiDrawing.inset(g, left, y, right - left, ROW_HEIGHT - 3, index == selected, true);
            g.fill(left + 10, y + 4, left + 34, y + 28, 0xFF0B100C);
            SelfDeliveryChoiceScreen.drawPlayerFace(g, target.uuid(), left + 11, y + 5, 22);
            int onlineWidth = font.width(ParcelUiDrawing.text("online"));
            int nameWidth = right - left - 83 - onlineWidth;
            String name = font.plainSubstrByWidth(target.name(), Math.max(12, nameWidth));
            if (!name.equals(target.name())) name = font.plainSubstrByWidth(name, Math.max(6, nameWidth - 6)) + "…";
            g.drawString(font, name, left + 43, y + 7, ParcelUiDrawing.PAPER, false);
            g.drawString(font, ParcelUiDrawing.text("recipient"), left + 43, y + 19, ParcelUiDrawing.MUTED, false);
            g.fill(right - onlineWidth - 21, y + 12, right - onlineWidth - 18, y + 15, ParcelUiDrawing.GREEN);
            g.drawString(font, ParcelUiDrawing.text("online"), right - onlineWidth - 13, y + 10,
                ParcelUiDrawing.GREEN, false);
        }
        g.disableScissor();
        if (targets.isEmpty()) {
            ParcelUiDrawing.wrappedCentered(g, font, ParcelUiDrawing.text("no_players"),
                width / 2, top + 15, box.width - 40, ParcelUiDrawing.MUTED, 2);
        }
        drawScrollBar(g, box, top);
        int footer = box.y + box.height - 30;
        boolean backHover = mouseX >= box.x + 14 && mouseX < box.x + 87
            && mouseY >= footer - 2 && mouseY < footer + 16;
        g.fill(box.x + 14, footer - 2, box.x + 87, footer + 16, backHover ? 0xFF46543B : 0xFF18271D);
        ParcelUiDrawing.arrow(g, box.x + 20, footer + 3, false, ParcelUiDrawing.BRASS);
        g.drawString(font, ParcelUiDrawing.text("back_short"), box.x + 31, footer + 3, ParcelUiDrawing.PAPER, false);
        var controls = ParcelUiDrawing.text("target_controls");
        g.drawString(font, controls, box.x + box.width - font.width(controls) - 16,
            footer + 3, ParcelUiDrawing.MUTED, false);
        g.flush();
    }

    private void drawScrollBar(GuiGraphics g, Layout box, int top) {
        int x = box.x + box.width - 18;
        int trackHeight = box.visibleRows * ROW_HEIGHT - 3;
        g.fill(x, top, x + 4, top + trackHeight, 0xFF101A15);
        if (targets.size() <= box.visibleRows) return;
        int thumbHeight = Math.max(12, trackHeight * box.visibleRows / targets.size());
        int thumbY = top + (trackHeight - thumbHeight) * scroll / (targets.size() - box.visibleRows);
        g.fill(x, thumbY, x + 4, thumbY + thumbHeight, ParcelUiDrawing.BRASS);
        g.fill(x, thumbY, x + 1, thumbY + thumbHeight, 0xFFE4CF98);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        int index = targetAt(mouseX, mouseY);
        if (index >= 0) selected = index;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        Layout box = layout();
        int footer = box.y + box.height - 30;
        if (mouseX >= box.x + 14 && mouseX < box.x + 87 && mouseY >= footer - 2 && mouseY < footer + 16) {
            ParcelUiDrawing.click();
            onClose();
            return true;
        }
        int index = targetAt(mouseX, mouseY);
        if (index < 0) return false;
        selected = index;
        activate();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalDelta, double verticalDelta) {
        if (verticalDelta == 0) return false;
        Layout box = layout();
        scroll = Mth.clamp(scroll + (verticalDelta < 0 ? 1 : -1), 0, Math.max(0, targets.size() - box.visibleRows));
        selected = Mth.clamp(selected, scroll,
            Math.max(scroll, Math.min(targets.size() - 1, scroll + box.visibleRows - 1)));
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        int direction = switch (keyCode) {
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> -1;
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_TAB -> 1;
            case GLFW.GLFW_KEY_PAGE_UP -> -layout().visibleRows;
            case GLFW.GLFW_KEY_PAGE_DOWN -> layout().visibleRows;
            default -> 0;
        };
        if (direction != 0) {
            selected = Mth.clamp(selected + direction, 0, Math.max(0, targets.size() - 1));
            keepSelectionVisible();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER || keyCode == GLFW.GLFW_KEY_SPACE) {
            activate();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void activate() {
        if (targets.isEmpty()) return;
        ParcelUiDrawing.click();
        if (SelfDeliveryClient.isDemo()) return;
        ElasticNetwork.chooseTarget(targets.get(selected).uuid());
        Minecraft.getInstance().setScreen(null);
    }

    private int targetAt(double mouseX, double mouseY) {
        Layout box = layout();
        int top = box.y + 54;
        if (mouseX < box.x + 14 || mouseX >= box.x + box.width - 24
            || mouseY < top || mouseY >= top + box.visibleRows * ROW_HEIGHT) return -1;
        int row = (int) (mouseY - top) / ROW_HEIGHT;
        if ((mouseY - top) % ROW_HEIGHT >= ROW_HEIGHT - 3) return -1;
        int index = scroll + row;
        return index < targets.size() ? index : -1;
    }

    private Layout layout() {
        int panelWidth = Math.min(390, width - 20);
        int panelHeight = Math.min(296, height - 12);
        int visibleRows = Math.max(1, (panelHeight - 96) / ROW_HEIGHT);
        return new Layout((width - panelWidth) / 2, (height - panelHeight) / 2,
            panelWidth, panelHeight, visibleRows);
    }

    private void clampScroll(Layout box) {
        scroll = Mth.clamp(scroll, 0, Math.max(0, targets.size() - box.visibleRows));
    }

    private void keepSelectionVisible() {
        Layout box = layout();
        if (selected < scroll) scroll = selected;
        if (selected >= scroll + box.visibleRows) scroll = selected - box.visibleRows + 1;
        clampScroll(box);
    }

    @Override public void onClose() { Minecraft.getInstance().setScreen(parent); }
    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {}
    @Override public boolean isPauseScreen() { return false; }

    private record Layout(int x, int y, int width, int height, int visibleRows) {}
}
