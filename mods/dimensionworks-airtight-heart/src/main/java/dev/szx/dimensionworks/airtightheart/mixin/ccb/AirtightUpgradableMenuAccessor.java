package dev.szx.dimensionworks.airtightheart.mixin.ccb;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradableMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = AirtightUpgradableMenu.class, remap = false)
public interface AirtightUpgradableMenuAccessor {
    @Invoker(value = "syncToClient", remap = false)
    void dimensionworks$syncToClient(ServerPlayer player, ResourceLocation upgradeId);

}
