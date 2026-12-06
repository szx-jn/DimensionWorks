package dev.szx.dimensionworks.transfer.mixin;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PackageItem.class)
public abstract class PackageThrowMixin {
    @Inject(method = "releaseUsing", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$deliver(ItemStack stack, Level level, LivingEntity entity, int remaining, CallbackInfo ci) {
        if (!(entity instanceof Player)) return;
        int ticks = stack.getUseDuration(entity) - remaining;
        if (!ParcelThrowRules.usesCinematic(ticks)) return;
        if (entity instanceof ServerPlayer player) ParcelDeliveryController.release(player, stack);
        ci.cancel();
    }
}
