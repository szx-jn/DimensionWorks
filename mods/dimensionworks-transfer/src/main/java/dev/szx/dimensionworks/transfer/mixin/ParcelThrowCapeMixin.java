package dev.szx.dimensionworks.transfer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
abstract class ParcelThrowCapeMixin extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    protected ParcelThrowCapeMixin(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", shift = At.Shift.AFTER))
    private void dimensionworks$attachCapeToTorso(PoseStack pose, MultiBufferSource buffers, int light,
                                                 AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                                                 float partialTick, float age, float headYaw, float headPitch,
                                                 CallbackInfo ci) {
        if (ParcelThrowClient.isThrowing(player)) getParentModel().body.translateAndRotate(pose);
    }
}
