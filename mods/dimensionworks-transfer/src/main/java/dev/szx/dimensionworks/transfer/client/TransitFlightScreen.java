package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Black, text-free transition overlay that retains vanilla's terrain-ready predicate. */
public final class TransitFlightScreen extends net.minecraft.client.gui.screens.ReceivingLevelScreen {
    private final BooleanSupplier levelReady;
    private final long openedAt = System.currentTimeMillis();
    private static final long JOURNEY_INTRO_MILLIS = 850;
    private boolean descentStarted;
    private boolean targetReadyShown;
    private int targetReadyTicks;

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
        double progress = TransitSequence.loadingProgress();
        int centerY = height / 2;
        int left = Math.max(28, width / 5);
        int right = Math.min(width - 28, width * 4 / 5);
        int imageSize = Math.min(96, Math.max(54, width / 8));
        int imageTop = centerY - imageSize / 2 - 16;
        drawDimension(graphics, TransitSequence.sourceDimension(), left, imageTop, imageSize);
        drawDimension(graphics, TransitSequence.targetDimension(), right, imageTop, imageSize);
        Component source = dimensionName(TransitSequence.sourceDimension());
        Component target = dimensionName(TransitSequence.targetDimension());
        graphics.drawCenteredString(font,
            Component.translatable("dispatch.dimensionworks_transfer.transition_title", source, target),
            width / 2, Math.max(22, centerY - imageSize - 54), 0xFFFFFFFF);

        int barLeft = left + imageSize / 2;
        int barRight = right - imageSize / 2;
        int barY = centerY;
        graphics.fill(barLeft, barY - 1, barRight, barY + 2, 0xFFE5E9E8);
        double intro = Math.clamp((System.currentTimeMillis() - openedAt) / (double) JOURNEY_INTRO_MILLIS, 0, 1);
        int orbX;
        int orbY;
        if (intro < 1) {
            double pathT = intro * intro * (3 - 2 * intro);
            int startX = width / 2;
            int startY = centerY;
            double controlX = (startX + barLeft) * .5;
            double controlY = centerY - Math.min(72, height / 8);
            double inverse = 1 - pathT;
            orbX = (int) Math.round(inverse * inverse * startX + 2 * inverse * pathT * controlX
                + pathT * pathT * barLeft);
            orbY = (int) Math.round(inverse * inverse * startY + 2 * inverse * pathT * controlY
                + pathT * pathT * barY);
            drawIntroTrail(graphics, barLeft, barY, startX, startY, controlX, controlY, pathT);
        } else {
            orbX = barLeft + (int) ((barRight - barLeft) * progress);
            orbY = barY;
            int orbColor = TransitSequence.orbColor();
            graphics.fill(barLeft, barY - 2, orbX, barY + 3, 0xD0000000 | orbColor);
            drawProgressTrail(graphics, barLeft, barRight, barY, progress, orbColor);
        }
        drawOrb(graphics, orbX, orbY, partialTick);
        int percent = (int) Math.round(progress * 100);
        graphics.drawCenteredString(font,
            Component.translatable("dispatch.dimensionworks_transfer.transition_percent", percent),
            width / 2, barY + 28, 0xFFFFFFFF);
    }

    private void drawIntroTrail(GuiGraphics graphics, int endX, int endY,
                                int startX, int startY, double controlX, double controlY, double t) {
        int samples = 18;
        double first = Math.max(0, t - .22);
        int previousX = startX;
        int previousY = startY;
        for (int i = 0; i <= samples; i++) {
            double sample = first + (t - first) * i / samples;
            double inverse = 1 - sample;
            int x = (int) Math.round(inverse * inverse * startX + 2 * inverse * sample * controlX
                + sample * sample * endX);
            int y = (int) Math.round(inverse * inverse * startY + 2 * inverse * sample * controlY
                + sample * sample * endY);
            if (i > 0) {
                int alpha = 0x28 + (int) (0xA0 * i / samples);
                graphics.fill(Math.min(previousX, x) - 1, Math.min(previousY, y) - 1,
                    Math.max(previousX, x) + 2, Math.max(previousY, y) + 2,
                    alpha << 24 | TransitSequence.orbColor());
            }
            previousX = x;
            previousY = y;
        }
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

    private void drawDimension(GuiGraphics graphics, ResourceLocation dimension, int x, int y, int size) {
        ResourceLocation texture = textureFor(dimension);
        graphics.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF91A0A3);
        graphics.fill(x, y, x + size, y + size, 0xFF17232B);
        graphics.blit(texture, x, y, 0, 0, size, size * 82 / 108, 108, 82);
    }

    private ResourceLocation textureFor(ResourceLocation dimension) {
        if (dimension == null) return destinationTexture("overworld");
        String name = switch (dimension.toString()) {
            case "minecraft:the_nether" -> "nether";
            case "minecraft:the_end" -> "end";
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
