package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion;
import dev.szx.dimensionworks.transfer.flight.LoadingProgressAnimation;
import java.util.function.BooleanSupplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.network.chat.Component;

/** Same receiving-screen lifecycle as dimensional transit, with a player parcel route. */
final class SelfDeliveryLoadingScreen extends ReceivingLevelScreen {
    private final LoadingProgressAnimation progress = new LoadingProgressAnimation();
    private final long openedAt = Util.getMillis();
    private boolean arrivalRequested;

    SelfDeliveryLoadingScreen(BooleanSupplier levelReady, ReceivingLevelScreen.Reason reason) {
        super(levelReady, reason);
    }

    @Override
    public void tick() {
        long now = Util.getMillis();
        int chunks = SelfDeliveryClient.loadedChunks();
        progress.observe(chunks / 9.0, now);
        long minimumVisible = SelfDeliveryClient.isDemo() ? 2_200 : 300;
        if (!arrivalRequested && chunks == 9 && now - openedAt >= minimumVisible
            && progress.progress(now) >= 1) {
            arrivalRequested = true;
            SelfDeliveryClient.requestArrival();
        }
        if (now - openedAt > 90_000) {
            SelfDeliveryClient.cancel();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        long now = Util.getMillis();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int centerY = height / 2;
        double amount = progress.progress(now);
        int accent = SelfDeliveryMotion.COLOR;
        graphics.fill(0, 0, width, height, 0xFF050A0B);
        drawStars(graphics, now, width, height);
        graphics.fill(10, 10, width - 10, height - 10, 0xFF3A2A1B);
        graphics.fill(13, 13, width - 13, height - 13, 0xFFBD965A);
        graphics.fill(15, 15, width - 15, height - 15, 0xFF090F10);
        graphics.fill(18, 18, width - 18, height - 18, 0xC6141E18);

        int size = Math.min(90, Math.max(48, width / 10));
        int imageHeight = size + 14;
        int left = Math.max(size / 2 + 30, width / 5);
        int right = Math.min(width - size / 2 - 30, width * 4 / 5);
        int top = centerY - imageHeight / 2;
        int leftX = left - size / 2;
        int rightX = right - size / 2;

        drawFrame(graphics, leftX, top, size, imageHeight, 0xFF7EAF5D);
        renderPackage(graphics, leftX, top + 8, size - 12, 0);
        graphics.drawCenteredString(Minecraft.getInstance().font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.you"),
            left, top + imageHeight + 7, 0xFFE4F0D9);

        drawFrame(graphics, rightX, top, size, imageHeight, accent);
        if (SelfDeliveryClient.target() != null) {
            SelfDeliveryChoiceScreen.drawPlayerFace(graphics, SelfDeliveryClient.target(),
                rightX + 6, top + 6, size - 12);
        }
        graphics.drawCenteredString(Minecraft.getInstance().font,
            SelfDeliveryClient.targetName().isEmpty()
                ? Component.translatable("screen.dimensionworks_transfer.self_delivery.destination")
                : Component.literal(SelfDeliveryClient.targetName()),
            right, top + imageHeight + 7, 0xFFE4F0D9);

        int titleY = Math.max(28, top - 38);
        graphics.drawCenteredString(Minecraft.getInstance().font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.in_transit"),
            width / 2, titleY, 0xFFE7FFCF);
        graphics.fill(width / 2 - 92, titleY + 13, width / 2 + 92, titleY + 14, 0xFF8BAF5A);

        int railLeft = left + size / 2 + 8;
        int railRight = right - size / 2 - 8;
        int railY = centerY + 3;
        graphics.fill(railLeft, railY - 5, railRight, railY + 6, 0xB018211C);
        graphics.fill(railLeft, railY - 1, railRight, railY + 2, 0xFF4B6046);
        graphics.fill(railLeft, railY, railLeft + (int) ((railRight - railLeft) * amount),
            railY + 1, 0xFFB8E88F);
        int orbX = railLeft + (int) ((railRight - railLeft) * amount);
        renderPackage(graphics, orbX - 14, railY - 14, 28, (float) (now * .06));
        graphics.drawCenteredString(Minecraft.getInstance().font,
            Component.translatable("screen.dimensionworks_transfer.self_delivery.progress",
                (int) (amount * 100), SelfDeliveryClient.loadedChunks()),
            width / 2, centerY + imageHeight / 2 + 26, 0xFFC9D8C1);
        graphics.drawCenteredString(Minecraft.getInstance().font,
            Component.translatable("dimension.dimensionworks_transfer." + dimensionName(
                SelfDeliveryClient.targetDimension())),
            width / 2, centerY + imageHeight / 2 + 42, 0xFF8F9E89);
    }

    private static void renderPackage(GuiGraphics graphics, int x, int y, int size, float rotation) {
        var client = Minecraft.getInstance();
        if (client.player == null) return;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + size / 2f, y + size / 2f, 120);
        pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-20));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(28 + rotation));
        pose.scale(size * .75f, size * .75f, size * .75f);
        SelfDeliveryClient.renderElasticPackage(client.player, pose, net.minecraft.world.phys.Vec3.ZERO,
            net.minecraft.world.phys.Vec3.ZERO, rotation, 1, graphics.bufferSource());
        pose.popPose();
    }

    private static void drawFrame(GuiGraphics graphics, int x, int y, int width, int height, int accent) {
        graphics.fill(x - 4, y - 4, x + width + 4, y + height + 4, 0xFF020403);
        graphics.fill(x - 2, y - 2, x + width + 2, y + height + 2, accent);
        graphics.fill(x, y, x + width, y + height, 0xFF111A15);
    }

    private static void drawStars(GuiGraphics graphics, long time, int width, int height) {
        for (int i = 0; i < 54; i++) {
            int seed = i * 0x45D9F3B;
            int x = Math.floorMod(seed ^ seed >>> 13, Math.max(1, width - 40)) + 20;
            int y = Math.floorMod(seed * 31 ^ seed >>> 7, Math.max(1, height - 40)) + 20;
            int alpha = 35 + (int) (Math.floorMod(time / 180 + i * 13L, 5) * 14);
            graphics.fill(x, y, x + (i % 9 == 0 ? 2 : 1), y + (i % 9 == 0 ? 2 : 1),
                alpha << 24 | 0xBEE9B0);
        }
    }

    private static String dimensionName(net.minecraft.resources.ResourceLocation dimension) {
        return dimension == null ? "self_delivery.destination"
            : dimension.getNamespace() + "." + dimension.getPath().replace('/', '.');
    }

    @Override public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xFF000000);
    }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}
