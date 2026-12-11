package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.client.ParcelSlapClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
abstract class ParcelThrowMovementMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$holdDuringThrow(MoverType type, Vec3 movement, CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (ParcelThrowClient.holdsLocalPlayer(player) || ParcelSlapClient.holdsLocalPlayer(player)
            || dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.holdsLocalPlayer(player)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.resetFallDistance();
            ci.cancel();
        }
    }
}
