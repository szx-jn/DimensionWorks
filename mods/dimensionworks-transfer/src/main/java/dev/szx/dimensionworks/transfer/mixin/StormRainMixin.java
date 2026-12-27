package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.StormSky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
abstract class StormRainMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void dimensionworks$localRain(float partial, CallbackInfoReturnable<Float> result) {
        if ((Object) this instanceof ClientLevel level) {
            float rain = (float) StormSky.strength(level, partial);
            if (rain > result.getReturnValueF()) result.setReturnValue(rain);
        }
    }
}
