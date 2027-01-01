package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion;
import dev.szx.dimensionworks.transfer.flight.LoadingProgressAnimation;
import java.util.function.BooleanSupplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Parcel-themed receiving screen with matching player portraits and a front-view parcel marker. */
final class SelfDeliveryLoadingScreen extends ReceivingLevelScreen {
    private static final ResourceLocation PACKAGE_FACE = ResourceLocation.fromNamespaceAndPath(
        "create", "textures/item/package/cardboard.png");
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
        if (now - openedAt > 90_000) SelfDeliveryClient.cancel();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        Minecraft client = Minecraft.getInstance();
        long now = Util.getMillis();
        int width = g.guiWidth();
        int height = g.guiHeight();
        double amount = progress.progress(now);
        int centerX = width / 2;
        int centerY = height / 2;
        int cardSize = Math.min(94, Math.max(52, width / 9));
        int cardHeight = cardSize + 30;
        int leftCenter = width / 4;
        int rightCenter = width * 3 / 4;
        int cardTop = centerY - cardHeight / 2;

        drawSpace(g, now, width, height);
        ParcelUiDrawing.plate(g, 10, 10, width - 20, height - 20);
        drawHeader(g, width);

        drawCardFrame(g, leftCenter, cardTop, cardSize, cardHeight, ParcelUiDrawing.BRASS);
        int faceSize = cardSize - 20;
        int faceX = leftCenter - faceSize / 2;
        int faceY = cardTop + 9;
        g.fill(faceX - 3, faceY - 3, faceX + faceSize + 3, faceY + faceSize + 3, 0xFF080C0A);
        if (client.player != null) {
            SelfDeliveryChoiceScreen.drawPlayerFace(g, client.player.getUUID(), faceX, faceY, faceSize);
        } else {
            g.fill(faceX, faceY, faceX + faceSize, faceY + faceSize, 0xFF263429);
        }
        Component playerName = client.player == null ? ParcelUiDrawing.text("you")
            : Component.literal(client.player.getGameProfile().getName());
        ParcelUiDrawing.centered(g, client.font, playerName, leftCenter,
            cardTop + cardHeight - 17, ParcelUiDrawing.PAPER);

        drawCardFrame(g, rightCenter, cardTop, cardSize, cardHeight, SelfDeliveryMotion.COLOR);
        int rightFaceX = rightCenter - faceSize / 2;
        g.fill(rightFaceX - 3, faceY - 3, rightFaceX + faceSize + 3, faceY + faceSize + 3, 0xFF080C0A);
        if (SelfDeliveryClient.target() != null) {
            SelfDeliveryChoiceScreen.drawPlayerFace(g, SelfDeliveryClient.target(), rightFaceX, faceY, faceSize);
        } else {
            g.fill(rightFaceX, faceY, rightFaceX + faceSize, faceY + faceSize, 0xFF263429);
        }
        ParcelUiDrawing.centered(g, client.font,
            SelfDeliveryClient.targetName().isEmpty()
                ? ParcelUiDrawing.text("destination")
                : Component.literal(SelfDeliveryClient.targetName()),
            rightCenter, cardTop + cardHeight - 17, ParcelUiDrawing.PAPER);

        drawRoute(g, now, width, centerY, leftCenter, rightCenter, cardSize, amount);
        drawStatus(g, width, centerY, cardHeight, amount);
        g.flush();
    }

    private void drawHeader(GuiGraphics g, int width) {
        var font = Minecraft.getInstance().font;
        ParcelUiDrawing.tag(g, font, ParcelUiDrawing.text("route_label"), 30, 24, ParcelUiDrawing.GREEN);
        ParcelUiDrawing.centered(g, font,
            ParcelUiDrawing.text("in_transit"), width / 2, 28, ParcelUiDrawing.PAPER);
        int middle = width / 2;
        g.fill(middle - 100, 44, middle - 34, 45, 0xFF7C6547);
        g.fill(middle - 30, 44, middle + 30, 46, SelfDeliveryMotion.COLOR);
        g.fill(middle + 34, 44, middle + 100, 45, 0xFF7C6547);
        g.fill(middle - 2, 42, middle + 2, 48, ParcelUiDrawing.PAPER);
    }

    private void drawRoute(GuiGraphics g, long now, int width, int centerY,
                           int leftCenter, int rightCenter, int cardSize, double amount) {
        int left = leftCenter + cardSize / 2 + 10;
        int right = rightCenter - cardSize / 2 - 10;
        int railY = centerY + 1;
        g.fill(left, railY - 4, right, railY + 6, 0xFF0A100D);
        g.fill(left + 1, railY - 2, right - 1, railY + 4, 0xFF253326);
        g.fill(left + 2, railY, right - 2, railY + 2, 0xFF52665B);
        int filledRight = left + 2 + (int) ((right - left - 4) * amount);
        if (filledRight > left + 2) {
            g.fill(left + 2, railY, filledRight, railY + 2, ParcelUiDrawing.GREEN);
            g.fill(left + 2, railY - 1, filledRight, railY, 0xFFB7C8B6);
        }

        float pulse = .6f + .4f * (float) Math.sin(now * .006);
        int orbX = left + (int) ((right - left) * amount);
        int orbSize = Math.max(34, Math.min(48, cardSize / 2));
        int glow = (int) (30 + 40 * pulse);
        g.fill(orbX - orbSize / 2 - 7, railY - orbSize / 2 - 7,
            orbX + orbSize / 2 + 7, railY + orbSize / 2 + 7,
            (glow << 24) | (ParcelUiDrawing.GREEN & 0x00FFFFFF));
        drawElasticPackageFace(g, orbX - orbSize / 2, railY - orbSize / 2, orbSize);
        g.fill(left - 2, railY - 7, left + 2, railY + 9, ParcelUiDrawing.BRASS);
        g.fill(right - 2, railY - 7, right + 2, railY + 9, amount >= 1 ? ParcelUiDrawing.GREEN : 0xFF816A4A);
    }

    private static void drawElasticPackageFace(GuiGraphics g, int x, int y, int size) {
        g.fill(x - 2, y - 2, x + size + 2, y + size + 2, 0xFF080D0A);
        g.fill(x - 1, y - 1, x + size + 1, y + size + 1, 0xFF9C8051);
        g.fill(x, y, x + size, y + size, 0xFF28332E);
        RenderSystem.setShaderColor(.72f, .88f, .80f, 1f);
        try {
            // This is the actual north-face UV used by Create's 12x12 cardboard package model.
            g.blit(PACKAGE_FACE, x + 1, y + 1, size - 2, size - 2,
                36f, 25f, 12, 12, 64, 64);
        } finally {
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        }
    }

    private void drawStatus(GuiGraphics g, int width, int centerY, int cardHeight, double amount) {
        var font = Minecraft.getInstance().font;
        int infoY = centerY + cardHeight / 2 + 13;
        var status = ParcelUiDrawing.text("progress", (int) (amount * 100), SelfDeliveryClient.loadedChunks());
        ParcelUiDrawing.centered(g, font, status, width / 2, infoY, ParcelUiDrawing.PAPER);
        var dimension = Component.translatable("dimension.dimensionworks_transfer."
            + dimensionName(SelfDeliveryClient.targetDimension()));
        ParcelUiDrawing.centered(g, font, dimension, width / 2, infoY + 14, ParcelUiDrawing.MUTED);
        var hint = ParcelUiDrawing.text("arrival_hint");
        ParcelUiDrawing.centered(g, font, hint, width / 2, infoY + 30, 0xFF798575);
    }

    private static void drawCardFrame(GuiGraphics g, int center, int top, int size, int height, int accent) {
        int x = center - size / 2;
        ParcelUiDrawing.inset(g, x, top, size, height, true, true);
        g.fill(x + 8, top + height - 23, x + size - 8, top + height - 22, accent);
        for (int i = 0; i < 3; i++) {
            g.fill(x + 10 + i * 5, top + height - 20, x + 12 + i * 5, top + height - 19, accent);
        }
    }

    private static void drawSpace(GuiGraphics g, long now, int width, int height) {
        g.fill(0, 0, width, height, 0xFF070B0C);
        for (int i = 0; i < 72; i++) {
            int seed = i * 0x45D9F3B;
            int x = Math.floorMod(seed ^ seed >>> 13, Math.max(1, width - 24)) + 12;
            int y = Math.floorMod(seed * 31 ^ seed >>> 7, Math.max(1, height - 24)) + 12;
            int alpha = 35 + (int) (Math.floorMod(now / 220 + i * 7L, 5) * 15);
            int color = alpha << 24 | (i % 6 == 0 ? 0x75A99C : 0xC3AE7C);
            g.fill(x, y, x + (i % 12 == 0 ? 2 : 1), y + (i % 12 == 0 ? 2 : 1), color);
        }
        int band = (int) (now / 28 % Math.max(1, width));
        g.fill(band, height - 13, band + 18, height - 12, 0x455D9B83);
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
