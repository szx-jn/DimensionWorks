package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.List;

final class LogisticsOutpostFeature extends Feature<NoneFeatureConfiguration> {
    private static final int HALF_WIDTH = 5;
    private static final int HALF_DEPTH = 4;
    private final Theme theme;

    LogisticsOutpostFeature(Theme theme) {
        super(NoneFeatureConfiguration.CODEC);
        this.theme = theme;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        if (!level.getLevel().dimension().location().equals(theme.dimension)) return false;

        int chunkX = context.origin().getX() & ~15;
        int chunkZ = context.origin().getZ() & ~15;
        int centerX = chunkX + 7 + context.random().nextInt(3);
        int centerZ = chunkZ + 7 + context.random().nextInt(3);
        List<BoundingBox> protectedStructures = collectNearbyStructureBounds(level, centerX, centerZ);
        int baseY = findFloor(level, centerX, centerZ, protectedStructures);
        if (baseY == Integer.MIN_VALUE) return false;

        buildDeck(level, centerX, baseY, centerZ);
        switch (theme) {
            case NETHER -> buildNetherShed(level, centerX, baseY, centerZ);
            case MAGNETIC -> buildMagneticTransfer(level, centerX, baseY, centerZ);
            case PRIMORDIAL -> buildPrimordialDepot(level, centerX, baseY, centerZ);
            case TOXIC -> buildToxicAirlock(level, centerX, baseY, centerZ);
            case ABYSSAL -> buildAbyssalDock(level, centerX, baseY, centerZ);
            case FORLORN -> buildForlornShelter(level, centerX, baseY, centerZ);
            case CANDY -> buildCandySortingShed(level, centerX, baseY, centerZ);
        }
        placeSupplyBarrel(level, centerX + 2, baseY + 1, centerZ - 1);
        return true;
    }

    private List<BoundingBox> collectNearbyStructureBounds(WorldGenLevel level, int centerX, int centerZ) {
        var structures = level.getLevel().structureManager();
        if (level instanceof WorldGenRegion region) structures = structures.forWorldGenRegion(region);

        BoundingBox searchArea = new BoundingBox(
                centerX - HALF_WIDTH - 2, level.getMinBuildHeight(), centerZ - HALF_DEPTH - 2,
                centerX + HALF_WIDTH + 2, level.getMaxBuildHeight() - 1, centerZ + HALF_DEPTH + 2);
        List<BoundingBox> bounds = new ArrayList<>();
        int chunkX = centerX >> 4;
        int chunkZ = centerZ >> 4;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                ChunkPos chunkPos = new ChunkPos(chunkX + dx, chunkZ + dz);
                structures.startsForStructure(chunkPos, structure -> true).stream()
                        .flatMap(start -> start.getPieces().stream())
                        .map(piece -> piece.getBoundingBox().inflatedBy(2))
                        .filter(box -> box.intersects(searchArea))
                        .forEach(bounds::add);
            }
        }
        return bounds;
    }

    private int findFloor(WorldGenLevel level, int centerX, int centerZ, List<BoundingBox> protectedStructures) {
        int minY = level.getMinBuildHeight() + 8;
        int maxY = level.getMaxBuildHeight() - 9;
        for (int y = maxY; y >= minY; y -= 2) {
            BoundingBox candidate = new BoundingBox(
                    centerX - HALF_WIDTH, y, centerZ - HALF_DEPTH,
                    centerX + HALF_WIDTH, y + 7, centerZ + HALF_DEPTH);
            if (protectedStructures.stream().noneMatch(candidate::intersects)
                    && hasDeckSite(level, centerX, y, centerZ)) return y;
        }
        return Integer.MIN_VALUE;
    }

    private boolean hasDeckSite(WorldGenLevel level, int centerX, int y, int centerZ) {
        for (int dx = -HALF_WIDTH; dx <= HALF_WIDTH; dx++) {
            for (int dz = -HALF_DEPTH; dz <= HALF_DEPTH; dz++) {
                int x = centerX + dx;
                int z = centerZ + dz;
                int surfaceY = highestSupport(level, x, y, z);
                if (surfaceY == Integer.MIN_VALUE || y - 1 - surfaceY > 3) return false;
                for (int dy = 0; dy <= 7; dy++) {
                    BlockState state = level.getBlockState(new BlockPos(x, y + dy, z));
                    if (!state.isAir() && !isAllowedAbyssalWater(state)) return false;
                    if (state.hasBlockEntity()) return false;
                    if (!fluidAllowed(state)) return false;
                }
            }
        }
        return true;
    }

    private int highestSupport(WorldGenLevel level, int x, int y, int z) {
        for (int dy = 1; dy <= 4; dy++) {
            BlockPos pos = new BlockPos(x, y - dy, z);
            BlockState state = level.getBlockState(pos);
            if (!fluidAllowed(state) || state.hasBlockEntity()) return Integer.MIN_VALUE;
            if (state.blocksMotion()) return y - dy;
        }
        return Integer.MIN_VALUE;
    }

    private boolean fluidAllowed(BlockState state) {
        if (state.getFluidState().isEmpty()) return true;
        return theme == Theme.ABYSSAL && state.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
    }

    private boolean isAllowedAbyssalWater(BlockState state) {
        return theme == Theme.ABYSSAL && state.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
    }

    private void buildDeck(WorldGenLevel level, int cx, int y, int cz) {
        for (int dx = -HALF_WIDTH; dx <= HALF_WIDTH; dx++) {
            for (int dz = -HALF_DEPTH; dz <= HALF_DEPTH; dz++) {
                int x = cx + dx;
                int z = cz + dz;
                int surfaceY = highestSupport(level, x, y, z);
                for (int supportY = surfaceY + 1; supportY < y; supportY++) {
                    set(level, x, supportY, z, theme.foundation);
                }
                boolean edge = Math.abs(dx) == HALF_WIDTH || Math.abs(dz) == HALF_DEPTH;
                set(level, x, y, z, edge ? theme.trim : theme.floor);
                if (edge && !((Math.abs(dx) == HALF_WIDTH && dz == 0)
                        || (Math.abs(dz) == HALF_DEPTH && dx == 0))) {
                    set(level, x, y + 1, z, theme.fence);
                }
            }
        }
        for (int dx = -4; dx <= 4; dx += 8) {
            for (int dz = -3; dz <= 3; dz += 6) {
                set(level, cx + dx, y + 1, cz + dz, theme.support);
                set(level, cx + dx, y + 2, cz + dz, theme.support);
            }
        }
    }

    private void buildNetherShed(WorldGenLevel level, int cx, int y, int cz) {
        buildCabin(level, cx, y, cz);
        for (int dx : new int[] {-4, 4}) {
            for (int dy = 1; dy <= 5; dy++) set(level, cx + dx, y + dy, cz - 3, theme.support);
            set(level, cx + dx, y + 5, cz - 2, Blocks.CHAIN);
        }
        for (int dx = -2; dx <= 2; dx++) {
            set(level, cx + dx, y + 1, cz + 3, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        }
        set(level, cx - 4, y + 2, cz - 3, theme.lamp);
        set(level, cx + 4, y + 2, cz - 3, theme.lamp);
    }

    private void buildMagneticTransfer(WorldGenLevel level, int cx, int y, int cz) {
        for (int dx : new int[] {-4, 4}) {
            for (int dz : new int[] {-2, 2}) {
                for (int dy = 1; dy <= 5; dy++) set(level, cx + dx, y + dy, cz + dz, theme.support);
                set(level, cx + dx, y + 5, cz + dz, Blocks.CHAIN);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            set(level, cx + dx, y + 5, cz - 2, theme.trim);
            set(level, cx + dx, y + 5, cz + 2, theme.trim);
            set(level, cx + dx, y + 1, cz, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        }
        for (int dx : new int[] {-2, 2}) {
            set(level, cx + dx, y + 3, cz - 2, Blocks.CHAIN);
            set(level, cx + dx, y + 3, cz + 2, Blocks.CHAIN);
        }
        set(level, cx - 4, y + 1, cz, theme.lamp);
        set(level, cx + 4, y + 1, cz, theme.lamp);
        buildBench(level, cx - 3, y + 1, cz + 2);
    }

    private void buildPrimordialDepot(WorldGenLevel level, int cx, int y, int cz) {
        buildCabin(level, cx, y, cz);
        for (int dx : new int[] {-4, 4}) {
            for (int dz : new int[] {-3, 3}) {
                set(level, cx + dx, y + 1, cz + dz, theme.support);
                set(level, cx + dx, y + 2, cz + dz, theme.support);
                set(level, cx + dx, y + 3, cz + dz, theme.support);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            set(level, cx + dx, y + 4, cz + 3, theme.roof);
            if (Math.abs(dx) % 2 == 0) set(level, cx + dx, y + 4, cz + 4, theme.accent);
        }
        set(level, cx - 4, y + 1, cz, theme.lamp);
        set(level, cx + 4, y + 1, cz, theme.lamp);
        buildBench(level, cx - 3, y + 1, cz + 2);
    }

    private void buildToxicAirlock(WorldGenLevel level, int cx, int y, int cz) {
        buildCabin(level, cx, y, cz);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = 1; dy <= 3; dy++) {
                set(level, cx + dx, y + dy, cz + 3, theme.wall);
            }
        }
        set(level, cx, y + 1, cz + 3, Blocks.SPRUCE_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(level, cx, y + 2, cz + 3, Blocks.SPRUCE_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int dx : new int[] {-1, 1}) {
            set(level, cx + dx, y + 2, cz + 4, theme.glass);
            set(level, cx + dx, y + 1, cz + 4, theme.trim);
        }
        set(level, cx, y + 3, cz + 4, theme.lamp);
        set(level, cx - 4, y + 2, cz, theme.lamp);
    }

    private void buildAbyssalDock(WorldGenLevel level, int cx, int y, int cz) {
        for (int dx : new int[] {-4, 4}) {
            for (int dz : new int[] {-3, 3}) {
                for (int dy = 1; dy <= 6; dy++) set(level, cx + dx, y + dy, cz + dz, theme.support);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            set(level, cx + dx, y + 6, cz - 3, theme.trim);
            set(level, cx + dx, y + 6, cz + 3, theme.trim);
            set(level, cx + dx, y + 4, cz, theme.support);
            set(level, cx + dx, y + 5, cz, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        }
        for (int dz = -3; dz <= 3; dz++) {
            set(level, cx - 4, y + 6, cz + dz, theme.trim);
            set(level, cx + 4, y + 6, cz + dz, theme.trim);
        }
        for (int dy = 1; dy <= 5; dy++) {
            set(level, cx - 4, y + dy, cz, Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        }
        set(level, cx - 4, y + 6, cz, theme.lamp);
        set(level, cx + 4, y + 6, cz, theme.lamp);
        buildBench(level, cx + 2, y + 6, cz + 1);
    }

    private void buildForlornShelter(WorldGenLevel level, int cx, int y, int cz) {
        buildCabin(level, cx, y, cz);
        for (int dx = -4; dx <= 4; dx++) {
            set(level, cx + dx, y + 1, cz - 4, theme.support);
            set(level, cx + dx, y + 2, cz - 4, theme.support);
            set(level, cx + dx, y + 3, cz - 4, theme.support);
            set(level, cx + dx, y + 4, cz - 4, theme.support);
            set(level, cx + dx, y + 5, cz - 4, theme.trim);
        }
        for (int dx : new int[] {-4, 4}) {
            set(level, cx + dx, y + 1, cz + 3, theme.support);
            set(level, cx + dx, y + 2, cz + 2, theme.support);
            set(level, cx + dx, y + 3, cz + 1, theme.support);
        }
        set(level, cx - 4, y + 2, cz, theme.lamp);
        set(level, cx + 4, y + 2, cz, theme.lamp);
    }

    private void buildCandySortingShed(WorldGenLevel level, int cx, int y, int cz) {
        for (int dx : new int[] {-4, 4}) {
            for (int dz : new int[] {-3, 3}) {
                for (int dy = 1; dy <= 4; dy++) set(level, cx + dx, y + dy, cz + dz, theme.support);
                set(level, cx + dx, y + 5, cz + dz, theme.accent);
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            BlockState stripe = Math.floorMod(dx, 2) == 0
                    ? theme.roof.defaultBlockState() : theme.accent.defaultBlockState();
            for (int dz = -3; dz <= 3; dz++) set(level, cx + dx, y + 5, cz + dz, stripe);
        }
        for (int dx = -3; dx <= 3; dx++) {
            set(level, cx + dx, y + 1, cz, Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
        }
        set(level, cx - 4, y + 1, cz - 3, theme.lamp);
        set(level, cx + 4, y + 1, cz + 3, theme.lamp);
        buildBench(level, cx - 3, y + 1, cz + 2);
    }

    private void buildCabin(WorldGenLevel level, int cx, int y, int cz) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) != 3 && Math.abs(dz) != 2) continue;
                for (int dy = 1; dy <= 3; dy++) {
                    if (dz == 2 && dx == 0 && dy <= 2) continue;
                    BlockState wall = dy == 2 && (Math.abs(dx) == 2 || (dx == 0 && dz == -2))
                            ? theme.glass.defaultBlockState() : theme.wall.defaultBlockState();
                    set(level, cx + dx, y + dy, cz + dz, wall);
                }
            }
        }
        for (int dx = -4; dx <= 4; dx++) {
            set(level, cx + dx, y + 4, cz - 3, theme.roof);
            set(level, cx + dx, y + 4, cz + 3, theme.roof);
            set(level, cx + dx, y + 5, cz, theme.roof);
        }
        for (int dz = -2; dz <= 2; dz++) {
            set(level, cx - 4, y + 4, cz + dz, theme.slab);
            set(level, cx + 4, y + 4, cz + dz, theme.slab);
        }
        BlockState lowerDoor = Blocks.OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        BlockState upperDoor = lowerDoor.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        set(level, cx, y + 1, cz + 2, lowerDoor);
        set(level, cx, y + 2, cz + 2, upperDoor);
        for (int dx : new int[] {-4, 4}) {
            set(level, cx + dx, y + 1, cz - 3, theme.lamp);
        }
        buildBench(level, cx - 2, y + 1, cz);
    }

    private void buildBench(WorldGenLevel level, int x, int y, int z) {
        set(level, x, y, z, theme.accent);
        set(level, x + 1, y, z, theme.accent);
        set(level, x, y + 1, z, theme.lamp);
    }

    private void placeSupplyBarrel(WorldGenLevel level, int x, int y, int z) {
        BlockPos pos = new BlockPos(x, y, z);
        level.setBlock(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.NORTH), 2);
        if (level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel) {
            barrel.setItem(0, new ItemStack(Items.BREAD, 4));
            barrel.setItem(1, new ItemStack(Items.TORCH, 16));
            barrel.setItem(2, new ItemStack(Items.SPRUCE_PLANKS, 16));
            barrel.setItem(3, new ItemStack(Items.LADDER, 8));
            barrel.setItem(4, new ItemStack(Items.COOKED_COD, 3));
        }
    }

    private void set(WorldGenLevel level, int x, int y, int z, Block block) {
        set(level, x, y, z, block.defaultBlockState());
    }

    private void set(WorldGenLevel level, int x, int y, int z, BlockState state) {
        level.setBlock(new BlockPos(x, y, z), state, 2);
    }

    enum Theme {
        NETHER("minecraft:the_nether", Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BASALT,
                Blocks.BLACKSTONE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.POLISHED_BLACKSTONE_BRICK_SLAB,
                Blocks.BASALT, Blocks.CRIMSON_PLANKS, Blocks.RED_NETHER_BRICKS, Blocks.RED_STAINED_GLASS,
                Blocks.IRON_BARS, Blocks.SOUL_LANTERN),
        MAGNETIC("alex_caves_dimensions:magnetic_caves", Blocks.LIGHT_GRAY_CONCRETE, Blocks.CUT_COPPER,
                Blocks.CYAN_TERRACOTTA, Blocks.EXPOSED_CUT_COPPER, Blocks.CUT_COPPER_SLAB,
                Blocks.COPPER_BLOCK, Blocks.LIGHT_BLUE_CONCRETE, Blocks.CYAN_CONCRETE,
                Blocks.LIGHT_BLUE_STAINED_GLASS, Blocks.IRON_BARS, Blocks.SEA_LANTERN),
        PRIMORDIAL("alex_caves_dimensions:primordial_caves", Blocks.COBBLED_DEEPSLATE, Blocks.STRIPPED_SPRUCE_LOG,
                Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB,
                Blocks.STRIPPED_OAK_LOG, Blocks.HAY_BLOCK, Blocks.HAY_BLOCK, Blocks.GLASS,
                Blocks.SPRUCE_FENCE, Blocks.LANTERN),
        TOXIC("alex_caves_dimensions:toxic_caves", Blocks.TUFF_BRICKS, Blocks.IRON_BLOCK,
                Blocks.GRAY_CONCRETE, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB,
                Blocks.IRON_BLOCK, Blocks.LIME_CONCRETE, Blocks.LIME_STAINED_GLASS,
                Blocks.LIME_STAINED_GLASS, Blocks.IRON_BARS, Blocks.SEA_LANTERN),
        ABYSSAL("alex_caves_dimensions:abyssal_chasm", Blocks.DARK_PRISMARINE, Blocks.PRISMARINE_BRICKS,
                Blocks.PRISMARINE, Blocks.DARK_PRISMARINE, Blocks.DARK_PRISMARINE_SLAB,
                Blocks.POLISHED_BASALT, Blocks.CYAN_TERRACOTTA, Blocks.LIGHT_BLUE_STAINED_GLASS,
                Blocks.CYAN_STAINED_GLASS, Blocks.IRON_BARS, Blocks.SEA_LANTERN),
        FORLORN("alex_caves_dimensions:forlorn_hollows", Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS,
                Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_TILES, Blocks.DEEPSLATE_TILE_SLAB,
                Blocks.STRIPPED_DARK_OAK_LOG, Blocks.GRAY_WOOL, Blocks.GRAY_STAINED_GLASS,
                Blocks.GRAY_STAINED_GLASS, Blocks.IRON_BARS, Blocks.SOUL_LANTERN),
        CANDY("alex_caves_dimensions:candy_cavity", Blocks.SMOOTH_QUARTZ, Blocks.RED_CONCRETE,
                Blocks.WHITE_CONCRETE, Blocks.PINK_CONCRETE, Blocks.QUARTZ_SLAB,
                Blocks.STRIPPED_CHERRY_LOG, Blocks.YELLOW_CONCRETE, Blocks.LIGHT_BLUE_STAINED_GLASS,
                Blocks.PINK_STAINED_GLASS, Blocks.CHERRY_FENCE, Blocks.SEA_LANTERN);

        private final ResourceLocation dimension;
        private final Block floor;
        private final Block trim;
        private final Block wall;
        private final Block roof;
        private final Block slab;
        private final Block foundation;
        private final Block support;
        private final Block accent;
        private final Block glass;
        private final Block fence;
        private final Block lamp;

        Theme(String dimension, Block floor, Block trim, Block wall, Block roof, Block slab, Block foundation,
              Block support, Block accent, Block glass, Block fence, Block lamp) {
            this.dimension = ResourceLocation.parse(dimension);
            this.floor = floor;
            this.trim = trim;
            this.wall = wall;
            this.roof = roof;
            this.slab = slab;
            this.foundation = foundation;
            this.support = support;
            this.accent = accent;
            this.glass = glass;
            this.fence = fence;
            this.lamp = lamp;
        }
    }
}
