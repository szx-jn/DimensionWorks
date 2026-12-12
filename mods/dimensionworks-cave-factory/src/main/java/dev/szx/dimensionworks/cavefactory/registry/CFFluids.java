package dev.szx.dimensionworks.cavefactory.registry;

import dev.szx.dimensionworks.cavefactory.DimensionWorksCaveFactory;
import dev.szx.dimensionworks.cavefactory.logic.FactoryDimension;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.registries.DeferredHolder;

import java.util.EnumMap;
import java.util.Map;

public final class CFFluids {
    public record FluidEntry(
        FactoryDimension dimension,
        DeferredHolder<FluidType, FluidType> type,
        DeferredHolder<net.minecraft.world.level.material.Fluid, BaseFlowingFluid.Source> still,
        DeferredHolder<net.minecraft.world.level.material.Fluid, BaseFlowingFluid.Flowing> flowing,
        DeferredHolder<net.minecraft.world.level.block.Block, LiquidBlock> block
    ) {}

    private static final Map<FactoryDimension, FluidEntry> BY_DIMENSION = new EnumMap<>(FactoryDimension.class);
    private static boolean registered;

    private CFFluids() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;
        for (FactoryDimension dimension : FactoryDimension.values()) {
            registerFluid(dimension);
        }
    }

    public static FluidEntry get(FactoryDimension dimension) {
        return BY_DIMENSION.get(dimension);
    }

    public static boolean isFactoryFluid(net.neoforged.neoforge.fluids.FluidStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        for (FluidEntry entry : BY_DIMENSION.values()) {
            if (stack.getFluid() == entry.still().get() || stack.getFluid() == entry.flowing().get()) {
                return true;
            }
        }
        return false;
    }

    private static void registerFluid(FactoryDimension dimension) {
        String id = dimension.fluidId();
        DeferredHolder<FluidType, FluidType> type = DimensionWorksCaveFactory.CFRegistry.FLUID_TYPES.register(
            id,
            () -> new FluidType(FluidType.Properties.create()
                .descriptionId("fluid_type.dimensionworks_cave_factory." + id)
                .density(1_100)
                .viscosity(1_400))
        );

        DeferredHolder<net.minecraft.world.level.material.Fluid, BaseFlowingFluid.Source> still =
            DimensionWorksCaveFactory.CFRegistry.FLUIDS.register(
                id,
                () -> new BaseFlowingFluid.Source(properties(dimension))
            );

        DeferredHolder<net.minecraft.world.level.material.Fluid, BaseFlowingFluid.Flowing> flowing =
            DimensionWorksCaveFactory.CFRegistry.FLUIDS.register(
                id + "_flowing",
                () -> new BaseFlowingFluid.Flowing(properties(dimension))
            );

        DeferredHolder<net.minecraft.world.level.block.Block, LiquidBlock> block =
            DimensionWorksCaveFactory.CFRegistry.BLOCKS.register(
                id,
                () -> new LiquidBlock(still.get(), BlockBehaviour.Properties.ofFullCopy(Blocks.WATER).noLootTable())
            );

        BY_DIMENSION.put(dimension, new FluidEntry(dimension, type, still, flowing, block));
    }

    private static BaseFlowingFluid.Properties properties(FactoryDimension dimension) {
        return new BaseFlowingFluid.Properties(
            () -> BY_DIMENSION.get(dimension).type().get(),
            () -> BY_DIMENSION.get(dimension).still().get(),
            () -> BY_DIMENSION.get(dimension).flowing().get()
        ).block(() -> BY_DIMENSION.get(dimension).block().get());
    }

    public static int colorFor(FactoryDimension dimension) {
        return dimension.fluidColor();
    }
}
