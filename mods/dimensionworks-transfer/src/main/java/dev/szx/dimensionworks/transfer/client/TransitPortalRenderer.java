package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.flight.TransitPortalVisualEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.FastColor;
import net.minecraft.world.phys.Vec3;

import java.util.Objects;

/** Entity renderer for the client-local, model-layer based transit portal. */
final class TransitPortalRenderer extends EntityRenderer<TransitPortalVisualEntity> {
    private static volatile ShaderInstance apertureShader;
    private static final RenderStateShard.ShaderStateShard APERTURE_SHADER_STATE =
        new RenderStateShard.ShaderStateShard(() -> Objects.requireNonNull(apertureShader,
            "Transit aperture shader has not been registered"));
    private static final RenderType APERTURE_RENDER_TYPE = createApertureRenderType();
    private final TransitPortalModel model;

    TransitPortalRenderer(EntityRendererProvider.Context context) {
        super(context);
        model = new TransitPortalModel(context.bakeLayer(TransitPortalModel.LAYER));
        shadowRadius = 0;
    }

    @Override
    public void render(TransitPortalVisualEntity entity, float entityYaw, float partialTick,
                       PoseStack pose, MultiBufferSource buffers, int packedLight) {
        if (!TransitSequence.flightActive()) return;
        double opening = TransitSequence.portalOpenProgress();
        if (opening <= 0) return;

        long elapsed = TransitSequence.topElapsedMillis();
        float scale = visualScale();
        model.animate(elapsed);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(entityYaw));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.scale(scale, scale, scale);

        VertexConsumer frame = buffers.getBuffer(RenderType.entityCutoutNoCull(TransitPortalModel.TEXTURE));
        model.renderStator(pose, frame, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        model.renderRotor(pose, frame, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        model.renderIris(pose, frame, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

        model.renderConduits(pose, frame, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        int glowPulse = (int) (48 + 12 * (0.5 + 0.5 * Math.sin(elapsed * 0.003)));
        int glowColor = FastColor.ARGB32.color(glowPulse, 100, 198, 255);
        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(TransitPortalModel.TEXTURE));
        model.renderStator(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowColor);
        model.renderRotor(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowColor);
        model.renderIris(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowColor);
        drawAperture(buffers.getBuffer(APERTURE_RENDER_TYPE), pose, entity, partialTick, scale);
        pose.popPose();
    }

    static float visualScale() {
        double pulse = 0.975 + Math.sin(TransitSequence.topElapsedMillis() * 0.0042) * 0.025;
        return (float) (TransitSequence.portalOpenProgress() * pulse * 1.2);
    }

    static void apertureShaderLoaded(ShaderInstance shader) {
        apertureShader = shader;
    }

    private static RenderType createApertureRenderType() {
        RenderType.CompositeState state = RenderType.CompositeState.builder()
            .setShaderState(APERTURE_SHADER_STATE)
            .setTextureState(new RenderStateShard.TextureStateShard(TransitBackground.TEXTURE, false, false))
            .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
            .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
            .setCullState(RenderStateShard.NO_CULL)
            .setLightmapState(RenderStateShard.NO_LIGHTMAP)
            .setOverlayState(RenderStateShard.NO_OVERLAY)
            .setWriteMaskState(RenderStateShard.COLOR_WRITE)
            .createCompositeState(false);
        return RenderType.create("dimensionworks_transfer_aperture", DefaultVertexFormat.POSITION_TEX_COLOR,
            VertexFormat.Mode.QUADS, 256, false, true, state);
    }

    private static void drawAperture(VertexConsumer surface, PoseStack pose,
                                     TransitPortalVisualEntity entity, float partialTick, float scale) {
        int alpha = (int) (255 * (0.8 + 0.2 * FlightMotion.cameraEnterProgress(
            TransitSequence.topElapsedMillis())));
        double radius = TransitPortalModel.APERTURE_RADIUS_BLOCKS * scale;
        Minecraft client = Minecraft.getInstance();
        double fov = client.options.fov().get();
        double aspect = client.getWindow().getWidth() / (double) client.getWindow().getHeight();
        Vec3 cameraPosition = TransitSequence.cameraFrame(partialTick).absolutePosition();
        double cameraDistance = Math.max(1.0e-3, Math.abs(cameraPosition.y - entity.getY()));
        double uScale = PortalApertureProjection.textureScaleX(radius, cameraDistance, fov, aspect);
        double vScale = PortalApertureProjection.textureScaleY(radius, cameraDistance, fov);
        for (int segment = 0; segment < 64; segment++) {
            double start = Math.PI * 2 * segment / 64;
            double end = Math.PI * 2 * (segment + 1) / 64;
            apertureVertex(surface, pose, 0, 0, alpha, uScale, vScale);
            apertureVertex(surface, pose, (float) Math.cos(start), (float) Math.sin(start), alpha, uScale, vScale);
            apertureVertex(surface, pose, (float) Math.cos(end), (float) Math.sin(end), alpha, uScale, vScale);
            apertureVertex(surface, pose, 0, 0, alpha, uScale, vScale);
        }
    }

    private static void apertureVertex(VertexConsumer surface, PoseStack pose, float x, float y,
                                       int alpha, double uScale, double vScale) {
        var matrix = pose.last().pose();
        surface.addVertex(matrix, x * TransitPortalModel.APERTURE_RADIUS_BLOCKS,
                y * TransitPortalModel.APERTURE_RADIUS_BLOCKS, 0)
            .setColor(255, 255, 255, alpha)
            .setUv((float) (0.5 + x * 0.5 * uScale), (float) (0.5 - y * 0.5 * vScale))
            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
    }

    @Override
    public boolean shouldRender(TransitPortalVisualEntity entity, Frustum frustum,
                                double cameraX, double cameraY, double cameraZ) {
        return TransitSequence.flightActive();
    }

    @Override
    public Vec3 getRenderOffset(TransitPortalVisualEntity entity, float partialTick) {
        return Vec3.ZERO;
    }

    @Override
    public net.minecraft.resources.ResourceLocation getTextureLocation(TransitPortalVisualEntity entity) {
        return TransitPortalModel.TEXTURE;
    }
}
