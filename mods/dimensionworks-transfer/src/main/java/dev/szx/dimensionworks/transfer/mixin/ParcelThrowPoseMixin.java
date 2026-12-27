package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.client.ParcelSlapClient;
import dev.szx.dimensionworks.transfer.client.StationOpening;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class ParcelThrowPoseMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void dimensionworks$poseParcel(LivingEntity entity, float limbSwing, float limbSwingAmount,
                                          float age, float headYaw, float headPitch, CallbackInfo callback) {
        PlayerModel<?> model = (PlayerModel<?>) (Object) this;
        if (StationOpening.actor(entity)) {
            StationOpening.pose(model);
            return;
        }
        ParcelThrowClient.applyParcelPose(entity, model);
        ParcelSlapClient.pose(entity, model);
    }
}
