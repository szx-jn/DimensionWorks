package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.StormSky;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
abstract class StormCloudMixin {
    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$cloudLayer(CallbackInfo callback) {
        if (StormSky.replacesClouds()) callback.cancel();
    }
}
