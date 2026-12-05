package dev.szx.dimensionworks.transfer.elastic.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TranscendentRarityTooltip {
    private TranscendentRarityTooltip() {}

    @SubscribeEvent
    public static void appendQuality(ItemTooltipEvent event) {
        if (!event.getItemStack().getRarity().name().equals("DIMENSIONWORKS_TRANSFER_TRANSCENDENT")) return;
        if (event.getToolTip().isEmpty()) return;
        Component itemName = event.getToolTip().getFirst();
        event.getToolTip().set(0, itemName.copy().withStyle(TranscendentRarityStyle::apply));
        event.getToolTip().add(1,
            Component.translatable("rarity.dimensionworks_transfer.transcendent")
                .withStyle(TranscendentRarityStyle::apply));
    }
}
