package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/** Pixel-aligned plates and pictograms shared by the parcel selection and route screens. */
final class ParcelUiDrawing {
    static final int PAPER = 0xFFEDE3C9;
    static final int MUTED = 0xFFADB5A3;
    static final int GREEN = 0xFFA8E477;
    static final int BRASS = 0xFFCDA76B;
    static final int INK = 0xFF0F1514;

    private ParcelUiDrawing() {}

    static void backdrop(GuiGraphics g, int width, int height) {
        g.fill(0, 0, width, height, 0xD009100F);
        for (int i = 0; i < 4; i++) {
            int inset = 4 + i * 6;
            int color = (0x38 - i * 8) << 24 | 0x030605;
            g.fill(inset, inset, width - inset, inset + 2, color);
            g.fill(inset, height - inset - 2, width - inset, height - inset, color);
        }
    }

    static void plate(GuiGraphics g, int x, int y, int width, int height) {
        cutRect(g, x + 3, y + 4, width, height, 0xA0000000);
        cutRect(g, x, y, width, height, 0xFF080C0B);
        cutRect(g, x + 1, y + 1, width - 2, height - 2, 0xFF69503A);
        cutRect(g, x + 2, y + 2, width - 4, height - 4, BRASS);
        cutRect(g, x + 3, y + 3, width - 6, height - 6, 0xFF453A2B);
        cutRect(g, x + 5, y + 5, width - 10, height - 10, 0xFF222B25);
        g.fill(x + 7, y + 7, x + width - 7, y + 8, 0xFF455044);
        g.fill(x + 7, y + height - 8, x + width - 7, y + height - 7, 0xFF101A16);
        rivet(g, x + 8, y + 9);
        rivet(g, x + width - 10, y + 9);
        rivet(g, x + 8, y + height - 11);
        rivet(g, x + width - 10, y + height - 11);
    }

    static void inset(GuiGraphics g, int x, int y, int width, int height, boolean selected, boolean enabled) {
        int edge = !enabled ? 0xFF4F574B : selected ? GREEN : 0xFF7F8766;
        cutRect(g, x, y, width, height, 0xFF080D0A);
        cutRect(g, x + 1, y + 1, width - 2, height - 2, edge);
        cutRect(g, x + 2, y + 2, width - 4, height - 4, selected ? 0xFF304332 : 0xFF263027);
        g.fill(x + 3, y + 3, x + width - 3, y + 4, selected ? 0xFF64855A : 0xFF46543E);
        g.fill(x + 3, y + height - 5, x + width - 3, y + height - 3, 0xFF17231A);
        if (selected && enabled) {
            g.fill(x + 5, y + 6, x + 7, y + height - 6, GREEN);
            g.fill(x + width - 7, y + 6, x + width - 5, y + height - 6, GREEN);
        }
    }

    static void tag(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        int width = font.width(text) + 10;
        g.fill(x, y, x + width, y + 13, 0xFF0C1711);
        g.fill(x, y, x + width, y + 1, color);
        g.fill(x, y + 12, x + width, y + 13, 0xFF3D5139);
        g.drawString(font, text, x + 5, y + 3, color, false);
    }

    static void centered(GuiGraphics g, Font font, Component text, int centerX, int y, int color) {
        g.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    static void wrappedCentered(GuiGraphics g, Font font, Component text, int centerX, int y,
                                int width, int color, int maxLines) {
        var lines = font.split(text, width);
        for (int i = 0; i < Math.min(maxLines, lines.size()); i++) {
            var line = lines.get(i);
            g.drawString(font, line, centerX - font.width(line) / 2, y + i * 10, color, false);
        }
    }

    static void rule(GuiGraphics g, int left, int right, int y) {
        g.fill(left, y, right, y + 1, 0xFF101B15);
        g.fill(left, y + 1, right, y + 2, 0xFF59634B);
    }

    static void springIcon(GuiGraphics g, int centerX, int top, int scale) {
        int x = centerX - 10 * scale;
        int dark = 0xFF31552F;
        int light = 0xFFCEECA4;
        rect(g, x + 9 * scale, top, 2 * scale, 10 * scale, GREEN);
        for (int i = 0; i < 4; i++) {
            rect(g, x + (8 - i) * scale, top + (1 + i) * scale, scale, scale, light);
            rect(g, x + (11 + i) * scale, top + (1 + i) * scale, scale, scale, light);
        }
        rect(g, x + 4 * scale, top + 10 * scale, 12 * scale, 9 * scale, dark);
        rect(g, x + 5 * scale, top + 10 * scale, 10 * scale, 7 * scale, GREEN);
        rect(g, x + 6 * scale, top + 11 * scale, 3 * scale, 2 * scale, light);
        rect(g, x + 9 * scale, top + 10 * scale, 2 * scale, 8 * scale, 0xFF729653);
        for (int i = 0; i < 3; i++) {
            rect(g, x + (i % 2 == 0 ? 6 : 8) * scale, top + (20 + i * 2) * scale,
                7 * scale, scale, i == 2 ? BRASS : light);
        }
        rect(g, x + 3 * scale, top + 26 * scale, 14 * scale, 2 * scale, BRASS);
        rect(g, x + 4 * scale, top + 28 * scale, 12 * scale, scale, 0xFF67543B);
    }

    static void deliveryIcon(GuiGraphics g, int centerX, int top, int scale) {
        int x = centerX - 15 * scale;
        parcelIcon(g, x, top + 12 * scale, scale);
        rect(g, x + 17 * scale, top + 16 * scale, 9 * scale, 2 * scale, GREEN);
        for (int i = 0; i < 4; i++) {
            rect(g, x + (23 + i) * scale, top + (13 + i) * scale, scale, scale, GREEN);
            rect(g, x + (23 + i) * scale, top + (20 - i) * scale, scale, scale, GREEN);
        }
        rect(g, x + 21 * scale, top + 2 * scale, 7 * scale, 7 * scale, 0xFF514D3C);
        rect(g, x + 22 * scale, top + 2 * scale, 5 * scale, 5 * scale, PAPER);
        rect(g, x + 20 * scale, top + 9 * scale, 9 * scale, 2 * scale, GREEN);
        rect(g, x - 2 * scale, top + 26 * scale, 31 * scale, scale, 0xFF5F714C);
        rect(g, x + 3 * scale, top + 28 * scale, 20 * scale, scale, 0xFF384A35);
    }

    static void parcelIcon(GuiGraphics g, int x, int y, int scale) {
        rect(g, x, y, 14 * scale, 12 * scale, 0xFF31522C);
        rect(g, x + scale, y, 12 * scale, 10 * scale, GREEN);
        rect(g, x + 2 * scale, y + scale, 9 * scale, scale, 0xFFE3F5AF);
        rect(g, x + 5 * scale, y, 3 * scale, 10 * scale, 0xFF779A50);
        rect(g, x + 2 * scale, y + 5 * scale, 3 * scale, 3 * scale, PAPER);
        rect(g, x + 2 * scale, y + 11 * scale, 11 * scale, scale, 0xFF182B1C);
    }

    /** A crisp, front-facing parcel portrait that reads like a Minecraft player-head icon. */
    static void parcelFrontIcon(GuiGraphics g, int x, int y, int size) {
        pixel(g, x, y, size, 2, 3, 12, 12, 0xFF080D0A);
        pixel(g, x, y, size, 3, 2, 10, 1, 0xFF080D0A);
        pixel(g, x, y, size, 4, 14, 9, 1, 0xFF080D0A);
        pixel(g, x, y, size, 3, 3, 10, 11, 0xFF31522C);
        pixel(g, x, y, size, 4, 4, 8, 9, 0xFFA8E477);
        pixel(g, x, y, size, 4, 4, 2, 8, 0xFFD6F2A6);
        pixel(g, x, y, size, 6, 4, 1, 1, 0xFFF0FFD2);
        pixel(g, x, y, size, 12, 4, 1, 9, 0xFF678E4B);
        pixel(g, x, y, size, 4, 12, 9, 1, 0xFF739B4B);

        // The crossed elastic straps and bright clasp are the parcel's front-view signature.
        pixel(g, x, y, size, 7, 3, 3, 12, 0xFF3C6736);
        pixel(g, x, y, size, 8, 3, 1, 12, 0xFFC8EE91);
        pixel(g, x, y, size, 3, 8, 11, 3, 0xFF3C6736);
        pixel(g, x, y, size, 3, 9, 11, 1, 0xFFC8EE91);
        pixel(g, x, y, size, 7, 8, 3, 3, 0xFF23432A);
        pixel(g, x, y, size, 8, 9, 1, 1, 0xFFFFD982);
        pixel(g, x, y, size, 5, 5, 1, 1, 0xFFEEFFD0);
        pixel(g, x, y, size, 11, 5, 1, 1, 0xFF91C86F);
        pixel(g, x, y, size, 5, 11, 1, 1, 0xFF91C86F);
        pixel(g, x, y, size, 11, 11, 1, 1, 0xFF416B36);
    }

    static void arrow(GuiGraphics g, int x, int y, boolean right, int color) {
        for (int row = 0; row < 7; row++) {
            int inset = Math.abs(row - 3);
            int pixelX = right ? x + 3 - inset : x + inset;
            g.fill(pixelX, y + row, pixelX + 2, y + row + 1, color);
        }
    }

    static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, .9f));
    }

    static Component text(String key, Object... args) {
        return Component.translatable("screen.dimensionworks_transfer.self_delivery." + key, args);
    }

    private static void rivet(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, 0xFF101713);
        g.fill(x, y, x + 2, y + 1, 0xFFDDD0A2);
        g.fill(x, y + 1, x + 1, y + 2, 0xFFB7A572);
    }

    private static void cutRect(GuiGraphics g, int x, int y, int width, int height, int color) {
        g.fill(x + 2, y, x + width - 2, y + height, color);
        g.fill(x, y + 2, x + width, y + height - 2, color);
    }

    private static void rect(GuiGraphics g, int x, int y, int width, int height, int color) {
        g.fill(x, y, x + width, y + height, color);
    }

    private static void pixel(GuiGraphics g, int x, int y, int size,
                              int pixelX, int pixelY, int pixelWidth, int pixelHeight, int color) {
        int left = x + pixelX * size / 16;
        int top = y + pixelY * size / 16;
        int right = x + (pixelX + pixelWidth) * size / 16;
        int bottom = y + (pixelY + pixelHeight) * size / 16;
        g.fill(left, top, Math.max(left + 1, right), Math.max(top + 1, bottom), color);
    }
}
