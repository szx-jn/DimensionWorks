package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.bus.api.SubscribeEvent;

@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TutorialOverlay {
    private static final int SHADE = 0xA0000810;
    private static final int ACCENT = 0x0055D7F0;
    private static final int CARD_MAX_WIDTH = 280;
    private static int frame;
    private static boolean locked;

    private TutorialOverlay() {}

    public static void setLocked(boolean value) {
        locked = value;
    }

    public static boolean isLocked() {
        return locked;
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (!locked || client.player == null) {
            return;
        }

        // RenderGuiEvent.Post is emitted once after the complete GUI, unlike per-layer callbacks.
        frame++;
        GuiGraphics graphics = event.getGuiGraphics();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        if (width <= 0 || height <= 0) {
            return;
        }

        int selected = client.player.getInventory().selected;
        int focusCenterX = width / 2 - 80 + selected * 20;
        int focusCenterY = height - 11;
        int focusLeft = clamp(focusCenterX - 15, 0, width);
        int focusRight = clamp(focusCenterX + 15, 0, width);
        int focusTop = clamp(focusCenterY - 14, 0, height);
        int focusBottom = clamp(focusCenterY + 14, 0, height);

        // Leave the selected hotbar slot undimmed so the held Dimension Key stays visible.
        if (focusTop > 0) {
            graphics.fill(0, 0, width, focusTop, SHADE);
        }
        if (focusLeft > 0 && focusBottom > focusTop) {
            graphics.fill(0, focusTop, focusLeft, focusBottom, SHADE);
        }
        if (focusRight < width && focusBottom > focusTop) {
            graphics.fill(focusRight, focusTop, width, focusBottom, SHADE);
        }
        if (focusBottom < height) {
            graphics.fill(0, focusBottom, width, height, SHADE);
        }

        int pulseAlpha = 105 + (int) (65 * (0.5 + 0.5 * Math.sin(frame * 0.12)));
        drawBorder(graphics, focusLeft - 3, focusTop - 3, focusRight + 3, focusBottom + 3, 1,
            (pulseAlpha / 3 << 24) | ACCENT);
        drawBorder(graphics, focusLeft - 1, focusTop - 1, focusRight + 1, focusBottom + 1, 2,
            (pulseAlpha << 24) | ACCENT);
        drawBorder(graphics, focusLeft, focusTop, focusRight, focusBottom, 1, 0xEFFFFFFF);

        drawInstructionCard(graphics, client, width, height, focusTop);
    }

    private static void drawInstructionCard(GuiGraphics graphics, Minecraft client, int screenWidth,
                                            int screenHeight, int focusTop) {
        int cardWidth = Math.max(1, Math.min(CARD_MAX_WIDTH, screenWidth - 16));
        int padding = Math.min(10, Math.max(4, cardWidth / 16));
        int contentWidth = Math.max(1, cardWidth - padding * 2);

        var title = Component.translatable("message.dimensionworks_transfer.tutorial_title")
            .withStyle(ChatFormatting.WHITE);
        var rightClick = Component.translatable("key.mouse.right")
            .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        var action = Component.translatable("message.dimensionworks_transfer.tutorial_action")
            .withStyle(ChatFormatting.GRAY);
        var titleLines = client.font.split(title, contentWidth);
        var actionLines = client.font.split(action, contentWidth);

        int titleLineHeight = 10;
        int actionLineHeight = 9;
        int cardHeight = padding * 2 + titleLines.size() * titleLineHeight + 3
            + 15 + actionLines.size() * actionLineHeight;
        int cardX = Math.max(0, (screenWidth - cardWidth) / 2);
        int cardY = Math.min(8, Math.max(2, focusTop - cardHeight - 7));
        if (cardY + cardHeight > screenHeight) {
            cardY = Math.max(0, screenHeight - cardHeight);
        }

        graphics.fill(cardX, cardY, cardX + cardWidth, cardY + cardHeight, 0xE8172634);
        drawBorder(graphics, cardX, cardY, cardX + cardWidth, cardY + cardHeight, 1, 0xB855D7F0);
        graphics.fill(cardX + 1, cardY + 1, cardX + cardWidth - 1, cardY + 3, 0xFF55D7F0);

        int textX = cardX + padding;
        int textY = cardY + padding + 2;
        for (var line : titleLines) {
            graphics.drawString(client.font, line, textX, textY, 0xFFFFFFFF, false);
            textY += titleLineHeight;
        }

        textY += 3;
        int keyWidth = client.font.width(rightClick);
        int keyChipWidth = Math.min(contentWidth, keyWidth + 12);
        graphics.fill(textX - 2, textY - 1, textX - 2 + keyChipWidth, textY + 11, 0xB0307182);
        graphics.drawString(client.font, rightClick, textX + 4, textY, 0xFFFFFFFF, false);
        textY += 15;

        for (var line : actionLines) {
            graphics.drawString(client.font, line, textX, textY, 0xFFCFD7DE, false);
            textY += actionLineHeight;
        }
    }

    private static void drawBorder(GuiGraphics graphics, int left, int top, int right, int bottom,
                                   int thickness, int color) {
        if (right <= left || bottom <= top || thickness <= 0) {
            return;
        }
        graphics.fill(left, top, right, Math.min(bottom, top + thickness), color);
        graphics.fill(left, Math.max(top, bottom - thickness), right, bottom, color);
        graphics.fill(left, top, Math.min(right, left + thickness), bottom, color);
        graphics.fill(Math.max(left, right - thickness), top, right, bottom, color);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
