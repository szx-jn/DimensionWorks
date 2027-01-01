package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** 远处的云墙、反向移动的低云和短促的云内放电共用同一个天穹。 */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class StormFrontRenderer {
    private static final ResourceLocation HORIZON = texture("horizon");
    private static final ResourceLocation SHELF = texture("shelf");
    private static final ResourceLocation DISCHARGE = texture("discharge");
    private static final int COLUMNS = 48, ROWS = 12;
    private static final float[] DOME = mesh();

    private StormFrontRenderer() {}

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "textures/environment/storm_" + name + ".png");
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        var level = Minecraft.getInstance().level;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double opacity = StormSky.strength(level, partial);
        if (opacity < .005) return;
        opacity *= 1 - TransitSequence.starfieldBlend(level.dimension().location());
        double ticks = level.getGameTime() + (double) partial;
        float flash = Math.clamp((level.getSkyFlashTime() - partial) / 2f, 0, 1);
        // 天空阶段没有世界姿态栈，必须使用包含相机旋转的视图矩阵。
        var pose = event.getModelViewMatrix();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        try {
            float haze = .9f + .1f * flash;
            draw(pose, HORIZON, 0, opacity, haze, haze, haze);
            draw(pose, SHELF, -ticks / 24000, opacity * (.94 - .36 * flash), 1, 1, 1);
            double goldEcho = StationOpening.cloudEcho(6.7, 7.05, 7.58);
            double violetEcho = StationOpening.cloudEcho(7.23, 7.55, 8.12);
            if (goldEcho > .01) draw(pose, DISCHARGE, ticks * .009, opacity * goldEcho * .74, .72f, .55f, .30f);
            if (violetEcho > .01) draw(pose, DISCHARGE, -ticks * .011, opacity * violetEcho * .82, .36f, .68f, .57f);
            if (flash > 0) draw(pose, DISCHARGE, Math.floor(ticks / 20) * .173, flash * opacity, 1, 1, 1);
        } finally {
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }

    private static void draw(Matrix4f pose, ResourceLocation texture, double rotation, double opacity,
                             float red, float green, float blue) {
        RenderSystem.setShaderTexture(0, texture);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        float offset = (float) (rotation - Math.floor(rotation));
        for (int i = 0; i < DOME.length; i += 5) {
            buffer.addVertex(pose, DOME[i], DOME[i + 1], DOME[i + 2]).setUv(DOME[i + 3] + offset, DOME[i + 4])
                .setColor(red, green, blue, (float) opacity);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static float[] mesh() {
        float[] vertices = new float[ROWS * COLUMNS * 4 * 5];
        int i = 0;
        for (int row = 0; row < ROWS; row++) for (int col = 0; col < COLUMNS; col++) {
            for (int v = 0; v < 4; v++) {
                float u = (col + (v == 1 || v == 2 ? 1 : 0)) / (float) COLUMNS;
                float height = (row + (v > 1 ? 1 : 0)) / (float) ROWS;
                double latitude = Math.toRadians(100 * height - 10);
                double angle = 2 * Math.PI * u;
                vertices[i++] = (float) (64 * Math.cos(angle) * Math.cos(latitude));
                vertices[i++] = (float) (64 * Math.sin(latitude));
                vertices[i++] = (float) (64 * Math.sin(angle) * Math.cos(latitude));
                vertices[i++] = u;
                vertices[i++] = .998f - height * .996f;
            }
        }
        return vertices;
    }
}
