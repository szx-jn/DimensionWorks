package dev.szx.dimensionworks.cavefactory.registry;

import dev.szx.dimensionworks.cavefactory.DimensionWorksCaveFactory;
import dev.szx.dimensionworks.cavefactory.item.FluidAmpouleItem;
import dev.szx.dimensionworks.cavefactory.item.ModuleItem;
import dev.szx.dimensionworks.cavefactory.logic.FactoryDimension;
import dev.szx.dimensionworks.cavefactory.logic.FactoryModule;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@net.neoforged.fml.common.EventBusSubscriber(modid = DimensionWorksCaveFactory.MOD_ID,
    bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class CFItems {
    @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void keepDedicatedItemsInSharedTab(net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().location().equals(CREATIVE_TAB.getId())) return;
        java.util.function.Predicate<ItemStack> dedicated = stack -> {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
            return id != null && (id.getNamespace().equals("dimensionworks") || id.getNamespace().startsWith("dimensionworks_") || id.getNamespace().equals("kubejs"));
        };
        if (event.getTabKey() == net.minecraft.world.item.CreativeModeTabs.SEARCH) {
            // 搜索页父项是实际展示列表；统一按物品类型保留一份默认物品栈。
            var dedicatedItems = new java.util.LinkedHashSet<Item>();
            event.getParentEntries().stream().filter(dedicated).forEach(stack -> dedicatedItems.add(stack.getItem()));
            event.getParentEntries().stream().filter(dedicated).toList()
                .forEach(stack -> event.remove(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
            dedicatedItems.stream()
                .filter(item -> !"dimensionworks_mek_stress:gas_output".equals(
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString()))
                .forEach(item -> event.accept(new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
            return;
        }
        java.util.stream.Stream.concat(event.getParentEntries().stream(), event.getSearchEntries().stream())
            .filter(dedicated).toList()
            .forEach(stack -> event.remove(stack, CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS));
    }


    private static final Map<FactoryDimension, DeferredHolder<Item, Item>> MATRICES = new EnumMap<>(FactoryDimension.class);
    private static final Map<FactoryDimension, DeferredHolder<Item, Item>> RESIDUES = new EnumMap<>(FactoryDimension.class);
    private static final Map<FactoryModule, DeferredHolder<Item, Item>> MODULES =
        new EnumMap<>(FactoryModule.class);
    private static final List<DeferredHolder<Item, ? extends Item>> CREATIVE_ORDER = new ArrayList<>();

    public static DeferredHolder<Item, FluidAmpouleItem> FLUID_AMPOULE;
    public static DeferredHolder<Item, Item> DIMENSIONWORKS_EMBLEM;
    public static DeferredHolder<CreativeModeTab, CreativeModeTab> CREATIVE_TAB;

    private static boolean registered;

    private CFItems() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        for (FactoryDimension dimension : FactoryDimension.values()) {
            MATRICES.put(
                dimension,
                registerSimpleItem(dimension.matrixId(), new Item.Properties().stacksTo(64))
            );
            RESIDUES.put(
                dimension,
                registerSimpleItem(dimension.residueId(), new Item.Properties().stacksTo(64))
            );
        }

        FLUID_AMPOULE = DimensionWorksCaveFactory.CFRegistry.ITEMS.register(
            "fluid_ampoule",
            () -> new FluidAmpouleItem(new Item.Properties().stacksTo(16))
        );
        CREATIVE_ORDER.add(FLUID_AMPOULE);
        DIMENSIONWORKS_EMBLEM = registerSimpleItem("dimensionworks_emblem", new Item.Properties().stacksTo(1));

        for (FactoryModule module : FactoryModule.values()) {
            DeferredHolder<Item, Item> holder = DimensionWorksCaveFactory.CFRegistry.ITEMS.register(
                module.id(),
                () -> new ModuleItem(module, new Item.Properties().stacksTo(1))
            );
            MODULES.put(module, holder);
            CREATIVE_ORDER.add(holder);
        }

        CREATIVE_TAB = DimensionWorksCaveFactory.CFRegistry.CREATIVE_TABS.register(
            "main",
            () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.dimensionworks_cave_factory"))
                .icon(() -> new ItemStack(DIMENSIONWORKS_EMBLEM.get()))
                .displayItems((parameters, output) -> {
                    // One shared tab for all pack-owned namespaces, including future additions.
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.entrySet().stream()
                        .filter(entry -> entry.getKey().location().getNamespace().equals("dimensionworks")
                            || entry.getKey().location().getNamespace().startsWith("dimensionworks_")
                            || entry.getKey().location().getNamespace().equals("kubejs"))
                        .filter(entry -> !entry.getKey().location().toString().equals("dimensionworks_mek_stress:gas_output"))
                        .sorted(java.util.Comparator.comparing(entry -> entry.getKey().location().toString()))
                        .forEach(entry -> output.accept(entry.getValue()));
                })
                .build()
        );
    }

    public static DeferredHolder<Item, Item> matrix(FactoryDimension dimension) {
        return MATRICES.get(dimension);
    }

    public static DeferredHolder<Item, Item> residue(FactoryDimension dimension) {
        return RESIDUES.get(dimension);
    }

    public static DeferredHolder<Item, Item> module(FactoryModule module) {
        return MODULES.get(module);
    }

    private static DeferredHolder<Item, Item> registerSimpleItem(String id, Item.Properties properties) {
        DeferredHolder<Item, Item> holder = DimensionWorksCaveFactory.CFRegistry.ITEMS.register(
            id,
            () -> new Item(properties)
        );
        CREATIVE_ORDER.add(holder);
        return holder;
    }
}
