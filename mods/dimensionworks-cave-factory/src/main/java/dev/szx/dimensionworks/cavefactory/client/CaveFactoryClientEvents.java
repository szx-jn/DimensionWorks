package dev.szx.dimensionworks.cavefactory.client;

import dev.szx.dimensionworks.cavefactory.DimensionWorksCaveFactory;
import dev.szx.dimensionworks.cavefactory.logic.FactoryDimension;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import java.util.Map;

@EventBusSubscriber(
    modid = DimensionWorksCaveFactory.MOD_ID,
    bus = EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT
)
public final class CaveFactoryClientEvents {
    static final Map<String, Integer> MOLTEN_COLORS = Map.ofEntries(
        Map.entry("iron", 0xC0764A), Map.entry("copper", 0xB76744), Map.entry("gold", 0xC8A95E),
        Map.entry("netherite", 0x61534D), Map.entry("zinc", 0xA1AA9E), Map.entry("brass", 0xB79C5C),
        Map.entry("tin", 0xABB6B1), Map.entry("lead", 0x757E7C), Map.entry("osmium", 0x81988F),
        Map.entry("uranium", 0x7E9152), Map.entry("bronze", 0x996C4A), Map.entry("steel", 0x9BA39A),
        Map.entry("refined_obsidian", 0x6A617A), Map.entry("refined_glowstone", 0xC2A25E),
        Map.entry("scarlet_neodymium", 0xA95C53), Map.entry("azure_neodymium", 0x6D8B8F),
        Map.entry("totemic_gold", 0xB8A069), Map.entry("poseidite", 0x628B95),
        Map.entry("shulkerate", 0x8A748C), Map.entry("sculkium", 0x427A6B),
        Map.entry("eternium", 0xC1C0AE)
    );

    private CaveFactoryClientEvents() {}

    @SubscribeEvent
    public static void registerFluidExtensions(net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent event) {
        for (var dimension : FactoryDimension.values()) {
            event.registerFluidType(new net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions() {
                @Override public ResourceLocation getStillTexture() { return ResourceLocation.withDefaultNamespace("block/water_still"); }
                @Override public ResourceLocation getFlowingTexture() { return ResourceLocation.withDefaultNamespace("block/water_flow"); }
                @Override public int getTintColor() { return dev.szx.dimensionworks.cavefactory.registry.CFFluids.colorFor(dimension); }
            }, dev.szx.dimensionworks.cavefactory.registry.CFFluids.get(dimension).type().get());
        }
    }
}
