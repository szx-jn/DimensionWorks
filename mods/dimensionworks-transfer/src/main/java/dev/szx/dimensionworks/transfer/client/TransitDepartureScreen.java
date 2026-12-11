package dev.szx.dimensionworks.transfer.client;

import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Keeps the source-world tear on screen until the destination loading page has rendered. */
final class TransitDepartureScreen extends Screen {
    private final long openedAt = Util.getMillis();
    private long loadingPageRenderedAt = -1;
    private boolean departureSent;

    TransitDepartureScreen() {
        super(Component.translatable("screen.dimensionworks_transfer.dispatch"));
    }

    @Override
    public void tick() {
        super.tick();
        if (!departureSent && loadingPageRenderedAt >= 0
            && Util.getMillis() - loadingPageRenderedAt >= FlightMotion.PRELOAD_PAGE_VISIBLE_MILLIS) {
            departureSent = true;
            TransferNetwork.flightDepartureReady();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        long elapsed = Math.max(0, now - openedAt);
        TransitFlightScreen.renderLoadingFrame(graphics, now, 0);
        if (elapsed < FlightMotion.SPACE_RUPTURE_MILLIS) {
            renderRupture(graphics, FlightMotion.progress(elapsed, FlightMotion.SPACE_RUPTURE_MILLIS));
        } else if (loadingPageRenderedAt < 0) {
            loadingPageRenderedAt = now;
        }
    }

    private void renderRupture(GuiGraphics graphics, double progress) {
        double reveal = FlightMotion.smooth(progress);
        graphics.setColor(1, 1, 1, (float) (1 - reveal));
        CinematicSnapshot.draw(graphics, width, height);
        graphics.setColor(1, 1, 1, 1);

        int centerX = width / 2;
        int centerY = height / 2;
        int color = TransitSequence.orbColor();
        int span = Math.max(width, height);
        int opening = Math.max(2, (int) (span * 0.9 * reveal));
        int shadowAlpha = (int) (0xA0 * (1 - reveal * 0.35));
        graphics.fill(centerX - opening / 2, 0, centerX + opening / 2, height,
            shadowAlpha << 24 | 0x030711);

        int crackLength = (int) (height * (0.14 + 0.86 * reveal));
        int previousX = centerX;
        for (int segment = 0; segment < 36; segment++) {
            int y0 = centerY - crackLength / 2 + crackLength * segment / 36;
            int y1 = centerY - crackLength / 2 + crackLength * (segment + 1) / 36;
            int jitter = (int) (Math.sin(segment * 2.73 + openedAt * 0.001) * (3 + 9 * reveal));
            int nextX = centerX + jitter;
            int alpha = (int) (0xA0 * reveal);
            graphics.fill(Math.min(previousX, nextX) - 2, y0, Math.max(previousX, nextX) + 3, y1 + 1,
                alpha << 24 | color);
            graphics.fill(nextX - 1, y0, nextX + 2, y1 + 1, (int) (0xE0 * reveal) << 24 | 0xE9FAFF);
            previousX = nextX;
        }

        double rayLength = span * (0.08 + 0.67 * reveal);
        for (int ray = 0; ray < 32; ray++) {
            double angle = Math.PI * 2 * ray / 32.0 + 0.08;
            double length = rayLength * (0.45 + (ray % 5) * 0.13);
            drawRay(graphics, centerX, centerY, Math.cos(angle) * length, Math.sin(angle) * length,
                1 + (ray % 3), (int) (0x30 + 0x90 * reveal) << 24 | color);
        }
        drawRing(graphics, centerX, centerY, (int) (24 + 140 * reveal), (int) (42 + 170 * reveal),
            (float) (openedAt * 0.001), (int) (0x65 * reveal) << 24 | color);
        drawRing(graphics, centerX, centerY, (int) (16 + 96 * reveal), (int) (28 + 118 * reveal),
            (float) (-openedAt * 0.0014), (int) (0x8A * reveal) << 24 | 0xE8F8FF);
        graphics.fill(0, 0, width, 2, (int) (0x90 * reveal) << 24 | color);
        graphics.fill(0, height - 2, width, height, (int) (0x90 * reveal) << 24 | color);
    }

    private static void drawRing(GuiGraphics graphics, int centerX, int centerY,
                                 int radiusX, int radiusY, float rotation, int color) {
        for (int segment = 0; segment < 40; segment++) {
            double a0 = rotation + Math.PI * 2 * segment / 40.0;
            double a1 = rotation + Math.PI * 2 * (segment + 1) / 40.0;
            drawRay(graphics, centerX + Math.cos(a0) * radiusX, centerY + Math.sin(a0) * radiusY,
                (Math.cos(a1) - Math.cos(a0)) * radiusX,
                (Math.sin(a1) - Math.sin(a0)) * radiusY, 2, color);
        }
    }

    private static void drawRay(GuiGraphics graphics, double startX, double startY,
                                double dx, double dy, int thickness, int color) {
        double length = Math.hypot(dx, dy);
        if (length < 1) return;
        graphics.pose().pushPose();
        graphics.pose().translate(startX + dx / 2, startY + dy / 2, 0);
        graphics.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        graphics.fill((int) (-length / 2), -thickness / 2, (int) (length / 2),
            (thickness + 1) / 2, color);
        graphics.pose().popPose();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        CinematicSnapshot.release();
    }
}
