package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import net.minecraft.client.model.PlayerModel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerModel.class)
public abstract class ParcelThrowPoseMixin {
    @Inject(method = "setupAnim", at = @At("TAIL"))
    private void dimensionworks$poseParcel(CallbackInfo callback) {
        ParcelThrowClient.applyParcelPose((PlayerModel<?>) (Object) this);
    }
}
