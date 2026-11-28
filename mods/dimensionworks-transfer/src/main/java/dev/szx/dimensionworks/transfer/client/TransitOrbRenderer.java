package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Renders the travelling player as three rotating, nested cubes at the camera's flight position. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransitOrbRenderer {
    private static final float[][] FACES = {
        {-1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1, -1},
        {-1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1, 1},
        {-1, -1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1},
        {1, -1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1},
        {-1, -1, -1, -1, -1, 1, 1, -1, 1, 1, -1, -1},
        {-1, 1, -1, 1, 1, -1, 1, 1, 1, -1, 1, 1}
    };

    private TransitOrbRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
            || (!TransitSequence.flightActive() && !TransitSequence.landingActive())) return;
        Minecraft client = Minecraft.getInstance();
        Vec3 position;
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        TransitSequence.CameraFrame frame = TransitSequence.cameraFrame(partialTick);
        if (frame == null) return;
        if (frame.absolute()) {
            position = frame.absolutePosition();
        } else {
            Vec3 arrival = TransitSequence.arrival();
            if (arrival == null) return;
            position = arrival.add(0, frame.verticalOffset() + 0.8, 0);
        }
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
        float radius = TransitSequence.orbRadius(partialTick);
        int alpha = (int) (255 * (1 - TransitSequence.blackout(partialTick)));
        if (TransitSequence.landingActive()) {
            alpha = (int) (255 * Math.max(.28, 1 - TransitSequence.blackout(partialTick)));
        }
        float rotation = (client.level == null ? 0 : client.level.getGameTime() + partialTick) * 0.095f;
        int color = TransitSequence.orbColor();
        VertexConsumer vertices = client.renderBuffers().bufferSource().getBuffer(RenderType.debugFilledBox());
        for (int layer = 0; layer < 3; layer++) {
            pose.pushPose();
            pose.mulPose(com.mojang.math.Axis.YP.rotation(rotation + layer * 1.0472f));
            pose.mulPose(com.mojang.math.Axis.XP.rotation(0.75f + layer * 0.42f));
            pose.mulPose(com.mojang.math.Axis.ZP.rotation(0.52f - layer * 0.31f));
            pose.scale(radius * (layer == 1 ? 1.08f : 1f), radius * (layer == 1 ? 1.08f : 1f),
                radius * (layer == 1 ? 1.08f : 1f));
            drawCube(vertices, pose.last().pose(), color, alpha, layer);
            pose.popPose();
        }
        pose.popPose();
        client.renderBuffers().bufferSource().endBatch(RenderType.debugFilledBox());
    }

    private static void drawCube(VertexConsumer out, Matrix4f pose, int color, int alpha, int layer) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        if (layer == 1) {
            r = Math.min(255, r + 45);
            g = Math.min(255, g + 45);
            b = Math.min(255, b + 45);
        }
        int a = layer == 2 ? alpha / 2 : alpha;
        for (float[] face : FACES) {
            for (int vertex = 0; vertex < 4; vertex++) {
                int offset = vertex * 3;
                out.addVertex(pose, face[offset] * 0.5f, face[offset + 1] * 0.5f, face[offset + 2] * 0.5f)
                    .setColor(r, g, b, a);
            }
        }
    }
}
