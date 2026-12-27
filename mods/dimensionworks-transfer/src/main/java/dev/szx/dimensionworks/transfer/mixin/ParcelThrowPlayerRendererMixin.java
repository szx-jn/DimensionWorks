package dev.szx.dimensionworks.transfer.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.client.ParcelThrowRig;
import dev.szx.dimensionworks.transfer.client.StationOpening;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerRenderer.class)
abstract class ParcelThrowPlayerRendererMixin {
    @WrapMethod(method = "render(Lnet/minecraft/client/player/AbstractClientPlayer;FFLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V")
    private void dimensionworks$restoreThrowPose(AbstractClientPlayer player, float yaw, float partialTick,
                                                PoseStack stack, MultiBufferSource buffers, int light,
                                                Operation<Void> original) {
        if (ParcelThrowClient.isThrowing(player) || StationOpening.actor(player)) {
            ParcelThrowRig.withRestoredPose(((PlayerRenderer) (Object) this).getModel(),
                () -> original.call(player, yaw, partialTick, stack, buffers, light));
        } else {
            original.call(player, yaw, partialTick, stack, buffers, light);
        }
    }

    @Inject(method = "setupRotations(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;FFFF)V",
        at = @At("HEAD"), cancellable = true)
    private void dimensionworks$orientThrower(AbstractClientPlayer player, PoseStack stack, float age, float yaw,
                                             float partialTick, float scale, CallbackInfo ci) {
        if (StationOpening.actor(player)) {
            StationOpening.orient(stack);
            ci.cancel();
        } else if (ParcelThrowClient.orientThrower(player, stack)) ci.cancel();
    }

    @Inject(method = "getRenderOffset(Lnet/minecraft/client/player/AbstractClientPlayer;F)Lnet/minecraft/world/phys/Vec3;",
        at = @At("HEAD"), cancellable = true)
    private void dimensionworks$removeCrouchOffset(AbstractClientPlayer player, float partialTick,
                                                  CallbackInfoReturnable<Vec3> ci) {
        if (ParcelThrowClient.isThrowing(player)) ci.setReturnValue(Vec3.ZERO);
    }
}
