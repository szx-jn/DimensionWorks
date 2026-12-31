package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

final class VioletRiftFeature extends Feature<NoneFeatureConfiguration> {
    VioletRiftFeature() { super(NoneFeatureConfiguration.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (level.getLevel().dimension() != Level.OVERWORLD || level.getLevel().isFlat()) return false;
        int x = context.origin().getX(), z = context.origin().getZ();
        RiftShape rift = RiftShape.at(level.getSeed(), x, z);
        if (!rift.near(x + 8, z + 8)) return false;
        var structures = level.getLevel().structureManager();
        if (level instanceof WorldGenRegion region) structures = structures.forWorldGenRegion(region);
        var pieces = structures.startsForStructure(new ChunkPos(context.origin()), structure -> true).stream()
            .flatMap(start -> start.getPieces().stream()).map(piece -> piece.getBoundingBox().inflatedBy(2)).toList();
        boolean placed = false;
        for (int i = x; i < x + 16; i++) {
            for (int j = z; j < z + 16; j++) {
                int depth = rift.depth(i, j);
                if (depth < 3) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, i, j) - 1;
                int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, i, j) - 1;
                if (ground <= level.getSeaLevel() || top - ground > 3) continue;
                int bedrock = level.getMinBuildHeight();
                if (!pieces.isEmpty()) {
                    var column = new BoundingBox(i, bedrock, j, i, top, j);
                    if (pieces.stream().anyMatch(column::intersects)) continue;
                }
                placed |= carveToBedrock(level, i, j, top, bedrock);
            }
        }
        return placed;
    }

    static boolean carve(LevelAccessor level, int x, int z, int top, int bottom) {
        return carve(level, x, z, top, bottom, false);
    }

    private static boolean carveToBedrock(LevelAccessor level, int x, int z, int top, int bedrockY) {
        if (!carve(level, x, z, top, bedrockY, true)) return false;
        level.setBlock(new BlockPos(x, bedrockY, z), Blocks.BEDROCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        return true;
    }

    private static boolean carve(LevelAccessor level, int x, int z, int top, int bottom, boolean toBedrock) {
        if (bottom + 2 >= top) return false;
        var pos = new BlockPos.MutableBlockPos();
        for (int y = top; y >= bottom - 2; --y) {
            var state = level.getBlockState(pos.set(x, y, z));
            if (state.hasBlockEntity() || (!toBedrock && state.is(Blocks.BEDROCK))) return false;
            if (!toBedrock && !state.getFluidState().isEmpty()) {
                bottom = y + 3;
                break;
            }
        }
        if (bottom + 2 >= top) return false;
        int noise = (x * 73428767 ^ z * 912931) & 255;
        for (int y = top; y > bottom; --y) {
            pos.set(x, y, z);
            if (!level.isEmptyBlock(pos)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        int lining = toBedrock ? 0 : Math.min(14, Math.max(3, (top - bottom) / 2));
        for (int y = bottom; y > bottom - lining; --y) {
            var original = level.getBlockState(pos.set(x, y, z));
            if (original.hasBlockEntity() || original.is(Blocks.BEDROCK) || !original.getFluidState().isEmpty()) break;
            if (y < bottom - 2 && original.isAir()) break;
            Block rock = switch (Math.floorMod(y + x / 5 - z / 8, 9)) {
                case 0, 1 -> Blocks.PURPLE_TERRACOTTA;
                case 2 -> Blocks.BLUE_TERRACOTTA;
                case 3 -> noise < 180 ? Blocks.PURPLE_CONCRETE : Blocks.MAGENTA_TERRACOTTA;
                default -> noise < 130 ? Blocks.DEEPSLATE : Blocks.BLACKSTONE;
            };
            if (noise < 22 && top - bottom > 8) {
                if (y == bottom) rock = Blocks.PURPLE_STAINED_GLASS;
                if (y == bottom - 1) rock = Blocks.SHROOMLIGHT;
            }
            level.setBlock(pos.set(x, y, z), rock.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }
}
