package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.StormSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.class)
abstract class StormSkyMixin {
    @Inject(method = "getSkyColor", at = @At("RETURN"), cancellable = true)
    private void dimensionworks$sky(Vec3 position, float partial, CallbackInfoReturnable<Vec3> result) {
        result.setReturnValue(StormSky.tint((ClientLevel) (Object) this, result.getReturnValue(), partial, false));
    }

    @Inject(method = "getCloudColor", at = @At("RETURN"), cancellable = true)
    private void dimensionworks$clouds(float partial, CallbackInfoReturnable<Vec3> result) {
        result.setReturnValue(StormSky.tint((ClientLevel) (Object) this, result.getReturnValue(), partial, true));
    }
}
