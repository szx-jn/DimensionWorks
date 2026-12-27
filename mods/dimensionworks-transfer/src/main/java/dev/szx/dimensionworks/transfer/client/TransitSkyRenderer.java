package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

import java.util.Random;

/** Blends a rising star skybox over the source sky and fades it back into the destination sky. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransitSkyRenderer {
    private static final ResourceLocation VEIL_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_sky_veil.png");
    private static final ResourceLocation STAR_TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_star.png");
    private static final RenderType VEIL_RENDER_TYPE = RenderType.entityTranslucentEmissive(VEIL_TEXTURE, false);
    private static final RenderType STAR_RENDER_TYPE = RenderType.entityTranslucentEmissive(STAR_TEXTURE, false);
    private static final int STAR_COUNT = 360;
    private static final double SKY_RADIUS = 384;
    private static final float[] SKY_MESH = createSkyMesh();
    private static final Star[] STARS = createStars();

    private TransitSkyRenderer() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null) return;
        double blend = TransitSequence.starfieldBlend(client.level.dimension().location());
        if (blend <= 0.001) return;

        PoseStack pose = new PoseStack();
        pose.mulPose(event.getModelViewMatrix());
        MultiBufferSource.BufferSource buffers = client.renderBuffers().bufferSource();
        drawSkyVeil(buffers, pose.last().pose(), blend);
        buffers.endBatch(VEIL_RENDER_TYPE);
        drawStars(buffers, pose, event, blend, client.level.getGameTime());
        buffers.endBatch(STAR_RENDER_TYPE);
    }

    private static void drawSkyVeil(MultiBufferSource buffers, Matrix4f pose, double blend) {
        VertexConsumer out = buffers.getBuffer(VEIL_RENDER_TYPE);
        int alpha = (int) (218 * blend);
        for (int i = 0; i < SKY_MESH.length; i += 5) {
            vertex(out, pose, SKY_MESH[i], SKY_MESH[i + 1], SKY_MESH[i + 2],
                SKY_MESH[i + 3], SKY_MESH[i + 4], 3, 8, 22, alpha);
        }
    }

    private static void drawStars(MultiBufferSource buffers, PoseStack pose, RenderLevelStageEvent event,
                                  double blend, long gameTime) {
        VertexConsumer out = buffers.getBuffer(STAR_RENDER_TYPE);
        long elapsed = TransitSequence.flightActive() || TransitSequence.landingActive()
            ? TransitSequence.flightElapsedMillis() : gameTime * 50;
        for (Star star : STARS) {
            double reveal = FlightMotion.smooth(FlightMotion.progress(blend * 1.4 - star.delay, 0.25));
            if (reveal <= 0.01) continue;
            double vertical = -0.16 + (star.elevation + 0.16) * reveal;
            double horizontal = Math.sqrt(1 - vertical * vertical);
            double x = Math.cos(star.azimuth) * horizontal;
            double z = Math.sin(star.azimuth) * horizontal;
            double twinkle = 0.76 + 0.24 * Math.sin(elapsed * star.twinkleSpeed + star.phase);
            int alpha = (int) (230 * reveal * twinkle);

            pose.pushPose();
            pose.translate(x * SKY_RADIUS, vertical * SKY_RADIUS, z * SKY_RADIUS);
            pose.mulPose(event.getCamera().rotation());
            float size = (float) (star.size * (0.8 + twinkle * 0.2));
            pose.scale(size, size, size);
            Matrix4f model = pose.last().pose();
            vertex(out, model, -0.5f, -0.5f, 0, 0, 1, 204, 232, 255, alpha);
            vertex(out, model, 0.5f, -0.5f, 0, 1, 1, 204, 232, 255, alpha);
            vertex(out, model, 0.5f, 0.5f, 0, 1, 0, 255, 255, 255, alpha);
            vertex(out, model, -0.5f, 0.5f, 0, 0, 0, 255, 255, 255, alpha);
            pose.popPose();
        }
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, float x, float y, float z, float u, float v,
                               int red, int green, int blue, int alpha) {
        out.addVertex(pose, x, y, z)
            .setColor(red, green, blue, alpha)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(0, 0, 1);
    }

    private static float[] createSkyMesh() {
        int latitudeSteps = 14;
        int longitudeSteps = 48;
        float[] mesh = new float[latitudeSteps * longitudeSteps * 4 * 5];
        int cursor = 0;
        for (int latitude = 0; latitude < latitudeSteps; latitude++) {
            double lat0 = latitude * Math.PI * 0.5 / latitudeSteps;
            double lat1 = (latitude + 1) * Math.PI * 0.5 / latitudeSteps;
            for (int longitude = 0; longitude < longitudeSteps; longitude++) {
                double lon0 = longitude * Math.PI * 2 / longitudeSteps;
                double lon1 = (longitude + 1) * Math.PI * 2 / longitudeSteps;
                cursor = addSkyVertex(mesh, cursor, lat0, lon0, 0, 0);
                cursor = addSkyVertex(mesh, cursor, lat0, lon1, 1, 0);
                cursor = addSkyVertex(mesh, cursor, lat1, lon1, 1, 1);
                cursor = addSkyVertex(mesh, cursor, lat1, lon0, 0, 1);
            }
        }
        return mesh;
    }

    private static int addSkyVertex(float[] mesh, int cursor, double latitude, double longitude,
                                    float u, float v) {
        double horizontal = Math.cos(latitude) * SKY_RADIUS;
        mesh[cursor++] = (float) (Math.cos(longitude) * horizontal);
        mesh[cursor++] = (float) (Math.sin(latitude) * SKY_RADIUS);
        mesh[cursor++] = (float) (Math.sin(longitude) * horizontal);
        mesh[cursor++] = u;
        mesh[cursor++] = v;
        return cursor;
    }

    private static Star[] createStars() {
        Random random = new Random(0x5A17C1E5L);
        Star[] stars = new Star[STAR_COUNT];
        for (int i = 0; i < stars.length; i++) {
            stars[i] = new Star(random.nextDouble() * Math.PI * 2,
                0.025 + random.nextDouble() * 0.97,
                random.nextDouble() * 0.65,
                0.5 + random.nextDouble() * 1.5,
                1.8 + random.nextDouble() * 2.8,
                random.nextDouble() * Math.PI * 2);
        }
        return stars;
    }

    private record Star(double azimuth, double elevation, double delay, double size,
                        double twinkleSpeed, double phase) {}
}
