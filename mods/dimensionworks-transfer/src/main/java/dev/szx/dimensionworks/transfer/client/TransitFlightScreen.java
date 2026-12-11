package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import java.util.function.BooleanSupplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Dispatch journey overlay that retains vanilla's terrain-ready predicate and screen lifecycle. */
public final class TransitFlightScreen extends net.minecraft.client.gui.screens.ReceivingLevelScreen {
    private final BooleanSupplier levelReady;
    private final long openedAt = Util.getMillis();
    private boolean descentStarted;
    private boolean targetReadyShown;
    private int targetReadyTicks;

    TransitFlightScreen(BooleanSupplier levelReady, net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason reason) {
        super(levelReady, reason);
        this.levelReady = levelReady;
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        TransitSequence.observeLoadingAnimation(now);
        boolean destinationReady = levelReady.getAsBoolean() || TransitSequence.loadingProgress() >= 1;
        if (destinationReady) {
            if (!targetReadyShown) {
                targetReadyShown = true;
                TransitSequence.targetReady();
            } else {
                targetReadyTicks++;
            }
        }
        if (destinationReady && !descentStarted && targetReadyTicks >= 10
            && TransitSequence.displayedLoadingProgress(now) >= 1) {
            descentStarted = true;
            TransitSequence.beginLanding(Minecraft.getInstance().player.position());
        }
        if (now - openedAt > 60_000) {
            TransitSequence.cancel();
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!descentStarted) {
            renderJourney(graphics, Util.getMillis());
            return;
        }
        double landingTicks = TransitSequence.landingTicks() + partialTick;
        double landingProgress = FlightMotion.smooth(FlightMotion.progress(landingTicks, FlightMotion.DESCENT));
        renderLoadingBackground(graphics, 1 - landingProgress);
        renderLoadingContent(graphics, Util.getMillis(), 1,
            1 - FlightMotion.smooth(FlightMotion.progress(landingTicks, 8)));
    }

    private void renderJourney(GuiGraphics graphics, long now) {
        renderLoadingFrame(graphics, now, TransitSequence.displayedLoadingProgress(now));
    }

    static void renderLoadingFrame(GuiGraphics graphics, long now, double displayedProgress) {
        renderLoadingBackground(graphics, 1);
        renderLoadingContent(graphics, now, displayedProgress, 1);
    }

    static void renderLoadingBackground(GuiGraphics graphics, double opacity) {
        TransitBackground.render(graphics, opacity);
    }

    static void renderLoadingContent(GuiGraphics graphics, long now, double displayedProgress, double opacity) {
        if (opacity <= 0) return;
        graphics.flush();
        graphics.setColor(1, 1, 1, (float) Math.clamp(opacity, 0, 1));
        drawBrassFrame(graphics, graphics.guiWidth(), graphics.guiHeight());
        renderLoadingContent(graphics, now, displayedProgress);
        graphics.flush();
        graphics.setColor(1, 1, 1, 1);
    }

    private static void renderLoadingContent(GuiGraphics graphics, long now, double displayedProgress) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        net.minecraft.client.gui.Font font = Minecraft.getInstance().font;
        JourneyLayout layout = JourneyLayout.fit(width);
        int imageSize = layout.imageSize();
        int imageHeight = imageSize * 82 / 108;
        int left = layout.left();
        int right = layout.right();
        int barY = height / 2;
        int imageTop = barY - imageHeight / 2;
        int orbColor = TransitSequence.orbColor();
        int barLeft = layout.barLeft();
        int barRight = Math.max(barLeft, right - imageSize / 2 - 5);

        drawDimension(graphics, TransitSequence.sourceDimension(), left - imageSize / 2,
            imageTop, imageSize, imageHeight, 0x9BA6AE, displayedProgress, false);
        drawDimension(graphics, TransitSequence.targetDimension(), right - imageSize / 2,
            imageTop, imageSize, imageHeight, orbColor, displayedProgress, true);
        Component source = dimensionName(TransitSequence.sourceDimension());
        Component target = dimensionName(TransitSequence.targetDimension());
        int labelWidth = Math.max(28, Math.min(140, right - left - 14));
        drawDimensionLabel(graphics, source, left, imageTop + imageHeight + 8, labelWidth, font);
        drawDimensionLabel(graphics, target, right, imageTop + imageHeight + 8, labelWidth, font);

        int nameWidth = Math.max(24, (width - 64 - font.width("  →  ")) / 2);
        Component routeTitle = Component.translatable(
            "dispatch.dimensionworks_transfer.transition_title",
            ellipsize(source, nameWidth, font), ellipsize(target, nameWidth, font));
        int titleY = Math.max(18, imageTop - 36);
        graphics.drawCenteredString(font, routeTitle, width / 2, titleY, 0xFFFFE9B6);
        graphics.fill(width / 2 - 94, titleY + 12, width / 2 + 94, titleY + 13, 0xFF9E7139);
        graphics.fill(width / 2 - 60, titleY + 14, width / 2 + 60, titleY + 15, 0xFF5D492D);

        drawRouteTrack(graphics, barLeft, barRight, barY);

        int progressX = barLeft + (int) Math.round((barRight - barLeft) * displayedProgress);
        drawRouteProgress(graphics, barLeft, progressX, barY, orbColor);
        drawProgressTrail(graphics, barLeft, barRight, barY, displayedProgress, orbColor);
        int percent = (int) Math.floor(displayedProgress * 100);
        graphics.pose().pushPose();
        graphics.pose().translate(width / 2f, barY + imageHeight / 2f + 30, 0);
        graphics.pose().scale(1.65f, 1.65f, 1.0f);
        graphics.drawCenteredString(font,
            Component.translatable("dispatch.dimensionworks_transfer.transition_percent", percent),
            0, 0, 0xFFFFE9B6);
        graphics.pose().popPose();
        drawChunkReadout(graphics, width / 2, barY + imageHeight / 2 + 48, font);
        drawOrb(graphics, barLeft + (barRight - barLeft) * displayedProgress, barY, now);
    }

    private static void drawBrassFrame(GuiGraphics graphics, int width, int height) {
        drawFrameBand(graphics, width, height, 9, 3, 0xFF3A2A1B);
        drawFrameBand(graphics, width, height, 12, 2, 0xFFC19A5B);
        drawFrameBand(graphics, width, height, 14, 3, 0xFF241F1A);
        graphics.fill(17, height - 19, width - 17, height - 17, 0xFF765832);
        graphics.fill(17, 17, width - 17, 19, 0xFF765832);
        for (int x : new int[] {22, width - 23}) {
            for (int y : new int[] {22, height - 23}) {
                graphics.fill(x - 2, y - 2, x + 3, y + 3, 0xFFE5C27F);
                graphics.fill(x - 1, y - 1, x + 2, y + 2, 0xFF553D21);
            }
        }
    }

    private static void drawFrameBand(GuiGraphics graphics, int width, int height,
                                      int inset, int thickness, int color) {
        graphics.fill(inset, inset, width - inset, inset + thickness, color);
        graphics.fill(inset, height - inset - thickness, width - inset, height - inset, color);
        graphics.fill(inset, inset + thickness, inset + thickness, height - inset - thickness, color);
        graphics.fill(width - inset - thickness, inset + thickness, width - inset, height - inset - thickness, color);
    }

    private static void drawDimensionLabel(GuiGraphics graphics, Component label, int centerX, int y,
                                           int maxWidth, net.minecraft.client.gui.Font font) {
        label = ellipsize(label, Math.max(8, maxWidth - 20), font);
        int half = font.width(label) / 2 + 10;
        graphics.fill(centerX - half, y - 3, centerX + half, y + 15, 0xC01B2027);
        graphics.fill(centerX - half, y - 3, centerX + half, y - 2, 0xFF9D7540);
        graphics.drawCenteredString(font, label, centerX, y + 1, 0xFFFFE9B6);
    }

    private static void drawRouteTrack(GuiGraphics graphics, int left, int right, int y) {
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

    private static void drawRouteProgress(GuiGraphics graphics, int left, int orbX, int y, int color) {
        if (orbX <= left) return;
        graphics.fill(left, y - 2, orbX, y + 3, 0xA0000000 | color);
    }

    private static void drawProgressTrail(GuiGraphics graphics, int left, int right, int y,
                                          double progress, int orbColor) {
        if (progress <= 0) return;
        int orbX = left + (int) ((right - left) * progress);
        int trailLeft = Math.max(left, orbX - Math.max(3, (right - left) * 9 / 100));
        for (int i = 0; i < 8; i++) {
            int x1 = trailLeft + (orbX - trailLeft) * i / 8;
            int x2 = trailLeft + (orbX - trailLeft) * (i + 1) / 8;
            int alpha = 0x28 + i * 0x12;
            graphics.fill(x1, y - 2, Math.max(x1 + 1, x2), y + 3, alpha << 24 | orbColor);
        }
    }

    private static void drawChunkReadout(GuiGraphics graphics, int centerX, int y,
                                         net.minecraft.client.gui.Font font) {
        Component readout = TransitSequence.arrivalReady()
            ? Component.translatable("dispatch.dimensionworks_transfer.transition_landing_ready")
            : Component.translatable("dispatch.dimensionworks_transfer.transition_chunks",
                TransitSequence.loadedChunks(), 9);
        graphics.drawCenteredString(font, readout, centerX, y, 0xFFB8C8D2);
    }

    private static void drawDimension(GuiGraphics graphics, ResourceLocation dimension,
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

    private static ResourceLocation textureFor(ResourceLocation dimension) {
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

    private static ResourceLocation destinationTexture(String name) {
        return ResourceLocation.fromNamespaceAndPath("dimensionworks_transfer",
            "textures/gui/destinations/" + name + ".png");
    }

    private static Component dimensionName(ResourceLocation dimension) {
        if (dimension == null) return Component.translatable("screen.dimensionworks_transfer.dispatch");
        String key = "dimension.dimensionworks_transfer." + dimension.getNamespace() + "." + dimension.getPath();
        return net.minecraft.client.resources.language.I18n.exists(key)
            ? Component.translatable(key)
            : Component.literal(dimension.getPath().replace('_', ' '));
    }

    private static Component ellipsize(Component value, int maxWidth, net.minecraft.client.gui.Font font) {
        String text = value.getString();
        while (!text.isEmpty() && font.width(text + "…") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return Component.literal(text.equals(value.getString()) ? text : text + "…");
    }

    private static void drawOrb(GuiGraphics graphics, double x, double y, long elapsed) {
        float angle = elapsed * 0.0025f;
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
        renderLoadingBackground(graphics, 1);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private record JourneyLayout(int imageSize, int left, int right) {
        static JourneyLayout fit(int width) {
            int imageSize = Math.min(88, Math.max(48, width / 10));
            int left = Math.max(imageSize / 2 + 26, width / 5);
            int right = Math.min(width - imageSize / 2 - 26, width * 4 / 5);
            return new JourneyLayout(imageSize, left, right);
        }

        int barLeft() {
            return left + imageSize / 2 + 5;
        }
    }
}
