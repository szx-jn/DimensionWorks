package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Draws the packed player as a luminous world-space orb with a camera-facing 3D wake. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransitOrbRenderer {
    private static final ResourceLocation ORB_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_orb.png");
    private static final ResourceLocation TRAIL_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_trail.png");
    private static final RenderType ORB_RENDER_TYPE = RenderType.entityTranslucentEmissive(ORB_TEXTURE, false);
    private static final RenderType TRAIL_RENDER_TYPE = RenderType.entityTranslucentEmissive(TRAIL_TEXTURE, false);
    private static final long TRAIL_DURATION_MILLIS = 650;
    private static final int TRAIL_SEGMENTS = 26;

    private TransitOrbRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
            || (!TransitSequence.flightActive() && !TransitSequence.landingActive())) return;
        Minecraft client = Minecraft.getInstance();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        TransitSequence.CameraFrame frame = TransitSequence.cameraFrame(partialTick);
        Vec3 position = TransitSequence.orbPosition(partialTick);
        if (frame == null || position == null) return;

        var buffers = client.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        if (TransitSequence.flightActive()) {
            renderTrail(buffers, pose.last().pose(), camera, event.getCamera().rotation());
            buffers.endBatch(TRAIL_RENDER_TYPE);
        }

        float pulse = 1 + 0.045f * (float) Math.sin(TransitSequence.flightElapsedMillis() * 0.012);
        float radius = TransitSequence.orbRadius(partialTick) * pulse;
        int alpha = (int) (255 * (1 - TransitSequence.blackout(partialTick)));
        if (TransitSequence.landingActive()) alpha = Math.max(80, alpha);
        int color = TransitSequence.orbColor();

        pose.pushPose();
        pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
        pose.mulPose(event.getCamera().rotation());
        VertexConsumer orb = buffers.getBuffer(ORB_RENDER_TYPE);
        Matrix4f model = pose.last().pose();
        drawBillboard(orb, model, radius * 3.2f, color, Math.min(alpha, 190));
        drawBillboard(orb, model, radius * 1.35f, 0xFFFFFF, alpha);
        pose.popPose();
        buffers.endBatch(ORB_RENDER_TYPE);
    }

    private static void renderTrail(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 camera,
                                    org.joml.Quaternionf cameraRotation) {
        long elapsed = TransitSequence.flightElapsedMillis();
        long chargeEnd = dev.szx.dimensionworks.transfer.flight.FlightMotion.ORB_CHARGE_MILLIS;
        long start = Math.max(chargeEnd, elapsed - TRAIL_DURATION_MILLIS);
        if (elapsed <= start) return;

        Vector3f rightVector = new Vector3f(1, 0, 0).rotate(cameraRotation).normalize();
        Vec3 right = new Vec3(rightVector.x, rightVector.y, rightVector.z);
        VertexConsumer ribbon = buffers.getBuffer(TRAIL_RENDER_TYPE);
        int color = TransitSequence.orbColor();
        Vec3 previous = TransitSequence.orbPositionAtFlightElapsed(start);
        double previousFraction = 0;
        for (int segment = 1; segment <= TRAIL_SEGMENTS; segment++) {
            double fraction = segment / (double) TRAIL_SEGMENTS;
            long sample = start + Math.round((elapsed - start) * fraction);
            Vec3 current = TransitSequence.orbPositionAtFlightElapsed(sample);
            double width = 0.13 + 0.43 * fraction;
            double oldWidth = 0.13 + 0.43 * previousFraction;
            int alpha = (int) (225 * Math.pow(fraction, 0.8));
            addVertex(ribbon, pose, previous.subtract(camera).add(right.scale(-oldWidth)),
                previousFraction, 0, color, alpha);
            addVertex(ribbon, pose, previous.subtract(camera).add(right.scale(oldWidth)),
                previousFraction, 1, color, alpha);
            addVertex(ribbon, pose, current.subtract(camera).add(right.scale(width)),
                fraction, 1, color, alpha);
            addVertex(ribbon, pose, current.subtract(camera).add(right.scale(-width)),
                fraction, 0, color, alpha);
            previous = current;
            previousFraction = fraction;
        }
    }

    private static void addVertex(VertexConsumer out, Matrix4f pose, Vec3 point, double u, int v,
                                  int color, int alpha) {
        out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
            .setColor((color >> 16) & 0xFF, (color >> 8) & 0xFF, color & 0xFF, alpha)
            .setUv((float) u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(0, 0, 1);
    }

    private static void drawBillboard(VertexConsumer out, Matrix4f pose, float size, int color, int alpha) {
        float half = size * 0.5f;
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        vertex(out, pose, -half, -half, 0, 0, 1, red, green, blue, alpha);
        vertex(out, pose, half, -half, 0, 1, 1, red, green, blue, alpha);
        vertex(out, pose, half, half, 0, 1, 0, red, green, blue, alpha);
        vertex(out, pose, -half, half, 0, 0, 0, red, green, blue, alpha);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, float x, float y, float z,
                               float u, float v, int red, int green, int blue, int alpha) {
        out.addVertex(pose, x, y, z)
            .setColor(red, green, blue, alpha)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(0, 0, 1);
    }
}
