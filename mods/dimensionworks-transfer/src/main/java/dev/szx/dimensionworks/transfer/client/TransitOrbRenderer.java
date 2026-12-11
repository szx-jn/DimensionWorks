package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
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

/** Draws three rotating, nested cubes with a camera-facing world-space wake. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransitOrbRenderer {
    private static final ResourceLocation TRAIL_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_trail.png");
    private static final RenderType ORB_RENDER_TYPE = RenderType.debugFilledBox();
    private static final RenderType TRAIL_RENDER_TYPE = RenderType.entityTranslucentEmissive(TRAIL_TEXTURE, false);
    private static final long TRAIL_DURATION_MILLIS = 650;
    private static final int TRAIL_SEGMENTS = 26;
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
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        TransitSequence.CameraFrame frame = TransitSequence.cameraFrame(partialTick);
        Vec3 position = TransitSequence.orbPosition(partialTick);
        if (frame == null || position == null) return;

        var buffers = client.renderBuffers().bufferSource();
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        if (TransitSequence.flightActive() || TransitSequence.landingActive()) {
            renderTrail(buffers, pose.last().pose(), camera, event.getCamera().rotation(), partialTick);
            buffers.endBatch(TRAIL_RENDER_TYPE);
        }

        float pulse = 1 + 0.045f * (float) Math.sin(TransitSequence.flightElapsedMillis() * 0.012);
        float radius = TransitSequence.orbRadius(partialTick) * pulse;
        int alpha = (int) (255 * (1 - TransitSequence.blackout(partialTick)));
        if (TransitSequence.landingActive()) alpha = Math.max(80, alpha);
        int color = TransitSequence.orbColor();

        pose.pushPose();
        pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
        VertexConsumer orb = buffers.getBuffer(ORB_RENDER_TYPE);
        float rotation = (client.level.getGameTime() + partialTick) * 0.095f;
        for (int layer = 0; layer < 3; layer++) {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotation(rotation + layer * 1.0472f));
            pose.mulPose(Axis.XP.rotation(0.75f + layer * 0.42f));
            pose.mulPose(Axis.ZP.rotation(0.52f - layer * 0.31f));
            float size = radius * (layer == 1 ? 1.08f : 1f);
            pose.scale(size, size, size);
            drawCube(orb, pose.last().pose(), color, alpha, layer);
            pose.popPose();
        }
        pose.popPose();
        buffers.endBatch(ORB_RENDER_TYPE);
    }

    private static void renderTrail(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 camera,
                                    org.joml.Quaternionf cameraRotation, float partialTick) {
        double start;
        double end;
        boolean landing = TransitSequence.landingActive();
        if (landing) {
            end = TransitSequence.landingTicks() + partialTick;
            start = Math.max(0, end - TRAIL_DURATION_MILLIS * 20 / 1_000.0);
        } else {
            long elapsed = TransitSequence.flightElapsedMillis();
            long chargeEnd = dev.szx.dimensionworks.transfer.flight.FlightMotion.ORB_CHARGE_MILLIS;
            start = Math.max(chargeEnd, elapsed - TRAIL_DURATION_MILLIS);
            end = elapsed;
        }
        if (end <= start) return;

        Vector3f rightVector = new Vector3f(1, 0, 0).rotate(cameraRotation).normalize();
        Vec3 right = new Vec3(rightVector.x, rightVector.y, rightVector.z);
        VertexConsumer ribbon = buffers.getBuffer(TRAIL_RENDER_TYPE);
        int color = TransitSequence.orbColor();
        Vec3 previous = trailPosition(start, landing);
        double previousFraction = 0;
        for (int segment = 1; segment <= TRAIL_SEGMENTS; segment++) {
            double fraction = segment / (double) TRAIL_SEGMENTS;
            double sample = start + (end - start) * fraction;
            Vec3 current = trailPosition(sample, landing);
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

    private static Vec3 trailPosition(double sample, boolean landing) {
        return landing
            ? TransitSequence.orbPositionAtLandingTick(sample)
            : TransitSequence.orbPositionAtFlightElapsed(Math.round(sample));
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

    private static void drawCube(VertexConsumer out, Matrix4f pose, int color, int alpha, int layer) {
        int red = (color >> 16) & 0xFF;
        int green = (color >> 8) & 0xFF;
        int blue = color & 0xFF;
        if (layer == 1) {
            red = Math.min(255, red + 45);
            green = Math.min(255, green + 45);
            blue = Math.min(255, blue + 45);
        }
        int opacity = layer == 2 ? alpha / 2 : alpha;
        for (float[] face : FACES) {
            for (int vertex = 0; vertex < 4; vertex++) {
                int offset = vertex * 3;
                out.addVertex(pose, face[offset] * 0.5f, face[offset + 1] * 0.5f, face[offset + 2] * 0.5f)
                    .setColor(red, green, blue, opacity);
            }
        }
    }
}
