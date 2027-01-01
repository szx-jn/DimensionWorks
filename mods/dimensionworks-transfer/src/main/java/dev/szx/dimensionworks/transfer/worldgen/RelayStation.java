package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.decoration.girder.GirderBlock;
import com.simibubi.create.content.decoration.palettes.AllPaletteBlocks;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.logistics.packagePort.PackagePortTarget.ChainConveyorFrogportTarget;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import com.kreidev.cmpackagecouriers.plane.CardboardPlaneItem;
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
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.network.chat.Component;

/** 只在新世界完成地形装饰之后施工。局部坐标原点为值班室地板，正南是断桥。 */
final class RelayStation {
    private static final String OUTPOST_ADDRESS = "前哨";
    private final ServerLevel level;
    private final BlockPos floor;
    private static final Block MASONRY = Blocks.DEEPSLATE_BRICKS;
    private static final Block FLOOR = Blocks.POLISHED_ANDESITE;
    private static final Block TIMBER = Blocks.SPRUCE_LOG;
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
        station.serviceWing();
        station.resourceBays();
        station.workshop();
        station.groundStairs();
        station.loadingCanopy();
        station.bridge();
        station.cargo();
        station.configureFrogportRoute();
        station.configurePaperPlaneRoute();
        station.tower();
        station.wastelandDetails();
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
        sites: for (int dz : new int[]{0, -24, 24}) for (int dx : new int[]{0, -24, 24}) {
            int x = spawn.getX() + dx, z = spawn.getZ() + dz;
            int low = level.getMaxBuildHeight(), high = level.getMinBuildHeight();
            int penalty = 0;
            for (int i = -20; i <= 20; i += 5) for (int j = -15; j <= 23; j += 5) {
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
        for (int x = -20; x <= 20; x++) for (int z = -15; z <= 23; z++) {
            var pos = best.offset(x, 0, z);
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
            if (level.getChunkAt(pos).hasAnyStructureReferences()) y = Math.max(y, top);
            for (int k = y; k < top; k++) {
                if (level.getBlockState(pos.atY(k)).hasBlockEntity()) y = k + 1;
            }
        }
        return best.atY(Math.min(y, level.getMaxBuildHeight() - 17));
    }

    private void platform() {
        for (int x = -20; x <= 20; x++) for (int z = -15; z <= 14; z++) {
            boolean rim = Math.abs(x) == 20 || z == -15 || z == 14;
            boolean pier = x % 10 == 0 && (z == -15 || z == 0 || z == 14)
                || Math.abs(x) == 20 && z % 7 == 0;
            for (int y = 1; y <= 16; y++) put(x, y, z, Blocks.AIR);
            Block deck = rim ? MASONRY : x == 0 ? Blocks.SPRUCE_PLANKS
                : Math.abs(x) <= 2 ? Blocks.POLISHED_DEEPSLATE : FLOOR;
            put(x, 0, z, deck);
            if (pier || rim && Math.abs(x) % 5 == 0) {
                for (int y = -1; y >= (pier ? -32 : -2) && floor.getY() + y > level.getMinBuildHeight(); y--) {
                    var pos = floor.offset(x, y, z);
                    if (level.getBlockState(pos).isSolidRender(level, pos)) break;
                    put(x, y, z, pier && y % 4 == 0 ? GIRDER : MASONRY);
                }
            }
            boolean entrance = z == -15 && Math.abs(x) <= 2
                || x == 20 && z >= -1 && z <= 1;
            boolean loadingOpening = z == 14 && Math.abs(x) <= 10;
            if (rim && !entrance && !loadingOpening) {
                put(x, 1, z, Blocks.IRON_BARS);
            }
        }
    }

    private void hall() {
        for (int x = -13; x <= 13; x++) {
            int ax = Math.abs(x);
            int roof = roofHeight(ax);
            for (int z = -9; z <= 8; z++) {
                boolean sideWall = ax == 13;
                boolean rearWall = z == -9;
                boolean frontWall = z == 8;
                boolean post = sideWall && (z % 4 == 0 || z == -9 || z == 8)
                    || (rearWall || frontWall) && x % 6 == 0;
                if (sideWall || rearWall || frontWall) {
                    boolean doorway = rearWall && ax <= 2 || frontWall && ax <= 8;
                    boolean wingDoor = sideWall && Math.abs(z) <= 1;
                    if (!doorway && !wingDoor) {
                        put(x, 1, z, MASONRY);
                        if (post) {
                            for (int y = 2; y <= 8; y++) put(x, y, z, TIMBER);
                        } else {
                            for (int y = 2; y <= 3; y++) put(x, y, z, MASONRY);
                            for (int y = 4; y <= 6; y++) put(x, y, z, GLASS);
                            put(x, 7, z, Blocks.CRACKED_DEEPSLATE_BRICKS);
                            put(x, 8, z, TIMBER);
                        }
                    }
                }
                Block roofBlock = ax <= 1 ? GLASS : Blocks.DEEPSLATE_TILES;
                put(x, roof, z, roofBlock);
                if (z == -8 || z == -2 || z == 4 || z == 8) {
                    if (ax == 0 || ax == 12) state(x, roof, z, GIRDER.defaultBlockState().setValue(GirderBlock.X, true));
                    else if (ax > 1) state(x, roof, z, TIMBER.defaultBlockState()
                        .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                }
            }
        }
        for (int z : new int[]{-9, 8}) {
            for (int x = -12; x <= 12; x++) {
                int roof = roofHeight(Math.abs(x));
                for (int y = 9; y < roof; y++) put(x, y, z, GLASS);
                if (roof > 9) {
                    state(x, 9, z, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                }
            }
            for (int x : new int[]{-6, 0, 6}) {
                for (int y = 10; y < roofHeight(Math.abs(x)); y++) put(x, y, z, TIMBER);
            }
        }
        for (int x = -1; x <= 1; x++) {
            for (int z = -8; z <= 8; z++) put(x, roofHeight(Math.abs(x)) - 1, z, GLASS);
        }
        for (int z : new int[]{-8, -2, 4, 8}) {
            for (int x : new int[]{-13, 13}) {
                for (int y = 1; y <= 8; y++) put(x, y, z, MASONRY);
                put(x, 9, z, TIMBER);
            }
        }
        for (int side : new int[]{-1, 1}) {
            for (int z : new int[]{-6, 5}) {
                for (int y = 5; y <= 7; y++) put(side * 4, y, z, Blocks.CHAIN);
                state(side * 4, 4, z, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            }
            for (int x = 5; x <= 8; x++) {
                put(x * side, 1, 5, MASONRY);
                put(x * side, 7, 5, TIMBER);
                for (int y = 2; y <= 6; y++) put(x * side, y, 5, GLASS);
            }
        }
    }

    private int roofHeight(int absX) {
        return 9 + Math.max(0, 7 - absX * 7 / 13);
    }

    private void serviceWing() {
        for (int side : new int[]{-1, 1}) {
            for (int ax = 14; ax <= 20; ax++) {
                int x = side * ax;
                for (int z = -7; z <= 4; z++) {
                    boolean endWall = ax == 14 || ax == 20 || z == -7 || z == 4;
                    boolean doorway = ax == 14 && Math.abs(z) <= 1
                        || side > 0 && ax == 20 && Math.abs(z) <= 1;
                    if (endWall && !doorway) {
                        boolean post = ax == 20 || z == -7 || z == 4 || z % 3 == 0;
                        if (post) {
                            for (int y = 1; y <= 5; y++) put(x, y, z, y == 1 ? MASONRY : TIMBER);
                        } else {
                            put(x, 1, z, MASONRY);
                            put(x, 2, z, MASONRY);
                            for (int y = 3; y <= 4; y++) put(x, y, z, GLASS);
                            put(x, 5, z, TIMBER);
                        }
                    }
                    put(x, 6, z, ax == 20 || z == -7 || z == 4 ? Blocks.DEEPSLATE_TILES : MASONRY);
                }
            }
            for (int z : new int[]{-5, -2, 1, 3}) {
                put(side * 18, 1, z, Blocks.BARREL);
            }
        }
    }

    private void resourceBays() {
        for (int side : new int[]{-1, 1}) {
            Direction facing = side < 0 ? Direction.EAST : Direction.WEST;
            for (int z : new int[]{-5, -2, 1, 3}) {
                put(side * 18, 2, z, Blocks.CYAN_TERRACOTTA);
                state(side * 18, 3, z, Blocks.LANTERN.defaultBlockState()
                    .setValue(BlockStateProperties.HANGING, true));
            }
        }
        stockAt(-18, 1, -5, Direction.EAST,
            new ItemStack(Items.STONE_PICKAXE), new ItemStack(Items.STONE_AXE),
            new ItemStack(Items.STONE_SWORD), new ItemStack(Items.BREAD, 24),
            new ItemStack(Items.TORCH, 32), new ItemStack(Items.WATER_BUCKET),
            new ItemStack(Items.WHEAT_SEEDS, 16), new ItemStack(Items.WHEAT, 16));
        stockAt(-18, 1, -2, Direction.EAST,
            new ItemStack(Items.COOKED_BEEF, 16), new ItemStack(Items.COOKED_COD, 16),
            new ItemStack(Items.COAL, 16), new ItemStack(Items.OAK_SAPLING, 8),
            new ItemStack(Items.CARROT, 16), new ItemStack(Items.POTATO, 16));
        stockAt(18, 1, -5, Direction.WEST,
            new ItemStack(Items.SPRUCE_PLANKS, 64), new ItemStack(Items.COBBLESTONE, 64),
            new ItemStack(Items.POLISHED_ANDESITE, 32), new ItemStack(Items.GLASS, 32),
            new ItemStack(Items.SPRUCE_LOG, 16), new ItemStack(Items.LADDER, 16));
        stockAt(18, 1, 1, Direction.WEST,
            AllItems.WRENCH.asStack(), AllBlocks.SHAFT.asStack(16), AllBlocks.COGWHEEL.asStack(8),
            AllBlocks.LARGE_COGWHEEL.asStack(4), AllBlocks.BELT.asStack(2),
            AllItems.BELT_CONNECTOR.asStack(4), AllItems.ANDESITE_ALLOY.asStack(16),
            AllBlocks.DEPOT.asStack(2), AllBlocks.CHUTE.asStack());
    }

    private void loadingCanopy() {
        for (int x = -10; x <= 10; x++) for (int z = 10; z <= 14; z++) {
            boolean support = Math.abs(x) == 10 && (z == 10 || z == 12 || z == 14);
            if (support) {
                for (int y = 1; y <= 8; y++) put(x, y, z, y == 8 ? GIRDER : MASONRY);
            }
            put(x, 9, z, Math.abs(x) <= 1 ? GLASS : z % 2 == 0 ? MASONRY : Blocks.DEEPSLATE_TILES);
        }
        for (int x = -8; x <= 8; x += 4) {
            state(x, 8, 10, Blocks.CHAIN.defaultBlockState());
            state(x, 7, 10, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        }
    }

    private void groundStairs() {
        int firstX = 21;
        int groundY = surface(level, floor.getX() + firstX, floor.getZ());
        int stairCount = Math.max(2, floor.getY() - groundY + 2);
        int lastX = firstX + stairCount - 1;

        for (int x = firstX; x <= lastX; x++) {
            int y = -(x - firstX);
            for (int z = -1; z <= 1; z++) {
                int ground = surface(level, floor.getX() + x, floor.getZ() + z) - floor.getY();
                state(x, y, z, Blocks.POLISHED_ANDESITE_STAIRS.defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
                for (int clearY = y + 1; clearY <= y + 3; clearY++) put(x, clearY, z, Blocks.AIR);
                for (int supportY = y - 1; supportY >= ground; supportY--) put(x, supportY, z, MASONRY);
            }
            for (int z : new int[]{-2, 2}) {
                state(x, y + 1, z, Blocks.SPRUCE_FENCE.defaultBlockState());
            }
        }
        for (int z = -1; z <= 1; z++) {
            int endX = lastX + 1;
            int endY = groundY - floor.getY() - 1;
            put(endX, endY, z, FLOOR);
        }
    }

    private void bridge() {
        for (int z = 5; z <= 23; z++) {
            for (int x = -4; x <= 4; x++) {
                if (z > 9) {
                    if (!(z >= 22 && Math.abs(x) < 2)) put(x, 0, z, Math.abs(x) == 4 ? MASONRY : FLOOR);
                    for (int y = 1; y <= 4; y++) put(x, y, z, Blocks.AIR);
                }
                if ((Math.abs(x) == 4 && z > 7) || z == 23) put(x, 1, z, Blocks.IRON_BARS);
            }
        }
        // 装卸雨棚内的小水轮驱动侧轴系和竖轴链轮，避免与主工坊传动支路抢位。
        put(-6, 1, 10, MASONRY);
        put(-6, 2, 10, MASONRY);
        state(-6, 3, 10, AllBlocks.WATER_WHEEL.getDefaultState()
            .setValue(BlockStateProperties.FACING, Direction.EAST));
        containWheelWater(-6, 10);
        put(-6, 4, 11, Blocks.WATER);
        level.scheduleTick(floor.offset(-6, 4, 11), net.minecraft.world.level.material.Fluids.WATER, 1);
        state(-5, 3, 10, AllBlocks.GEARBOX.getDefaultState()
            .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        for (int z = 11; z <= 20; z++) {
            if (z == 20) {
                state(-4, 3, z, AllBlocks.GEARBOX.getDefaultState()
                    .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            } else {
                state(-5, 3, z, AllBlocks.SHAFT.getDefaultState()
                    .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            }
        }
        BeltConnectorItem.createBelts(level, floor.offset(0, 1, 6), floor.offset(0, 1, 21));
        BlockPos source = floor.offset(-2, 2, 10);
        BlockPos receiver = floor.offset(2, 2, 20);
        put(-2, 1, 10, AllBlocks.DEPOT.get());
        put(-2, 2, 10, AllBlocks.PACKAGE_FROGPORT.get());
        put(2, 1, 20, AllBlocks.DEPOT.get());
        put(2, 2, 20, AllBlocks.PACKAGE_FROGPORT.get());
        state(-2, 1, 9, AllBlocks.ANDESITE_FUNNEL.getDefaultState());
        state(2, 1, 21, AllBlocks.ANDESITE_BELT_FUNNEL.getDefaultState());
        for (int z : new int[]{10, 20}) {
            if (z == 10) {
                state(-4, 3, z, AllBlocks.GEARBOX.getDefaultState()
                    .setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            }
            put(-4, 4, z, AllBlocks.CHAIN_CONVEYOR.get());
            state(-3, 4, z, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        }
        for (int x : new int[]{-4, 4}) {
            put(x, 1, 23, MASONRY);
            put(x, 2, 23, Blocks.SOUL_LANTERN);
        }
    }

    private void configureFrogportRoute() {
        BlockPos firstChain = floor.offset(-4, 4, 10);
        BlockPos secondChain = floor.offset(-4, 4, 20);
        var first = (ChainConveyorBlockEntity) level.getBlockEntity(firstChain);
        var second = (ChainConveyorBlockEntity) level.getBlockEntity(secondChain);
        first.connectionStats = new HashMap<>();
        second.connectionStats = new HashMap<>();
        if (!first.addConnectionTo(secondChain) || !second.addConnectionTo(firstChain)) {
            throw new IllegalStateException("无法连接出生站的蛙港链式传送带");
        }

        BlockPos sourcePos = floor.offset(-2, 2, 10);
        BlockPos receiverPos = floor.offset(2, 2, 20);
        var source = (FrogportBlockEntity) level.getBlockEntity(sourcePos);
        var receiver = (FrogportBlockEntity) level.getBlockEntity(receiverPos);
        source.addressFilter = "发件台";
        receiver.addressFilter = OUTPOST_ADDRESS;
        source.target = new ChainConveyorFrogportTarget(firstChain.subtract(sourcePos), 0, (BlockPos) null, false);
        receiver.target = new ChainConveyorFrogportTarget(secondChain.subtract(receiverPos), 0, (BlockPos) null, false);
        source.target.setup(source, level, sourcePos);
        receiver.target.setup(receiver, level, receiverPos);

        var addressedPackage = PackageItem.containing(List.of(
            new ItemStack(Items.IRON_INGOT, 8),
            new ItemStack(Items.COPPER_INGOT, 8),
            AllItems.ANDESITE_ALLOY.asStack(8)));
        PackageItem.addAddress(addressedPackage, OUTPOST_ADDRESS);
        source.inventory.setStackInSlot(0, addressedPackage);
        source.notifyUpdate();
        receiver.notifyUpdate();
        first.notifyUpdate();
        second.notifyUpdate();
    }

    private void containWheelWater(int x, int z) {
        for (int channelZ = z + 1; channelZ <= z + 2; channelZ++) {
            put(x, 2, channelZ, MASONRY);
            put(x, 1, channelZ, MASONRY);
        }
        put(x - 1, 4, z + 1, MASONRY);
        put(x + 1, 4, z + 1, MASONRY);
        put(x, 4, z, MASONRY);
        put(x, 4, z + 2, MASONRY);
        put(x - 1, 3, z + 1, MASONRY);
        put(x + 1, 3, z + 1, MASONRY);
        put(x, 3, z + 2, MASONRY);
    }

    private void configurePaperPlaneRoute() {
        put(3, 1, 20, AllBlocks.DEPOT.get());
        state(4, 1, 20, Blocks.OAK_WALL_SIGN.defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        var sign = (SignBlockEntity) level.getBlockEntity(floor.offset(4, 1, 20));
        sign.setText(sign.getFrontText().setMessage(0, Component.literal(OUTPOST_ADDRESS)), true);
        sign.setChanged();
        level.sendBlockUpdated(sign.getBlockPos(), sign.getBlockState(), sign.getBlockState(), Block.UPDATE_ALL);

        var addressedPackage = PackageItem.containing(List.of(
            new ItemStack(Items.IRON_INGOT, 8),
            new ItemStack(Items.BREAD, 8),
            new ItemStack(Items.TORCH, 16)));
        PackageItem.addAddress(addressedPackage, OUTPOST_ADDRESS);
        var plane = CardboardPlaneItem.withPackage(addressedPackage);
        stockAt(18, 1, -2, Direction.WEST,
            plane,
            modItem("cmpackagecouriers:cardboard_plane_parts", 8),
            modItem("cmpackagecouriers:location_transmitter", 1),
            modItem("cmpackagecouriers:location_transmitter", 1));
    }

    private void tower() {
        for (int x : new int[]{-18, 18}) {
            for (int y = 1; y <= 12; y++) {
                put(x, y, 11, y <= 2 ? MASONRY : TIMBER);
            }
            for (int z : new int[]{9, 13}) {
                for (int y = 1; y <= 10; y++) put(x, y, z, y <= 2 ? MASONRY : TIMBER);
            }
            for (int z : new int[]{10, 12}) {
                state(x, 3, z, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
                state(x, 8, z, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            }
            put(x, 13, 11, Blocks.LIGHTNING_ROD);
        }
        for (int x = -18; x <= 18; x++) {
            if (Math.abs(x) == 18 || x == 0) {
                state(x, 12, 11, GIRDER.defaultBlockState().setValue(GirderBlock.X, true));
            } else {
                state(x, 12, 11, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            }
        }
        for (int y = 7; y <= 11; y++) put(0, y, 11, Blocks.CHAIN);
        put(0, 6, 11, CASING);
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
        containWheelWater(-6, 2);
        put(-6, 4, 3, Blocks.WATER);
        level.scheduleTick(floor.offset(-6, 4, 3), net.minecraft.world.level.material.Fluids.WATER, 1);
        for (int z = -3; z <= 3; z++) {
            put(4, 1, z, z == 0 ? Blocks.CRAFTING_TABLE : z == 1 ? Blocks.FURNACE : MASONRY);
            put(4, 4, z, TIMBER);
            if (Math.abs(z) == 3) {
                for (int y = 2; y < 4; y++) put(4, y, z, TIMBER);
                put(4, 4, z, GIRDER);
            }
        }
        stock(-2, AllItems.WRENCH.asStack(), AllBlocks.SHAFT.asStack(4), AllBlocks.COGWHEEL.asStack(2),
            AllItems.BELT_CONNECTOR.asStack(), AllItems.ANDESITE_ALLOY.asStack(4));
        stock(0, AllBlocks.SHAFT.asStack(4), AllBlocks.COGWHEEL.asStack(2));
        stock(2, new ItemStack(Items.IRON_INGOT, 4), new ItemStack(Items.COPPER_INGOT, 4),
            new ItemStack(Items.COAL, 8), modItem("createdieselgenerators:wood_chip", 16));
    }

    private void wastelandDetails() {
        // 失修的水车仍牵着工坊主轴，但外围木架已经断裂，蛛网挂在断口和屋檐上。
        state(-8, 3, 3, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        state(-8, 4, 3, TIMBER.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        put(-7, 5, 3, Blocks.COBWEB);
        put(-8, 5, 3, Blocks.COBWEB);
        put(-7, 4, 4, Blocks.COBWEB);

        // 压机东侧接一台鼓风机，风口前留下熔炼后凝固的黑曜石和熔渣。
        state(-2, 3, 4, AllBlocks.ENCASED_FAN.getDefaultState()
            .setValue(BlockStateProperties.FACING, Direction.EAST));
        state(-2, 2, 4, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        put(-1, 1, 5, Blocks.OBSIDIAN);
        put(-1, 0, 5, Blocks.POLISHED_BLACKSTONE);
        put(0, 1, 5, Blocks.OBSIDIAN);

        // 墙角保留粗铁和煤炭的临时堆料，给玩家留下“有人在这里抢修过”的痕迹。
        Block roughIron = AllBlocks.INDUSTRIAL_IRON_BLOCK.get();
        put(-11, 1, -7, roughIron);
        put(-10, 1, -7, roughIron);
        put(-11, 2, -7, roughIron);
        put(10, 1, 6, Blocks.COAL_BLOCK);
        put(11, 1, 6, Blocks.COAL_BLOCK);
        put(10, 2, 6, Blocks.COAL_BLOCK);

        // 物流线旁的漏斗、滑槽和分拣口保持可读的 Create 机械链，不把装饰当成另一套机器。
        state(1, 1, 3, AllBlocks.ANDESITE_BELT_FUNNEL.getDefaultState());
        state(6, 2, -4, AllBlocks.CHUTE.getDefaultState());
        put(6, 1, -4, AllBlocks.DEPOT.get());
        state(7, 1, -4, AllBlocks.ANDESITE_FUNNEL.getDefaultState());
        put(8, 1, -4, AllBlocks.ITEM_VAULT.get());
        put(-12, 0, -7, Blocks.GRAVEL);
        put(12, 0, 6, Blocks.GRAVEL);
        put(-10, 0, 6, Blocks.COARSE_DIRT);

        // 旧工坊留下的一箱熟矿，数量很少，只作为叙事道具和低阶补充。
        stockChest(8, 1, -7, Direction.SOUTH,
            new ItemStack(Items.IRON_INGOT, 2),
            new ItemStack(Items.COPPER_INGOT, 2),
            new ItemStack(Items.GOLD_INGOT, 1));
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
        stockAt(4, 2, z, Direction.WEST, parts);
    }

    private void stockAt(int x, int y, int z, Direction facing, ItemStack... parts) {
        state(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, facing));
        var barrel = (Container) level.getBlockEntity(floor.offset(x, y, z));
        for (int i = 0; i < parts.length; i++) barrel.setItem(i, parts[i]);
    }

    private void stockChest(int x, int y, int z, Direction facing, ItemStack... parts) {
        state(x, y, z, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, facing));
        var chest = (Container) level.getBlockEntity(floor.offset(x, y, z));
        for (int i = 0; i < parts.length; i++) chest.setItem(i, parts[i]);
    }

    private static ItemStack modItem(String id, int count) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == net.minecraft.world.item.Items.AIR) {
            throw new IllegalStateException("缺少开场物资注册项: " + id);
        }
        return new ItemStack(item, count);
    }

    private void put(int x, int y, int z, Block block) {
        state(x, y, z, block.defaultBlockState());
    }

    private void state(int x, int y, int z, BlockState state) {
        level.setBlock(floor.offset(x, y, z), state, Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
    }
}
