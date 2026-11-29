package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Dispatch journey overlay that retains vanilla's terrain-ready predicate and screen lifecycle. */
public final class TransitFlightScreen extends net.minecraft.client.gui.screens.ReceivingLevelScreen {
    private final BooleanSupplier levelReady;
    private final long openedAt = System.currentTimeMillis();
    private static final long JOURNEY_INTRO_MILLIS = 850;
    private boolean descentStarted;
    private boolean targetReadyShown;
    private int targetReadyTicks;
    private double displayedProgress;

    TransitFlightScreen(BooleanSupplier levelReady, net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason reason) {
        super(levelReady, reason);
        this.levelReady = levelReady;
    }

    @Override
    public void tick() {
        boolean destinationReady = levelReady.getAsBoolean() || TransitSequence.loadingProgress() >= 1;
        if (destinationReady) {
            if (!targetReadyShown) {
                targetReadyShown = true;
                TransitSequence.targetReady();
            } else {
                targetReadyTicks++;
            }
        }
        if (destinationReady && !descentStarted
            && System.currentTimeMillis() - openedAt >= JOURNEY_INTRO_MILLIS
            && targetReadyTicks >= 10) {
            if (!descentStarted) {
                descentStarted = true;
                TransitSequence.beginLanding(Minecraft.getInstance().player.position());
            }
            if (TransitSequence.landingActive()
                && TransitSequence.landingTicks() >= FlightMotion.DESCENT + FlightMotion.SETTLE) {
                TransitSequence.finish();
                Minecraft.getInstance().setScreen(null);
            }
        } else if (System.currentTimeMillis() - openedAt > 60_000) {
            TransitSequence.cancel();
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!descentStarted) {
            graphics.fill(0, 0, width, height, 0xFF000000);
            renderJourney(graphics, partialTick);
            return;
        }
        int fade = (int) (255 * (1 - dev.szx.dimensionworks.transfer.flight.FlightMotion.smooth(
            dev.szx.dimensionworks.transfer.flight.FlightMotion.progress(
                TransitSequence.landingTicks() + partialTick, FlightMotion.DESCENT))));
        graphics.fill(0, 0, width, height, fade << 24);
        TransitSequence.renderBeam(graphics, 0);
    }

    private void renderJourney(GuiGraphics graphics, float partialTick) {
        double loadProgress = TransitSequence.loadingProgress();
        double intro = Math.clamp((System.currentTimeMillis() - openedAt) / (double) JOURNEY_INTRO_MILLIS, 0, 1);
        double introProgress = smooth(intro);
        displayedProgress = Math.max(displayedProgress, loadProgress);

        graphics.fill(0, 0, width, height, 0xFF050912);
        drawBrassFrame(graphics);
        drawStarfield(graphics);

        int centerY = height / 2;
        int imageSize = Math.min(88, Math.max(48, width / 10));
        int imageHeight = imageSize * 82 / 108;
        int left = Math.max(imageSize / 2 + 26, width / 5);
        int right = Math.min(width - imageSize / 2 - 26, width * 4 / 5);
        int imageTop = centerY - imageHeight / 2;
        int orbColor = TransitSequence.orbColor();
        drawDimension(graphics, TransitSequence.sourceDimension(), left - imageSize / 2,
            imageTop, imageSize, imageHeight, 0x9BA6AE, displayedProgress, false);
        drawDimension(graphics, TransitSequence.targetDimension(), right - imageSize / 2,
            imageTop, imageSize, imageHeight, orbColor, displayedProgress, true);
        Component source = dimensionName(TransitSequence.sourceDimension());
        Component target = dimensionName(TransitSequence.targetDimension());
        int labelWidth = Math.max(28, Math.min(140, right - left - 14));
        drawDimensionLabel(graphics, source, left, imageTop + imageHeight + 8, labelWidth);
        drawDimensionLabel(graphics, target, right, imageTop + imageHeight + 8, labelWidth);

        int nameWidth = Math.max(24, (width - 64 - font.width("  →  ")) / 2);
        Component routeTitle = Component.translatable(
            "dispatch.dimensionworks_transfer.transition_title",
            ellipsize(source, nameWidth), ellipsize(target, nameWidth));
        int titleY = Math.max(18, imageTop - 36);
        graphics.drawCenteredString(font, routeTitle, width / 2, titleY, 0xFFFFE9B6);
        graphics.fill(width / 2 - 94, titleY + 12, width / 2 + 94, titleY + 13, 0xFF9E7139);
        graphics.fill(width / 2 - 60, titleY + 14, width / 2 + 60, titleY + 15, 0xFF5D492D);

        int barLeft = left + imageSize / 2 + 5;
        int barRight = right - imageSize / 2 - 5;
        if (barRight < barLeft) barRight = barLeft;
        int barY = centerY;
        drawRouteTrack(graphics, barLeft, barRight, barY);

        int orbX;
        int orbY;
        if (intro < 1) {
            int startX = width / 2;
            int startY = centerY;
            int firstControlX = startX - Math.min(90, width / 10);
            int firstControlY = centerY + Math.min(46, height / 9);
            int secondControlX = barLeft + Math.min(40, width / 18);
            int secondControlY = barY + Math.min(24, height / 18);
            drawIntroArc(graphics, startX, startY, firstControlX, firstControlY,
                secondControlX, secondControlY, barLeft, barY, introProgress, orbColor);
            int[] point = introPoint(startX, startY, firstControlX, firstControlY,
                secondControlX, secondControlY, barLeft, barY, introProgress);
            orbX = point[0];
            orbY = point[1];
        } else {
            orbX = barLeft + (int) Math.round((barRight - barLeft) * displayedProgress);
            orbY = barY;
        }
        int progressX = barLeft + (int) Math.round((barRight - barLeft) * displayedProgress);
        drawRouteProgress(graphics, barLeft, progressX, barY, orbColor);
        drawProgressTrail(graphics, barLeft, barRight, barY, displayedProgress, orbColor);
        drawOrb(graphics, orbX, orbY, partialTick);
        int percent = (int) Math.round(displayedProgress * 100);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2f, barY + imageHeight / 2f + 30, 0);
        graphics.pose().scale(1.65f, 1.65f, 1.0f);
        graphics.drawCenteredString(font,
            Component.translatable("dispatch.dimensionworks_transfer.transition_percent", percent),
            0, 0, 0xFFFFE9B6);
        graphics.pose().popPose();
        drawChunkReadout(graphics, width / 2, barY + imageHeight / 2 + 48);
    }

    private void drawStarfield(GuiGraphics graphics) {
        long time = System.currentTimeMillis();
        for (int i = 0; i < 72; i++) {
            int seed = i * 0x45D9F3B;
            int span = Math.max(1, width - 48);
            int drift = (int) ((time * 35L / 1000L) % span);
            int x = Math.floorMod((seed ^ (seed >>> 13)) - drift, span) + 24;
            int y = Math.floorMod(seed * 31 ^ (seed >>> 7), Math.max(1, height - 48)) + 24;
            int twinkle = (int) Math.floorMod(time / 240L + i * 17L, 5);
            int alpha = 38 + twinkle * 13;
            int size = i % 11 == 0 ? 2 : 1;
            graphics.fill(x, y, x + size, y + size, alpha << 24 | (i % 7 == 0 ? 0xBFD8E8 : 0x8295B5));
        }
        graphics.fill(width / 2 - 1, 0, width / 2 + 1, height, 0x0E9FC5D8);
    }

    private void drawBrassFrame(GuiGraphics graphics) {
        graphics.fill(9, 9, width - 9, height - 9, 0xFF3A2A1B);
        graphics.fill(12, 12, width - 12, height - 12, 0xFFC19A5B);
        graphics.fill(14, 14, width - 14, height - 14, 0xFF241F1A);
        graphics.fill(17, 17, width - 17, height - 17, 0xFF090F18);
        graphics.fill(17, height - 19, width - 17, height - 17, 0xFF765832);
        graphics.fill(17, 17, width - 17, 19, 0xFF765832);
        for (int x : new int[] {22, width - 23}) {
            for (int y : new int[] {22, height - 23}) {
                graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFFE5C27F);
                graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF553D21);
            }
        }
    }

    private void drawDimensionLabel(GuiGraphics graphics, Component label, int centerX, int y, int maxWidth) {
        label = ellipsize(label, Math.max(8, maxWidth - 20));
        int half = font.width(label) / 2 + 10;
        graphics.fill(centerX - half, y - 3, centerX + half, y + 15, 0xC01B2027);
        graphics.fill(centerX - half, y - 3, centerX + half, y - 2, 0xFF9D7540);
        graphics.drawCenteredString(font, label, centerX, y + 1, 0xFFFFE9B6);
    }

    private void drawRouteTrack(GuiGraphics graphics, int left, int right, int y) {
        graphics.fill(left, y - 5, right, y + 6, 0xB0181C23);
        graphics.fill(left, y - 1, right, y + 2, 0xFF6C593E);
        graphics.fill(left + 1, y, right - 1, y + 1, 0xFFBBC2C0);
        for (int i = 0; i <= 10; i++) {
            int x = left + (right - left) * i / 10;
            int tickHeight = i % 5 == 0 ? 5 : 2;
            graphics.fill(x, y - tickHeight, x + 1, y + tickHeight + 1, 0xFFAA895B);
        }
        graphics.fill(left - 4, y - 4, left + 5, y + 5, 0xFFCAA164);
        graphics.fill(right - 4, y - 4, right + 5, y + 5, 0xFFCAA164);
    }

    private void drawRouteProgress(GuiGraphics graphics, int left, int orbX, int y, int color) {
        if (orbX <= left) return;
        graphics.fill(left, y - 2, orbX, y + 3, 0xA0000000 | color);
    }

    private void drawIntroArc(GuiGraphics graphics, int startX, int startY,
                              int firstControlX, int firstControlY, int secondControlX, int secondControlY,
                              int endX, int endY, double progress, int color) {
        int samples = 28;
        int[] previous = introPoint(startX, startY, firstControlX, firstControlY,
            secondControlX, secondControlY, endX, endY, 0);
        for (int i = 1; i <= samples; i++) {
            double t = i / (double) samples;
            int[] point = introPoint(startX, startY, firstControlX, firstControlY,
                secondControlX, secondControlY, endX, endY, t);
            graphics.fill(Math.min(previous[0], point[0]), Math.min(previous[1], point[1]),
                Math.max(previous[0], point[0]) + 1, Math.max(previous[1], point[1]) + 1,
                0x428A9EAD);
            if (t <= progress) {
                double recentStart = Math.max(0, progress - 0.28);
                if (t >= recentStart) {
                    int alpha = 0x34 + (int) (0xA8 * (t - recentStart) / Math.max(0.001, progress - recentStart));
                    graphics.fill(Math.min(previous[0], point[0]) - 1, Math.min(previous[1], point[1]) - 1,
                        Math.max(previous[0], point[0]) + 2, Math.max(previous[1], point[1]) + 2,
                        alpha << 24 | color);
                }
            }
            previous = point;
        }
    }

    private int[] introPoint(int startX, int startY,
                             int firstControlX, int firstControlY,
                             int secondControlX, int secondControlY,
                             int endX, int endY, double t) {
        double inverse = 1 - t;
        int x = (int) Math.round(inverse * inverse * inverse * startX
            + 3 * inverse * inverse * t * firstControlX
            + 3 * inverse * t * t * secondControlX + t * t * t * endX);
        int y = (int) Math.round(inverse * inverse * inverse * startY
            + 3 * inverse * inverse * t * firstControlY
            + 3 * inverse * t * t * secondControlY + t * t * t * endY);
        return new int[] {x, y};
    }

    private void drawProgressTrail(GuiGraphics graphics, int left, int right, int y,
                                   double progress, int orbColor) {
        int orbX = left + (int) ((right - left) * progress);
        int trailLeft = Math.max(left, orbX - Math.max(3, (right - left) * 9 / 100));
        for (int i = 0; i < 8; i++) {
            int x1 = trailLeft + (orbX - trailLeft) * i / 8;
            int x2 = trailLeft + (orbX - trailLeft) * (i + 1) / 8;
            int alpha = 0x28 + i * 0x12;
            graphics.fill(x1, y - 2, Math.max(x1 + 1, x2), y + 3, alpha << 24 | orbColor);
        }
    }

    private void drawChunkReadout(GuiGraphics graphics, int centerX, int y) {
        Component readout = TransitSequence.arrivalReady()
            ? Component.translatable("dispatch.dimensionworks_transfer.transition_landing_ready")
            : Component.translatable("dispatch.dimensionworks_transfer.transition_chunks",
                TransitSequence.loadedChunks(), 9);
        graphics.drawCenteredString(font, readout, centerX, y, 0xFFB8C8D2);
    }

    private double smooth(double value) {
        return value * value * (3 - 2 * value);
    }

    private void drawDimension(GuiGraphics graphics, ResourceLocation dimension,
                               int x, int y, int imageWidth, int imageHeight,
                               int accent, double progress, boolean target) {
        ResourceLocation texture = textureFor(dimension);
        int frame = target ? accent : 0x8D9BA6;
        graphics.fill(x - 3, y - 3, x + imageWidth + 3, y + imageHeight + 3, 0xFF000000 | frame);
        graphics.fill(x - 1, y - 1, x + imageWidth + 1, y + imageHeight + 1, 0xFF231A11);
        graphics.blit(texture, x, y, imageWidth, imageHeight,
            0, 0, 108, 82, 108, 82);
        int shadeAlpha = target ? (int) (150 * (1 - progress)) : (int) (105 * progress);
        if (shadeAlpha > 0) {
            graphics.fill(x, y, x + imageWidth, y + imageHeight, shadeAlpha << 24);
        }
    }

    private ResourceLocation textureFor(ResourceLocation dimension) {
        if (dimension == null) return destinationTexture("overworld");
        String name = switch (dimension.toString()) {
            case "minecraft:the_nether" -> "nether";
            case "minecraft:the_end" -> "end";
            case "dw:transfer" -> "transit";
            case "twilightforest:twilight_forest" -> "twilight";
            default -> dimension.getPath();
        };
        ResourceLocation candidate = destinationTexture(name);
        if (Minecraft.getInstance().getResourceManager().getResource(candidate).isPresent()) return candidate;
        return destinationTexture("other");
    }

    private ResourceLocation destinationTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath("dimensionworks_transfer",
            "textures/gui/destinations/" + name + ".png");
    }

    private Component dimensionName(ResourceLocation dimension) {
        if (dimension == null) return Component.translatable("screen.dimensionworks_transfer.dispatch");
        String key = "dimension.dimensionworks_transfer." + dimension.getNamespace() + "." + dimension.getPath();
        return net.minecraft.client.resources.language.I18n.exists(key)
            ? Component.translatable(key)
            : Component.literal(dimension.getPath().replace('_', ' '));
    }

    private Component ellipsize(Component value, int maxWidth) {
        String text = value.getString();
        while (!text.isEmpty() && font.width(text + "…") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return Component.literal(text.equals(value.getString()) ? text : text + "…");
    }

    private void drawOrb(GuiGraphics graphics, int x, int y, float partialTick) {
        float angle = (System.currentTimeMillis() - openedAt) / 50f * 0.45f + partialTick;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        for (int layer = 0; layer < 3; layer++) {
            graphics.pose().pushPose();
            graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotation(angle + layer * (float) Math.PI / 3));
            int halfSize = layer == 1 ? 7 : 6;
            int alpha = layer == 2 ? 0xA0 : 0xE0;
            graphics.fill(-halfSize, -halfSize, halfSize, halfSize,
                alpha << 24 | TransitSequence.orbColor());
            graphics.pose().popPose();
        }
        graphics.fill(-2, -2, 2, 2, 0xFFFFFFFF);
        graphics.pose().popPose();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xFF000000);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
