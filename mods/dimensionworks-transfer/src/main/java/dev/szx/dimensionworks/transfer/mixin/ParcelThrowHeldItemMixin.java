package dev.szx.dimensionworks.transfer.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandLayer.class)
abstract class ParcelThrowHeldItemMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V",
        at = @At("HEAD"), cancellable = true)
    private void dimensionworks$freeThrowingHands(PoseStack pose, MultiBufferSource buffers, int light,
                                                 LivingEntity entity, float limbSwing, float limbSwingAmount,
                                                 float partialTick, float age, float headYaw, float headPitch,
                                                 CallbackInfo ci) {
        if (ParcelThrowClient.isThrowing(entity)) ci.cancel();
    }
}
