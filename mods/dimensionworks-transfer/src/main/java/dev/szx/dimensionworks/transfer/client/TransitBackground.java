package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** One starfield material shared by the world-space portal surface and its loading page. */
final class TransitBackground {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/gui/transit_background.png");
    private static final int TEXTURE_SIZE = 1024;

    private TransitBackground() {}

    static void render(GuiGraphics graphics, double opacity) {
        if (opacity <= 0) return;
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1, 1, 1, (float) Math.clamp(opacity, 0, 1));
        graphics.blit(TEXTURE, 0, 0, graphics.guiWidth(), graphics.guiHeight(),
            0, 0, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE, TEXTURE_SIZE);
        graphics.flush();
        graphics.setColor(1, 1, 1, 1);
    }
}
