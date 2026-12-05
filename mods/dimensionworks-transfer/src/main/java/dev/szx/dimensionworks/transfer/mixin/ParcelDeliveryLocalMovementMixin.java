package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LocalPlayer.class)
public abstract class ParcelDeliveryLocalMovementMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$holdDelivery(MoverType type, Vec3 movement, CallbackInfo callback) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        if (ParcelThrowClient.holdsMovement(player)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            callback.cancel();
        }
    }
}
