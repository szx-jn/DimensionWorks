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
        int shadowAlpha = (int) (0x28 + 0xA8 * reveal);
        graphics.fill(0, 0, width, height, shadowAlpha << 24 | 0x020816);

        double time = (Util.getMillis() - openedAt) * 0.001;
        int radiusX = (int) (span * 0.58 * reveal);
        int radiusY = (int) (height * 0.39 * reveal);
        if (radiusX > 4 && radiusY > 4) {
            drawRing(graphics, centerX, centerY, radiusX, radiusY, (float) (time * 0.16),
                (int) (0x70 * reveal) << 24 | color);
            drawSegmentedRing(graphics, centerX, centerY, (int) (radiusX * 0.78),
                (int) (radiusY * 0.83), (float) (-time * 0.34), (int) (0xB0 * reveal) << 24 | 0xE9FAFF);
            drawSegmentedRing(graphics, centerX, centerY, (int) (radiusX * 1.07),
                (int) (radiusY * 1.08), (float) (time * 0.26), (int) (0x78 * reveal) << 24 | color);
        }
        drawStarfield(graphics, centerX, centerY, radiusX, radiusY, reveal, time);
        drawScanlineGlitches(graphics, centerY, reveal, time, color);
    }

    private static void drawSegmentedRing(GuiGraphics graphics, int centerX, int centerY,
                                          int radiusX, int radiusY, float rotation, int color) {
        for (int segment = 0; segment < 64; segment++) {
            if (segment % 4 == 3) continue;
            double a0 = rotation + Math.PI * 2 * segment / 64.0;
            double a1 = rotation + Math.PI * 2 * (segment + 1) / 64.0;
            drawRay(graphics, centerX + Math.cos(a0) * radiusX, centerY + Math.sin(a0) * radiusY,
                (Math.cos(a1) - Math.cos(a0)) * radiusX,
                (Math.sin(a1) - Math.sin(a0)) * radiusY, 2, color);
        }
    }

    private void drawStarfield(GuiGraphics graphics, int centerX, int centerY,
                               int radiusX, int radiusY, double reveal, double time) {
        for (int star = 0; star < 96; star++) {
            double seed = star * 2.399963229728653;
            double radial = Math.sqrt(((star * 47) % 97) / 97.0);
            double x = Math.cos(seed + time * 0.08) * radiusX * radial;
            double y = Math.sin(seed + time * 0.08) * radiusY * radial;
            int size = star % 11 == 0 ? 2 : 1;
            int alpha = (int) ((0x35 + 0xC0 * (0.5 + 0.5 * Math.sin(time * 2 + star))) * reveal);
            graphics.fill(centerX + (int) x, centerY + (int) y,
                centerX + (int) x + size, centerY + (int) y + size, alpha << 24 | 0xDAF6FF);
        }
    }

    private void drawScanlineGlitches(GuiGraphics graphics, int centerY,
                                      double reveal, double time, int color) {
        if (reveal < 0.08) return;
        for (int band = 0; band < 7; band++) {
            double wave = Math.sin(time * 6.5 + band * 2.17);
            int y = centerY + (int) (wave * height * (0.08 + band * 0.035));
            int width = (int) (this.width * (0.04 + ((band * 37) % 31) / 100.0));
            int x = (int) ((this.width - width) * ((Math.sin(time * 4.2 + band * 3.1) + 1) * 0.5));
            int alpha = (int) (0x1C * reveal);
            graphics.fill(x, y, x + width, y + 1 + band % 3, alpha << 24 | color);
        }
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
