package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class ParcelDeliveryMovementMixin {
    @Inject(method = "move", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$holdDelivery(MoverType type, Vec3 movement, CallbackInfo callback) {
        if ((Object) this instanceof ServerPlayer player && ParcelDeliveryController.active(player)) {
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
            callback.cancel();
        }
    }
}
