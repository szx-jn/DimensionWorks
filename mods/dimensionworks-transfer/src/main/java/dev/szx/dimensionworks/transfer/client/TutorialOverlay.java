package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.tutorial.TutorialPresentationFlow;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.util.FormattedCharSequence;

@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TutorialOverlay {
    private enum Display {
        HIDDEN,
        SYNCING,
        STORY,
        WAITING_FOR_ACK,
        KEY_PROMPT
    }

    private static final String[] SCENE_KEYS = {
        "archive",
        "network",
        "relay",
        "credential"
    };
    private static final int[] SCENE_ACCENTS = {
        0xFFE6B65C,
        0xFF57D8CF,
        0xFF5EC8F2,
        0xFFE6B65C
    };
    private static final long ACK_RETRY_MILLIS = 1_000;
    private static boolean locked;
    private static Display display = Display.HIDDEN;
    private static long storyStartedAt;
    private static long nextAckAt;

    private TutorialOverlay() {
    }

    public static void setLocked(boolean value) {
        locked = value;
        if (!value) {
            display = Display.HIDDEN;
            return;
        }
        if (display == Display.HIDDEN) {
            display = Display.SYNCING;
        }
    }

    public static boolean isLocked() {
        return locked;
    }

    public static void setPresentation(int stage) {
        if (!locked) {
            return;
        }
        switch (stage) {
            case TutorialPresentationFlow.STORY -> {
                if (display != Display.STORY && display != Display.WAITING_FOR_ACK) {
                    storyStartedAt = Util.getMillis();
                    display = Display.STORY;
                }
            }
            case TutorialPresentationFlow.KEY_PROMPT -> display = Display.KEY_PROMPT;
            default -> throw new IllegalArgumentException("Invalid tutorial presentation stage: " + stage);
        }
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!locked || (display != Display.STORY && display != Display.WAITING_FOR_ACK)) {
            return;
        }

        long now = Util.getMillis();
        if (display == Display.STORY
            && now - storyStartedAt >= TutorialPresentationFlow.STORY_DURATION_MILLIS) {
            display = Display.WAITING_FOR_ACK;
            nextAckAt = 0;
        }
        if (display == Display.WAITING_FOR_ACK && now >= nextAckAt) {
            TransferNetwork.completeTutorialPresentation();
            nextAckAt = now + ACK_RETRY_MILLIS;
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        if (!locked || display == Display.HIDDEN || display == Display.SYNCING
            || Minecraft.getInstance().player == null) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        if (display == Display.KEY_PROMPT) {
            renderKeyPrompt(graphics);
        } else {
            long elapsed = Math.min(TutorialPresentationFlow.STORY_DURATION_MILLIS - 1,
                Math.max(0, Util.getMillis() - storyStartedAt));
            renderStory(graphics, elapsed, display == Display.WAITING_FOR_ACK);
        }
    }

    private static void renderStory(GuiGraphics graphics, long elapsed, boolean waiting) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Font font = Minecraft.getInstance().font;
        int scene = Math.min(TutorialPresentationFlow.SCENE_COUNT - 1,
            TutorialPresentationFlow.sceneAt(elapsed));
        double fade = waiting ? 1 : TutorialPresentationFlow.sceneOpacity(elapsed);
        int accent = SCENE_ACCENTS[scene];

        graphics.fill(0, 0, width, height, 0xE8070C16);
        int bandHeight = Math.max(24, height / 11);
        graphics.fill(0, 0, width, bandHeight, 0xFF070A11);
        graphics.fill(0, height - bandHeight, width, height, 0xFF070A11);
        graphics.fill(0, bandHeight, 3, height - bandHeight, accent);
        graphics.fill(3, bandHeight, 4, height - bandHeight, 0xFF263342);
        graphics.fill(0, bandHeight - 2, width, bandHeight, accent);
        graphics.fill(0, height - bandHeight, width, height - bandHeight + 2, accent);

        int margin = Math.max(12, width / 28);
        graphics.drawString(font,
            Component.translatable("message.dimensionworks_transfer.tutorial_archive_label"),
            margin, Math.max(8, bandHeight / 2 - font.lineHeight / 2), accent, false);
        graphics.drawString(font,
            Component.translatable("message.dimensionworks_transfer.tutorial_scene_counter", scene + 1,
                TutorialPresentationFlow.SCENE_COUNT),
            width - margin - font.width(Component.translatable(
                "message.dimensionworks_transfer.tutorial_scene_counter", scene + 1,
                TutorialPresentationFlow.SCENE_COUNT)),
            Math.max(8, bandHeight / 2 - font.lineHeight / 2), 0xFF9EABBD, false);

        drawSignalDiagram(graphics, width / 2, height / 4, Math.min(46, Math.max(20, width / 18)),
            Util.getMillis(), scene, accent);

        int contentWidth = Math.max(96, Math.min(width - 2 * margin - 12, 620));
        int titleY = Math.max(bandHeight + 22, height / 2 - 25);
        Component title = Component.translatable(
            "message.dimensionworks_transfer.tutorial_scene_" + SCENE_KEYS[scene] + "_title");
        int titleLines = drawCenteredLines(graphics, font, title, width / 2, titleY, contentWidth, accent);
        Component body = Component.translatable(
            "message.dimensionworks_transfer.tutorial_scene_" + SCENE_KEYS[scene] + "_body");
        int bodyY = titleY + titleLines * (font.lineHeight + 2) + 14;
        drawCenteredLines(graphics, font, body, width / 2, bodyY, contentWidth, 0xFFE0E7EF);

        int trackWidth = Math.max(64, Math.min(width - 2 * margin, 300));
        int trackLeft = width / 2 - trackWidth / 2;
        int trackY = height - bandHeight / 2 - 1;
        graphics.fill(trackLeft, trackY, trackLeft + trackWidth, trackY + 2, 0xFF27313D);
        double progress = waiting ? 1 : Math.min(1,
            elapsed / (double) TutorialPresentationFlow.STORY_DURATION_MILLIS);
        graphics.fill(trackLeft, trackY, trackLeft + (int) Math.round(trackWidth * progress),
            trackY + 2, accent);

        if (waiting) {
            Component waitingText = Component.translatable(
                "message.dimensionworks_transfer.tutorial_archive_sync");
            graphics.drawCenteredString(font, waitingText, width / 2,
                height - bandHeight + 7, 0xFFB8C6D8);
        } else {
            int alpha = (int) Math.round(255 * Math.max(0, Math.min(1, fade)));
            graphics.fill(0, 0, width, height, (alpha << 24));
        }
        graphics.flush();
    }

    private static int drawCenteredLines(GuiGraphics graphics, Font font, Component text,
                                         int centerX, int startY, int maxWidth, int color) {
        var lines = font.split(text, maxWidth);
        int y = startY;
        for (FormattedCharSequence line : lines) {
            graphics.drawCenteredString(font, line, centerX, y, color);
            y += font.lineHeight + 2;
        }
        return lines.size();
    }

    private static void drawSignalDiagram(GuiGraphics graphics, int centerX, int centerY,
                                          int radius, long now, int scene, int accent) {
        int rotation = (int) (now / 65);
        for (int segment = 0; segment < 48; segment++) {
            double angle = Math.PI * 2 * segment / 48.0 + rotation * 0.012;
            int outerRadius = radius + (segment % 6 == 0 ? 4 : 0);
            int x = centerX + (int) Math.round(Math.cos(angle) * outerRadius);
            int y = centerY + (int) Math.round(Math.sin(angle) * outerRadius);
            int color = segment % 6 == 0 ? 0xFFE6B65C : accent;
            graphics.fill(x - 1, y - 1, x + 2, y + 2, color);
        }

        int core = Math.max(6, radius / 4);
        graphics.fill(centerX - core, centerY - core, centerX + core, centerY + core, 0xFF101D2B);
        graphics.fill(centerX - core + 2, centerY - core + 2,
            centerX + core - 2, centerY + core - 2, accent);
        graphics.fill(centerX - 2, centerY - core - radius / 2,
            centerX + 2, centerY - core, 0xFFE6B65C);
        graphics.fill(centerX - 2, centerY + core,
            centerX + 2, centerY + core + radius / 2, 0xFFE6B65C);

        int side = Math.max(5, radius / 4);
        int leftX = centerX - radius * 2;
        int rightX = centerX + radius * 2;
        graphics.fill(leftX - side, centerY - side, leftX + side, centerY + side, 0xFF233243);
        graphics.fill(leftX - side + 2, centerY - side + 2,
            leftX + side - 2, centerY + side - 2, 0xFF5EC8F2);
        graphics.fill(rightX - side, centerY - side, rightX + side, centerY + side, 0xFF3A2D1B);
        graphics.fill(rightX - side + 2, centerY - side + 2,
            rightX + side - 2, centerY + side - 2, 0xFFE6B65C);
        graphics.fill(leftX + side, centerY - 1, rightX - side, centerY + 1, 0xFF576878);

        if (scene == 2) {
            for (int index = 0; index < 5; index++) {
                int y = centerY - radius - index * 5;
                graphics.fill(centerX + radius + 12, y, centerX + radius + 15, y + 2, 0xFF75D9EE);
            }
        }
    }

    private static void renderKeyPrompt(GuiGraphics graphics) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        Font font = Minecraft.getInstance().font;
        graphics.fill(0, 0, width, height, 0xA6070C16);

        int centerX = width / 2;
        int centerY = height / 2;
        drawSignalDiagram(graphics, centerX, centerY - 78,
            Math.min(35, Math.max(18, width / 24)), Util.getMillis(), 3, 0xFF5EC8F2);

        Component title = Component.translatable("message.dimensionworks_transfer.tutorial_title");
        Component action = Component.translatable("message.dimensionworks_transfer.tutorial_action");
        int maxWidth = Math.max(100, Math.min(width - 28, 540));
        int titleHeight = drawCenteredLines(graphics, font, title, centerX, centerY + 1, maxWidth, 0xFFFFE7B7);
        drawCenteredLines(graphics, font, action, centerX, centerY + 6 + titleHeight * (font.lineHeight + 2),
            maxWidth, 0xFFBFFFEF);
        graphics.fill(centerX - 92, centerY - 8, centerX + 92, centerY - 6, 0xFF57D8CF);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        setLocked(false);
        dev.szx.dimensionworks.transfer.dispatch.DispatchScreen.tutorial(false);
    }
}
