package dev.szx.dimensionworks.transfer.delivery;

import de.theidler.create_mobile_packages.items.mobile_packager.PackagedSableShip;
import de.theidler.create_mobile_packages.items.mobile_packager.PackedMobSpawnEgg;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Finds nearby loaded placements and tracks what was created during this delivery. */
final class ParcelCargoPlacement {
    private static final int RADIUS = 5;
    private static final int OVERHEAD_HEIGHT = 20;
    private static final ResourceLocation SHIP_BOTTLE =
        ResourceLocation.fromNamespaceAndPath("sableinbottle", "ship_in_a_bottle");

    private final ServerPlayer target;
    private final ServerLevel level;
    private final List<BlockPos> sites;
    private final BlockPos overhead;
    private final List<Entity> eggs = new ArrayList<>();
    private final List<AABB> ships = new ArrayList<>();

    ParcelCargoPlacement(ServerPlayer target) {
        this.target = target;
        level = target.serverLevel();
        sites = nearbySites();
        overhead = BlockPos.containing(target.getX(), target.getBoundingBox().maxY + OVERHEAD_HEIGHT, target.getZ());
    }

    static boolean isShipBottle(ItemStack stack) {
        if (!SHIP_BOTTLE.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) return false;
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().contains("ship", Tag.TAG_COMPOUND);
    }

    boolean spawnEgg(ItemStack stack) {
        boolean packed = stack.getItem() instanceof PackedMobSpawnEgg;
        EntityType<?> type;
        if (packed) {
            var data = stack.get(DataComponents.ENTITY_DATA);
            if (data == null) return false;
            type = EntityType.byString(data.copyTag().getString("id")).orElse(null);
        } else {
            type = ((SpawnEggItem) stack.getItem()).getType(stack);
        }
        if (type == null) return false;
        boolean aquatic = switch (type.getCategory()) {
            case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS -> true;
            default -> false;
        };

        for (BlockPos site : sites) {
            if (!supports(site, aquatic)) continue;
            AABB bounds = type.getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(site));
            if (!clear(null, bounds)) continue;
            switch (spawnAt(type, stack, packed, site, false)) {
                case ADDED -> { return true; }
                case REJECTED -> { return false; }
                case BLOCKED -> {}
            }
        }
        return spawnAt(type, stack, packed, overhead, true) == SpawnResult.ADDED;
    }

    private SpawnResult spawnAt(EntityType<?> type, ItemStack stack, boolean packed, BlockPos site, boolean forced) {
        Entity spawned = packed ? PackedMobSpawnEgg.restoreSnapshot(level, stack, site) : createEgg(type, stack, site);
        if (spawned == null) return SpawnResult.REJECTED;
        var group = spawned.getSelfAndPassengers().toList();
        // Keep NeoForge spawn vetoes and snapshot identity checks even at the forced position.
        if (group.stream().anyMatch(entity -> level.getEntity(entity.getUUID()) != entity)) {
            group.forEach(Entity::discard);
            return SpawnResult.REJECTED;
        }
        if (!forced && !clear(spawned, spawned.getBoundingBox())) {
            group.forEach(Entity::discard);
            return SpawnResult.BLOCKED;
        }
        eggs.addAll(group);
        return SpawnResult.ADDED;
    }

    private enum SpawnResult { ADDED, BLOCKED, REJECTED }

    private <T extends Entity> Entity createEgg(EntityType<T> type, ItemStack stack, BlockPos site) {
        T entity = type.create(level, EntityType.createDefaultStackConfig(level, stack, target),
            site, MobSpawnType.SPAWN_EGG, false, false);
        if (entity == null || !level.tryAddFreshEntityWithPassengers(entity)) return null;
        return entity;
    }

    void rollbackEggs() {
        eggs.forEach(Entity::discard);
    }

    boolean releaseBottle(ItemStack singleBottleBox, ItemStack bottle) {
        var ship = bottle.get(DataComponents.CUSTOM_DATA).copyTag().getCompound("ship");
        AABB relativeHull = readHull(ship);
        if (relativeHull == null) return false;
        for (BlockPos site : sites) {
            if (!supports(site, false) && !supports(site, true)) continue;
            AABB hull = relativeHull.move(Vec3.atBottomCenterOf(site));
            if (!clear(null, hull)) continue;
            if (!releaseAt(singleBottleBox, site)) return false;
            ships.add(hull);
            return true;
        }
        return releaseAt(singleBottleBox, overhead);
    }

    private boolean releaseAt(ItemStack box, BlockPos site) {
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(site), Direction.UP, site.below(), false);
        return PackagedSableShip.release(level, target, InteractionHand.MAIN_HAND, box, hit);
    }

    private static AABB readHull(CompoundTag ship) {
        // Sable In Bottle aligns the saved horizontal pivot and the bottom of the saved world bounds to the click.
        var pose = ship.getCompound("pose").getCompound("position");
        var bounds = ship.getCompound("world_bounds");
        if (!ship.hasUUID("uuid") || !ship.contains("plot", Tag.TAG_COMPOUND) || pose.isEmpty() || bounds.isEmpty()) return null;
        double x = pose.getDouble("x"), y = pose.getDouble("y"), z = pose.getDouble("z");
        double bottom = bounds.getDouble("minY");
        double offsetY = y >= bottom ? -bottom : 1 - y;
        AABB hull = new AABB(bounds.getDouble("minX") - x, bottom + offsetY, bounds.getDouble("minZ") - z,
            bounds.getDouble("maxX") - x, bounds.getDouble("maxY") + offsetY, bounds.getDouble("maxZ") - z);
        return Double.isFinite(hull.getSize()) && hull.getXsize() > 0 && hull.getYsize() > 0 && hull.getZsize() > 0
            ? hull : null;
    }

    private boolean supports(BlockPos site, boolean aquatic) {
        var fluid = level.getFluidState(site);
        if (aquatic) return fluid.is(FluidTags.WATER);
        BlockPos floor = site.below();
        return fluid.isEmpty() && !level.getBlockState(floor).getCollisionShape(level, floor).isEmpty();
    }

    private boolean clear(Entity entity, AABB bounds) {
        return !target.getBoundingBox().intersects(bounds)
            && bounds.minY >= level.getMinBuildHeight() && bounds.maxY <= level.getMaxBuildHeight()
            && level.getWorldBorder().isWithinBounds(bounds)
            && level.hasChunksAt(BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ),
                BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ))
            && level.noCollision(entity, bounds)
            && eggs.stream().noneMatch(existing -> existing.getBoundingBox().intersects(bounds))
            && ships.stream().noneMatch(hull -> hull.intersects(bounds));
    }

    private List<BlockPos> nearbySites() {
        List<BlockPos> result = new ArrayList<>();
        BlockPos center = target.blockPosition();
        for (int dy : new int[] {0, -1, 1, -2, 2}) {
            List<BlockPos> height = new ArrayList<>();
            for (int dx = -RADIUS; dx <= RADIUS; dx++) {
                for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                    BlockPos site = center.offset(dx, dy, dz);
                    if (horizontalDistanceSquared(site) <= RADIUS * RADIUS
                        && !level.isOutsideBuildHeight(site.below()) && !level.isOutsideBuildHeight(site)
                        && level.hasChunkAt(site)) height.add(site);
                }
            }
            height.sort(Comparator.comparingDouble(this::horizontalDistanceSquared));
            result.addAll(height);
        }
        return result;
    }

    private double horizontalDistanceSquared(BlockPos site) {
        double dx = site.getX() + .5 - target.getX(), dz = site.getZ() + .5 - target.getZ();
        return dx * dx + dz * dz;
    }
}
