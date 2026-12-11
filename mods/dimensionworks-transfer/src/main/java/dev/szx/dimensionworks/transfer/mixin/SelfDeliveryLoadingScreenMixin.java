package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.SelfDeliveryClient;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.neoforged.neoforge.client.DimensionTransitionScreenManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Substitutes the active self-delivery page for any dimension route, without global registrations. */
@Mixin(Minecraft.class)
abstract class SelfDeliveryLoadingScreenMixin {
    @Redirect(method = "setLevel", at = @At(value = "INVOKE", target =
        "Lnet/neoforged/neoforge/client/DimensionTransitionScreenManager$ReceivingLevelScreenFactory;create(Ljava/util/function/BooleanSupplier;Lnet/minecraft/client/gui/screens/ReceivingLevelScreen$Reason;)Lnet/minecraft/client/gui/screens/ReceivingLevelScreen;"))
    private ReceivingLevelScreen dimensionworks$selfDeliveryPage(
            DimensionTransitionScreenManager.ReceivingLevelScreenFactory original,
            BooleanSupplier ready, ReceivingLevelScreen.Reason reason) {
        return SelfDeliveryClient.receivingScreen(original, ready, reason);
    }
}
