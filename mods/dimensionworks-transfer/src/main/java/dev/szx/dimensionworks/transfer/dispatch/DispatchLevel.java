package dev.szx.dimensionworks.transfer.dispatch;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.mixin.MinecraftServerAccess;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Comparator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;

/** Loads a destination's owning datapack definition, without copying third-party generators. */
public final class DispatchLevel {
    private DispatchLevel() {}

    public static List<ResourceLocation> availableDimensions(MinecraftServer server) {
        Set<ResourceLocation> dimensions = new HashSet<>(
            server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).keySet());
        String prefix = "dimension/";
        String suffix = ".json";
        server.getResourceManager().listResources("dimension", id -> id.getPath().endsWith(suffix)).keySet()
            .forEach(resource -> {
                String path = resource.getPath();
                if (path.startsWith(prefix)) path = path.substring(prefix.length());
                if (path.endsWith(suffix)) path = path.substring(0, path.length() - suffix.length());
                if (!path.isBlank()) dimensions.add(ResourceLocation.fromNamespaceAndPath(resource.getNamespace(), path));
            });
        dimensions.remove(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_LEVEL.location());
        return dimensions.stream().sorted(Comparator.comparing(ResourceLocation::toString)).toList();
    }

    public static ServerLevel getOrLoad(MinecraftServer server, ResourceKey<Level> key) throws IOException {
        ServerLevel existing = server.getLevel(key);
        if (existing != null) return existing;
        LevelStem stem = server.registryAccess().registryOrThrow(Registries.LEVEL_STEM).get(key.location());
        if (stem == null) {
            var resource = server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(
                key.location().getNamespace(), "dimension/" + key.location().getPath() + ".json"));
            if (resource.isEmpty()) return null;
            try (var reader = resource.get().openAsReader()) {
                stem = LevelStem.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()),
                    JsonParser.parseReader(reader)).getOrThrow(error -> new IOException("Cannot decode destination dimension " + key.location() + ": " + error));
            }
        }
        MinecraftServerAccess access = (MinecraftServerAccess) server;
        var worldData = server.getWorldData();
        ServerLevel level = new ServerLevel(server, access.dimensionworks$executor(), access.dimensionworks$storage(),
            new DerivedLevelData(worldData, worldData.overworldData()), key, stem,
            LoggerChunkProgressListener.create(0), worldData.isDebugWorld(),
            BiomeManager.obfuscateSeed(worldData.worldGenOptions().seed()), List.of(), false,
            server.overworld().getRandomSequences());
        server.overworld().getWorldBorder().addListener(new BorderChangeListener.DelegateBorderChangeListener(level.getWorldBorder()));
        level.getWorldBorder().applySettings(server.overworld().getWorldBorder().createSettings());
        access.dimensionworks$levels().put(key, level);
        server.markWorldsDirty();
        NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
        return level;
    }
}
