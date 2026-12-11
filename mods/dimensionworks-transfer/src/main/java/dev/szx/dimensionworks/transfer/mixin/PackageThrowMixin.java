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
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PackageItem.class)
public abstract class PackageThrowMixin {
    @Unique private static final ThreadLocal<Integer> dimensionworks$ordinaryCharge = new ThreadLocal<>();

    @ModifyArg(method = "releaseUsing", at = @At(value = "INVOKE",
        target = "Lcom/simibubi/create/content/logistics/box/PackageEntity;setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V"), index = 0)
    private net.minecraft.world.phys.Vec3 dimensionworks$boostOrdinaryThrow(
            net.minecraft.world.phys.Vec3 velocity) {
        Integer ticks = dimensionworks$ordinaryCharge.get();
        dimensionworks$ordinaryCharge.remove();
        return ticks == null ? velocity : velocity.scale(ParcelThrowRules.throwMultiplier(ticks));
    }

    @Inject(method = "releaseUsing", at = @At("HEAD"), cancellable = true)
    private void dimensionworks$deliver(ItemStack stack, Level level, LivingEntity entity, int remaining, CallbackInfo ci) {
        dimensionworks$ordinaryCharge.remove();
        if (!(entity instanceof Player)) return;
        int ticks = stack.getUseDuration(entity) - remaining;
        if (ParcelThrowRules.usesCinematic(ticks)) {
            if (entity instanceof ServerPlayer player) ParcelDeliveryController.release(player, stack);
            ci.cancel();
        } else if (!level.isClientSide && ticks >= ParcelThrowRules.FULL) {
            dimensionworks$ordinaryCharge.set(ticks);
        }
    }

    @Inject(method = "releaseUsing", at = @At("RETURN"))
    private void dimensionworks$clearThrowContext(ItemStack stack, Level level, LivingEntity entity,
                                                   int remaining, CallbackInfo ci) {
        dimensionworks$ordinaryCharge.remove();
    }
}
