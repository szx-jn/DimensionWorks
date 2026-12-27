package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.decoration.girder.GirderBlock;
import com.simibubi.create.content.decoration.palettes.AllPaletteBlocks;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackShape;
import java.util.List;
import java.util.HashMap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;

/** 只在新世界完成地形装饰之后施工。局部坐标原点为值班室地板，正南是断桥。 */
final class RelayStation {
    private final ServerLevel level;
    private final BlockPos floor;
    private static final Block STEEL = AllBlocks.INDUSTRIAL_IRON_BLOCK.get();
    private static final Block GIRDER = AllBlocks.METAL_GIRDER.get();
    private static final Block CASING = AllBlocks.ANDESITE_CASING.get();
    private static final Block GLASS = AllPaletteBlocks.FRAMED_GLASS.get();

    private RelayStation(ServerLevel level, BlockPos floor) {
        this.level = level;
        this.floor = floor;
    }

    static BlockPos build(ServerLevel level) {
        var spawn = level.getSharedSpawnPos();
        BlockPos site = findSite(level, spawn);
        var station = new RelayStation(level, site);
        station.fault();
        station.platform();
        station.hall();
        station.bridge();
        station.tower();
        station.workshop();
        station.cargo();
        BlockPos entry = site.offset(0, 1, -2);
        level.setDefaultSpawnPos(entry, 0);
        return entry;
    }

    private static int surface(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        var pos = new BlockPos.MutableBlockPos();
        while (y > level.getMinBuildHeight() && level.getBlockState(pos.set(x, y - 1, z)).is(BlockTags.LOGS)) y--;
        return y;
    }

    private static BlockPos findSite(ServerLevel level, BlockPos spawn) {
        BlockPos best = null;
        int score = Integer.MAX_VALUE;
        sites: for (int dz : new int[]{0, -16, 16}) for (int dx : new int[]{0, -16, 16}) {
            int x = spawn.getX() + dx, z = spawn.getZ() + dz;
            int low = level.getMaxBuildHeight(), high = level.getMinBuildHeight();
            int penalty = 0;
            for (int i = -12; i <= 12; i += 4) for (int j = -8; j <= 12; j += 4) {
                int y = surface(level, x + i, z + j);
                low = Math.min(low, y);
                high = Math.max(high, y);
                if (!level.getFluidState(new BlockPos(x + i, y - 1, z + j)).isEmpty()) penalty += 4;
            }
            int cost = high - low + penalty;
            if (cost < score) {
                score = cost;
                best = new BlockPos(x, high, z);
            }
            if (score <= 2) break sites;
        }
        int y = Math.max(level.getMinBuildHeight() + 2, best.getY());
        // 避让世界生成的结构和容器，必要时在最高方块上方架站。
        for (int x = -12; x <= 12; x++) for (int z = -8; z <= 13; z++) {
            var pos = best.offset(x, 0, z);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
            if (level.getChunkAt(pos).hasAnyStructureReferences()) y = Math.max(y, top);
            for (int k = y; k < top; k++) {
                if (level.getBlockState(pos.atY(k)).hasBlockEntity()) y = k + 1;
            }
        }
        return best.atY(Math.min(y, level.getMaxBuildHeight() - 16));
    }

    private void platform() {
        for (int x = -12; x <= 12; x++) for (int z = -8; z <= 9; z++) {
            boolean rim = Math.abs(x) == 12 || z == -8 || z == 9;
            boolean beam = x % 4 == 0 && (z == -8 || z == 2 || z == 9);
            for (int y = 1; y <= 12; y++) put(x, y, z, Blocks.AIR);
            put(x, 0, z, rim ? STEEL : Math.abs(x) == 2 ? AllBlocks.WEATHERED_IRON_BLOCK.get()
                : Math.abs(x) <= 1 ? Blocks.SPRUCE_PLANKS : Blocks.POLISHED_ANDESITE);
            if (beam || rim) {
                for (int y = -1; y >= (beam ? -24 : -2) && floor.getY() + y > level.getMinBuildHeight(); y--) {
                    var pos = floor.offset(x, y, z);
                    if (level.getBlockState(pos).isSolidRender(level, pos)) break;
                    put(x, y, z, beam ? GIRDER : Blocks.DEEPSLATE_BRICKS);
                }
            }
            if (rim && !(Math.abs(x) == 12 && Math.abs(z) <= 1) && !(z == 9 && Math.abs(x) <= 2)) {
                put(x, 1, z, Blocks.IRON_BARS);
            }
        }
        for (int side : new int[]{-1, 1}) {
            int x = 12 * side;
            int bottom = Math.max(level.getMinBuildHeight() + 1, surface(level, floor.getX() + x + side, floor.getZ()));
            for (int y = 0; floor.getY() + y >= bottom; y--) {
                put(x, y, 0, Blocks.DEEPSLATE_BRICKS);
                state(x + side, y, 0, AllBlocks.ANDESITE_LADDER.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                    side > 0 ? Direction.EAST : Direction.WEST));
            }
        }
    }

    private void hall() {
        for (int x = -10; x <= 10; x++) for (int z = -7; z <= 6; z++) {
            int ax = Math.abs(x);
            boolean truss = z == -6 || z == 5 || z == -2;
            boolean column = ax == 9 && truss || ax == 4 && (z == -6 || z == 5);
            if (column) {
                for (int y = 1; y <= 6; y++) put(x, y, z, y == 1 ? STEEL : GIRDER);
            } else if ((z == -6 && ax < 9) || (ax == 9 && z > -6 && z < 5 && Math.abs(z) > 1)) {
                for (int y = 1; y <= 5; y++) put(x, y, z, y == 1 || y == 5 ? STEEL : GLASS);
            }
            int roof = ax <= 3 ? 9 : 7;
            if (ax == 3) for (int y = 7; y < 9; y++) put(x, y, z, y == 7 ? STEEL : GLASS);
            if (truss) state(x, 6, z, GIRDER.defaultBlockState().setValue(GirderBlock.X, true));
            put(x, roof, z, ax == 10 || ax == 3 || z == -7 || z == 6 ? STEEL
                : ax == 1 || ax == 7 ? GLASS : z % 3 == 0 ? Blocks.CYAN_TERRACOTTA : Blocks.DARK_PRISMARINE);
        }
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-4, 4}) {
                for (int x : new int[]{2, 7}) {
                    for (int y = 5; y < (x == 2 ? 9 : 7); y++) put(x * side, y, z, Blocks.CHAIN);
                    state(x * side, 4, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
                }
            }
            for (int z = -5; z <= 5; z++) state(side * 4, 5, z, GIRDER.defaultBlockState().setValue(GirderBlock.Z, true));
            for (int x = 5; x <= 8; x++) {
                put(x * side, 1, 5, STEEL);
                put(x * side, 5, 5, STEEL);
                for (int y = 2; y <= 4; y++) put(x * side, y, 5, GLASS);
            }
        }
        for (int x = -3; x <= 3; x++) for (int y = 7; y <= 8; y++) put(x, y, 5, GLASS);
        state(0, 7, 6, AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
    }

    private void bridge() {
        for (int z = 5; z <= 13; z++) {
            for (int x = -2; x <= 2; x++) {
                if (z > 9) {
                    put(x, 0, z, Math.abs(x) == 2 ? STEEL : Blocks.POLISHED_ANDESITE);
                    for (int y = 1; y <= 4; y++) put(x, y, z, Blocks.AIR);
                }
                if (Math.abs(x) == 2 && z > 7 || z == 13) put(x, 1, z, Blocks.IRON_BARS);
                if (x == 0 && z < 13) state(x, 1, z, AllBlocks.TRACK.getDefaultState().setValue(TrackBlock.SHAPE, TrackShape.ZO));
            }
        }
        for (int x : new int[]{-2, 2}) {
            put(x, 1, 13, STEEL);
            put(x, 2, 13, Blocks.SOUL_LANTERN);
        }
    }

    private void tower() {
        for (int x : new int[]{-10, 10}) {
            for (int y = 1; y <= 12; y++) put(x, y, 8, y % 4 == 0 ? STEEL : GIRDER);
            for (int i = -1; i <= 1; i++) {
                put(x + i, 12, 8, STEEL);
                put(x + i, 13, 8, i == 0 ? STEEL : Blocks.SHROOMLIGHT);
                put(x + i, 14, 8, STEEL);
            }
            put(x, 15, 8, Blocks.LIGHTNING_ROD);
        }
        for (int x = -10; x <= 10; x++) {
            state(x, 9, 8, GIRDER.defaultBlockState().setValue(GirderBlock.X, true));
            if (x % 5 == 0) put(x, 10, 8, STEEL);
        }
        for (int y = 6; y <= 8; y++) put(0, y, 8, Blocks.CHAIN);
        put(0, 5, 8, AllBlocks.ANDESITE_CASING.get());
    }

    private void fault() {
        var protectedAreas = new HashMap<ChunkPos, List<BoundingBox>>();
        for (int x = -25; x <= 25; x++) for (int z = 14; z <= 29; z++) {
            double distance = (z - 21 - 2 * Math.sin(x * .24)) / 6;
            double taper = 1 - distance * distance - x * x / 625.0;
            if (taper <= 0) continue;
            BlockPos pos = floor.offset(x, 0, z);
            level.getChunkAt(pos);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 1;
            int bottom = Math.max(level.getMinBuildHeight() + 3, floor.getY() - 2 - (int) (23 * Math.sqrt(taper)));
            var pieces = protectedAreas.computeIfAbsent(new ChunkPos(pos), chunk -> level.structureManager()
                .startsForStructure(chunk, structure -> true).stream().flatMap(s -> s.getPieces().stream())
                .map(piece -> piece.getBoundingBox().inflatedBy(2)).toList());
            if (!pieces.isEmpty()) {
                var cut = BoundingBox.fromCorners(pos.atY(bottom - 14), pos.atY(top));
                if (pieces.stream().anyMatch(cut::intersects)) continue;
            }
            VioletRiftFeature.carve(level, pos.getX(), pos.getZ(), top, bottom);
        }
    }

    private void workshop() {
        // 竖向水槽驱动横轴；同轴压机和下方小齿轮分别取力。
        for (int y = 1; y <= 4; y++) {
            put(-7, y, 3, GLASS);
            put(-5, y, 3, GLASS);
            put(-6, y, 4, GLASS);
            if (y != 3) put(-6, y, 2, CASING);
        }
        state(-6, 3, 2, AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.EAST));
        for (int z = 0; z <= 2; z++) state(-5, 3, z, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        state(-4, 3, 0, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        state(-3, 3, 0, AllBlocks.MECHANICAL_PRESS.getDefaultState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        put(-3, 1, 0, AllBlocks.DEPOT.get());
        state(-4, 3, 2, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        state(-4, 2, 2, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        put(-3, 2, 2, AllBlocks.MILLSTONE.get());
        state(-3, 1, 2, Blocks.HOPPER.defaultBlockState().setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.EAST));
        state(-2, 1, 2, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.EAST));
        put(-3, 3, 2, Blocks.HOPPER);
        put(-6, 4, 3, Blocks.WATER);
        level.scheduleTick(floor.offset(-6, 4, 3), net.minecraft.world.level.material.Fluids.WATER, 1);
        for (int z = -3; z <= 3; z++) {
            put(4, 1, z, z == 0 ? Blocks.CRAFTING_TABLE : z == 1 ? Blocks.FURNACE : STEEL);
            put(4, 4, z, STEEL);
            if (Math.abs(z) == 3) for (int y = 2; y < 4; y++) put(4, y, z, GIRDER);
        }
        stock(-2, AllItems.WRENCH.asStack(), new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE),
            new ItemStack(Items.BREAD, 5), new ItemStack(Items.TORCH, 8));
        stock(0, AllBlocks.SHAFT.asStack(6), AllBlocks.COGWHEEL.asStack(4), AllBlocks.LARGE_COGWHEEL.asStack(),
            AllBlocks.GEARBOX.asStack(), AllItems.BELT_CONNECTOR.asStack(2), AllBlocks.ANDESITE_FUNNEL.asStack(2));
        stock(2, AllItems.ANDESITE_ALLOY.asStack(6), new ItemStack(Items.IRON_INGOT, 6), new ItemStack(Items.COPPER_INGOT, 4),
            new ItemStack(Items.COAL, 4));
    }

    private void cargo() {
        // 从水车现有齿轮组分出支路，送到传送带南端主动轮。
        state(-4, 3, 1, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        state(-4, 2, 1, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        state(-4, 1, 1, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        for (int z = 2; z <= 3; z++) state(-4, 1, z, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        state(-4, 1, 4, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        for (int x = -3; x <= -1; x++) state(x, 1, 4, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        BeltConnectorItem.createBelts(level, floor.offset(0, 1, 4), floor.offset(0, 1, 1));
        for (int side : new int[]{-1, 1}) {
            put(2 * side, 1, 3, CASING);
            var goods = new ItemStack(side < 0 ? Items.WHEAT : Items.OAK_LOG, 8);
            var box = PackageItem.containing(List.of(goods));
            var parcel = PackageEntity.fromItemStack(level, Vec3.atBottomCenterOf(floor.offset(2 * side, 2, 3)), box);
            parcel.setYRot(side * 15);
            level.addFreshEntity(parcel);
        }
    }

    private void stock(int z, ItemStack... parts) {
        state(4, 2, z, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST));
        var barrel = (Container) level.getBlockEntity(floor.offset(4, 2, z));
        for (int i = 0; i < parts.length; i++) barrel.setItem(i, parts[i]);
    }

    private void put(int x, int y, int z, Block block) {
        state(x, y, z, block.defaultBlockState());
    }

    private void state(int x, int y, int z, BlockState state) {
        level.setBlock(floor.offset(x, y, z), state, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
    }
}
