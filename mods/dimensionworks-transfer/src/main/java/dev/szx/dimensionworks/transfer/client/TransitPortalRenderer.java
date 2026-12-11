package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.flight.TransitPortalVisualEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.phys.Vec3;

/** Entity renderer for the client-local, model-layer based transit portal. */
final class TransitPortalRenderer extends EntityRenderer<TransitPortalVisualEntity> {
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
        double pulse = 0.975 + Math.sin(elapsed * 0.0042) * 0.025;
        float scale = (float) (opening * pulse / 9.0);
        model.animate(elapsed);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(entityYaw));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.scale(scale, scale, scale);

        VertexConsumer surface = buffers.getBuffer(
            RenderType.entityTranslucentEmissive(TransitPortalModel.TEXTURE, false));
        model.renderAperture(pose, surface, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);

        VertexConsumer frame = buffers.getBuffer(RenderType.entityCutoutNoCull(TransitPortalModel.TEXTURE));
        model.renderStator(pose, frame, packedLight, OverlayTexture.NO_OVERLAY);

        VertexConsumer rotor = buffers.getBuffer(RenderType.entityCutoutNoCull(TransitPortalModel.TEXTURE));
        model.renderRotor(pose, rotor, packedLight, OverlayTexture.NO_OVERLAY);
        model.renderIris(pose, rotor, packedLight, OverlayTexture.NO_OVERLAY);

        VertexConsumer glow = buffers.getBuffer(RenderType.eyes(TransitPortalModel.TEXTURE));
        model.renderConduits(pose, glow, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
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
