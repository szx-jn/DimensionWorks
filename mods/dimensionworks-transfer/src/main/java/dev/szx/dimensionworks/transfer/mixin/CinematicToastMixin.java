package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.StationOpening;
import dev.szx.dimensionworks.transfer.client.TutorialOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.ToastComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ToastComponent.class)
abstract class CinematicToastMixin {
    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$deferNotifications(CallbackInfo callback) {
        if (TutorialOverlay.isLocked() || Minecraft.getInstance().screen instanceof StationOpening) callback.cancel();
    }
}
