package dev.szx.dimensionworks.airtightheart.mixin.ccb;

import com.simibubi.create.foundation.gui.menu.MenuBase;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = MenuBase.class, remap = false)
public interface MenuBaseAccessor {
    @Accessor(value = "contentHolder", remap = false)
    ItemStack dimensionworks$contentHolder();
}
