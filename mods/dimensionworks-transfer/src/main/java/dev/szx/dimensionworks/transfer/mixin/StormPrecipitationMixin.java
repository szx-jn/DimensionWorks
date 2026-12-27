package dev.szx.dimensionworks.transfer.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.szx.dimensionworks.transfer.worldgen.StormEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
abstract class StormPrecipitationMixin {
    // 保留原版屋顶、高度与群系降水检查，只改变当前坐标的降雨判定。
    @ModifyExpressionValue(method = "isRainingAt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;isRaining()Z"))
    private boolean dimensionworks$rainHere(boolean rain, BlockPos pos) {
        return rain || (Object) this instanceof ServerLevel level && StormEvents.rainingAt(level, pos);
    }
}
