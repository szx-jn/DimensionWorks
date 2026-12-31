package dev.szx.dimensionworks.transfer.worldgen;

import com.mojang.serialization.MapCodec;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class ModChunkGenerators {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, WDTransfer.MOD_ID);
    static {
        FEATURES.register("violet_rift", VioletRiftFeature::new);
        FEATURES.register("nether_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.NETHER));
        FEATURES.register("magnetic_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.MAGNETIC));
        FEATURES.register("primordial_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.PRIMORDIAL));
        FEATURES.register("toxic_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.TOXIC));
        FEATURES.register("abyssal_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.ABYSSAL));
        FEATURES.register("forlorn_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.FORLORN));
        FEATURES.register("candy_logistics_outpost", () -> new LogisticsOutpostFeature(LogisticsOutpostFeature.Theme.CANDY));
    }

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, WDTransfer.MOD_ID);

    public static final DeferredHolder<MapCodec<? extends ChunkGenerator>, MapCodec<? extends ChunkGenerator>> VOID =
            CHUNK_GENERATORS.register("void", () -> VoidChunkGenerator.CODEC);

    private ModChunkGenerators() {
    }
}
