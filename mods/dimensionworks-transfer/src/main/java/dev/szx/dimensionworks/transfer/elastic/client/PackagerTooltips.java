package dev.szx.dimensionworks.transfer.elastic.client;

import com.anthonyhilyard.itemborders.config.ItemBordersConfig;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class PackagerTooltips {
    private static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath("create_mobile_packages", "mobile_packager");
    private static final ResourceLocation ELASTIC = ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "elastic_packager");
    private static final ResourceLocation BLOCK = ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "block_packager");
    private static final ResourceLocation ADVANCED = ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "advanced_packager");

    private PackagerTooltips() {}

    @SubscribeEvent
    public static void appendAbility(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = stack.getItem().builtInRegistryHolder().key().location();
        String translation;
        String borderColor;
        if (BASE.equals(id)) {
            translation = "tooltip.dimensionworks_transfer.mobile_packager";
            borderColor = "lightgray";
        } else if (ELASTIC.equals(id)) {
            translation = "tooltip.dimensionworks_transfer.elastic_packager";
            borderColor = "green";
        } else if (BLOCK.equals(id)) {
            translation = "tooltip.dimensionworks_transfer.block_packager";
            borderColor = "blue";
        } else if (ADVANCED.equals(id)) {
            translation = "tooltip.dimensionworks_transfer.advanced_packager.ability";
            borderColor = "20_red_orange_yellow_green_blue_purple";
        } else {
            return;
        }
        TextColor color = ItemBordersConfig.getColor(borderColor);
        event.getToolTip().add(Component.translatable(translation).withStyle(style -> style.withColor(color)));
    }
}
