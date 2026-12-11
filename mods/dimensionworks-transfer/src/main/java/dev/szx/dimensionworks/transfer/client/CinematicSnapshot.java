package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.io.IOException;

/** GPU-side snapshot of the source-world frame at the instant the orb enters the portal. */
final class CinematicSnapshot {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(
        "dimensionworks_transfer", "cinematic_snapshot");
    private static SnapshotTexture texture;
    private static boolean captured;
    private static int width;
    private static int height;

    private CinematicSnapshot() {}

    static boolean prepare() {
        RenderSystem.assertOnRenderThread();
        Minecraft client = Minecraft.getInstance();
        RenderTarget source = client.getMainRenderTarget();
        if (source.width <= 0 || source.height <= 0) return false;
        if (texture != null && width == source.width && height == source.height) return true;

        release();
        texture = new SnapshotTexture(new TextureTarget(source.width, source.height, false, false));
        client.getTextureManager().register(ID, texture);
        width = source.width;
        height = source.height;
        return true;
    }

    static boolean capture() {
        if (!prepare()) return false;
        RenderSystem.assertOnRenderThread();
        Minecraft client = Minecraft.getInstance();
        RenderTarget source = client.getMainRenderTarget();
        if (source.frameBufferId < 0) return false;

        try {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, texture.target.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, source.width, source.height,
                0, 0, texture.target.width, texture.target.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        } catch (RuntimeException exception) {
            throw exception;
        } finally {
            source.bindWrite(false);
        }
        captured = true;
        return true;
    }

    static void draw(GuiGraphics graphics, int guiWidth, int guiHeight) {
        if (!captured) return;
        graphics.blit(ID, 0, 0, guiWidth, guiHeight, 0, 0, width, height, width, height);
    }

    static void release() {
        if (texture == null) return;
        Minecraft.getInstance().getTextureManager().release(ID);
        texture = null;
        captured = false;
        width = 0;
        height = 0;
    }

    private static final class SnapshotTexture extends AbstractTexture {
        private final TextureTarget target;

        private SnapshotTexture(TextureTarget target) {
            this.target = target;
            this.id = target.getColorTextureId();
            setFilter(false, false);
        }

        @Override
        public void load(ResourceManager resourceManager) throws IOException {
            // The texture is backed by the already-copied render target.
        }

        @Override
        public void close() {
            target.destroyBuffers();
            id = NOT_ASSIGNED;
        }
    }
}
