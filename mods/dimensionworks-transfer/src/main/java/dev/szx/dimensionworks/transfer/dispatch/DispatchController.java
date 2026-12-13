package dev.szx.dimensionworks.transfer.dispatch;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPointSavedData;
import dev.szx.dimensionworks.transfer.territory.Territory;
import dev.szx.dimensionworks.transfer.territory.TerritoryManager;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.territory.SafeLanding;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Validates parcel dispatch requests and performs the selected dimension transfer. */
public final class DispatchController {
    private static final Map<UUID, Dock> OPEN = new HashMap<>();
    private static final Set<UUID> TERMINAL_CONTACT = new HashSet<>();
    private static final Set<UUID> AUTHORIZED_TWILIGHT_TRAVEL = new HashSet<>();

    private DispatchController() {}

    public static BlockPos terminal(Territory territory) {
        return territory.dispatchTerminal();
    }

    public static boolean ensure(ServerLevel level, BlockPos terminal) {
        var existing = level.getBlockState(terminal);
        if (existing.is(DispatchBlocks.TERMINAL.get())) return true;
        if (!existing.isAir()) {
            WDTransfer.LOGGER.warn("Dispatch terminal spot is occupied in {} at {} by {}",
                level.dimension().location(), terminal, net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(existing.getBlock()));
            return false;
        }
        return level.setBlockAndUpdate(terminal, DispatchBlocks.TERMINAL.get().defaultBlockState());
    }

    public static boolean ensure(ServerLevel level, Territory territory) {
        return ensure(level, terminal(territory));
    }

    public static boolean authorized(ServerPlayer player) {
        return AUTHORIZED_TWILIGHT_TRAVEL.contains(player.getUUID());
    }

    public static boolean eligible(ServerPlayer player, BlockPos pos) {
        return eligibility(player, pos) == DispatchPolicy.Decision.ALLOWED;
    }

    private static DispatchPolicy.Decision eligibility(ServerPlayer player, BlockPos pos) {
        DispatchPolicy.Decision entry = entryEligibility(player, pos);
        if (entry != DispatchPolicy.Decision.ALLOWED) return entry;
        if (!PlayerParcel.isPacked(player)) return DispatchPolicy.Decision.NOT_PACKED;
        return DispatchPolicy.Decision.ALLOWED;
    }

    private static DispatchPolicy.Decision entryEligibility(ServerPlayer player, BlockPos pos) {
        Territory territory = TerritoryManager.getTerritory(player);
        return DispatchPolicy.decideEntry(
            player.level().dimension().equals(WDKeys.TRANSFER_LEVEL),
            territory != null && terminal(territory).equals(pos),
            player.distanceToSqr(Vec3.atCenterOf(pos)) < 9,
            TransferServices.isTutorialLocked(player),
            true);
    }

    public static Vec3 cabinPosition(BlockPos pos) {
        return Vec3.atBottomCenterOf(pos).add(0, 2.5 / 16, 0);
    }

    public static boolean docked(ServerPlayer player) {
        return OPEN.containsKey(player.getUUID());
    }

    public static boolean readyToDispatch(ServerPlayer player) {
        Dock dock = OPEN.get(player.getUUID());
        return dock != null && dock.ready && !dock.exiting;
    }

    private static boolean nearMouth(ServerPlayer player, BlockPos pos) {
        return Math.abs(player.getX() - pos.getX() - .5) <= .48
            && player.getZ() >= pos.getZ() - .95 && player.getZ() <= pos.getZ() + .62
            && Math.abs(player.getY() - pos.getY()) <= .38;
    }

    public static void touch(ServerPlayer player, BlockPos pos) {
        if (entryEligibility(player, pos) != DispatchPolicy.Decision.ALLOWED || !nearMouth(player, pos) || ParcelFlight.active(player)
            || !player.isAlive() || !player.level().getBlockState(pos).is(DispatchBlocks.TERMINAL.get())) {
            return;
        }
        if (OPEN.containsKey(player.getUUID()) || TERMINAL_CONTACT.contains(player.getUUID())) return;

        boolean firstVisit = !player.getPersistentData()
            .getCompound(Player.PERSISTED_NBT_TAG)
            .getBoolean("dw_terminal_seen");
        player.stopRiding();
        if (!PlayerParcel.pack(player)) return;
        if (firstVisit) {
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.terminal_hint")
                    .withStyle(ChatFormatting.WHITE),
                true);
        }
        net.minecraft.nbt.CompoundTag persisted = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putBoolean("dw_terminal_seen", true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, persisted);
        TERMINAL_CONTACT.add(player.getUUID());
        player.setDeltaMovement(Vec3.ZERO);
        OPEN.put(player.getUUID(), new Dock(pos.immutable(), player.position(), player.server.getTickCount(), false, false, 0));
        TransferNetwork.cabin(player, pos, player.position());
    }

    public static void close(ServerPlayer player) {
        Dock dock = OPEN.get(player.getUUID());
        if (dock == null || dock.exiting) return;
        OPEN.put(player.getUUID(), new Dock(dock.terminal, dock.start, dock.started, false, true,
            player.server.getTickCount()));
        TransferNetwork.cabinExit(player, dock.terminal, dock.start);
    }

    public static void forceClose(ServerPlayer player) {
        if (OPEN.remove(player.getUUID()) != null) {
            TransferNetwork.closeScreen(player);
            TransferNetwork.cancelCinematic(player);
        }
    }

    public static void forget(ServerPlayer player) {
        close(player);
        TERMINAL_CONTACT.remove(player.getUUID());
    }

    public static void tick(ServerPlayer player) {
        if (!player.level().dimension().equals(WDKeys.TRANSFER_LEVEL)) {
            forget(player);
            return;
        }

        Territory territory = TerritoryManager.getTerritory(player);
        BlockPos pos = territory == null ? null : terminal(territory);
        Dock dock = OPEN.get(player.getUUID());
        if (dock != null) {
            int age = player.server.getTickCount() - dock.started;
            if (pos == null || !pos.equals(dock.terminal) || !player.isAlive()
                || (!dock.exiting && !eligible(player, pos))
                || !player.level().getBlockState(pos).is(DispatchBlocks.TERMINAL.get())
                || (dock.ready && age - FlightMotion.DOCK > 600)) {
                forceClose(player);
            } else if (dock.exiting) {
                int exitAge = player.server.getTickCount() - dock.exitStarted;
                Vec3 cabin = cabinPosition(pos);
                Vec3 position = cabin.lerp(dock.start, FlightMotion.smooth(FlightMotion.progress(exitAge, FlightMotion.EJECT)));
                player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0;
                if (exitAge >= FlightMotion.EJECT) {
                    OPEN.remove(player.getUUID());
                    PlayerParcel.unpack(player);
                }
            } else {
                Vec3 center = cabinPosition(pos);
                Vec3 position = dock.start.lerp(center, FlightMotion.smooth(FlightMotion.progress(age, FlightMotion.DOCK)));
                player.connection.teleport(position.x, position.y, position.z, player.getYRot(), player.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0;
                if (!dock.ready && age >= FlightMotion.DOCK) {
                    OPEN.put(player.getUUID(), new Dock(dock.terminal, dock.start, dock.started, true, false, 0));
                    TransferNetwork.open(player, pos, DispatchLevel.availableDimensions(player.server));
                }
            }
        } else if (pos == null || !nearMouth(player, pos)) {
            TERMINAL_CONTACT.remove(player.getUUID());
        } else {
            touch(player, pos);
        }

        if (player.tickCount % 40 != 0 || territory == null) {
            return;
        }
        boolean hasSeen = player.getPersistentData()
            .getCompound(Player.PERSISTED_NBT_TAG)
            .getBoolean("dw_terminal_seen");
        if (!hasSeen && player.distanceToSqr(Vec3.atCenterOf(terminal(territory))) < 64) {
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.terminal_hint")
                    .withStyle(ChatFormatting.WHITE),
                true);
        }
    }

    /** Consumes the active terminal session, then dispatches the packed player. */
    public static boolean send(ServerPlayer player, BlockPos terminal, String route) {
        DispatchPolicy.Decision decision = eligibility(player, terminal);
        if (decision != DispatchPolicy.Decision.ALLOWED) {
            WDTransfer.LOGGER.warn(
                "Rejected dispatch for player {} to route {}: eligibility={}, dimension={}, terminal={}",
                player.getGameProfile().getName(), route, decision, player.level().dimension().location(), terminal);
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.dispatch_conditions_invalid"), true);
            return false;
        }
        Dock dock = OPEN.get(player.getUUID());
        if (dock == null || !dock.ready || dock.exiting || !dock.terminal.equals(terminal)) {
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.dispatch_session_expired"), true);
            return false;
        }
        ResourceLocation destination = ResourceLocation.tryParse(route);
        if (destination == null || !DispatchLevel.availableDimensions(player.server).contains(destination)) {
            forceClose(player);
            player.displayClientMessage(Component.translatable("message.dimensionworks_transfer.destination_unavailable"), true);
            return false;
        }
        if (!ParcelFlight.start(player, destination, Vec3.atBottomCenterOf(terminal).add(0, 1.5, 0),
            ParcelFlight.PackingPolicy.ENSURE_PACKED,
            traveller -> travelFromTerminal(traveller, destination))) return false;
        OPEN.remove(player.getUUID());
        TERMINAL_CONTACT.remove(player.getUUID());
        return true;
    }

    private static boolean travelFromTerminal(ServerPlayer player, ResourceLocation destinationId) {
        ReturnPoint source = ReturnPointSavedData.get(player.server.overworld())
            .get(player.getUUID())
            .orElse(null);
        boolean arrived;
        try {
            arrived = travel(player, source, destinationId);
        } catch (ReflectiveOperationException | IOException | RuntimeException exception) {
            WDTransfer.LOGGER.error("Could not dispatch player to route {}", destinationId, exception);
            arrived = false;
        }

        if (!arrived) {
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.destination_unavailable"), true);
            return false;
        }
        if (!PlayerParcel.unpack(player)) {
            TerritoryManager.sendToTransfer(player);
            player.displayClientMessage(
                Component.translatable("message.dimensionworks_transfer.unpack_failed"), false);
            return false;
        }
        ReturnPointSavedData.get(player.server.overworld()).remove(player.getUUID());
        player.setPortalCooldown();
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.inventoryMenu.sendAllDataToRemote();
        return true;
    }

    private record Dock(BlockPos terminal, Vec3 start, int started, boolean ready, boolean exiting, int exitStarted) {}

    private static boolean travel(ServerPlayer player, ReturnPoint source, ResourceLocation id)
            throws ReflectiveOperationException, IOException {
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, id);
        if (!DispatchLevel.availableDimensions(player.server).contains(id)) return false;
        if (id.equals(Level.OVERWORLD.location())) return toOverworld(player);
        if (id.equals(Level.NETHER.location())) return toNether(player, source);
        if (id.equals(Level.END.location())) return toEnd(player);
        if (id.equals(TwilightDestination.KEY.location())) return toTwilight(player, source);
        AlexCavesDestination alexCavesDestination = AlexCavesDestination.fromKey(key);
        if (alexCavesDestination != null) return alexCavesDestination.travel(player, source);

        ServerLevel destination = DispatchLevel.getOrLoad(player.server, key);
        if (destination == null) return false;
        ServerLevel origin = source == null ? player.server.overworld()
            : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, source.dimension()));
        double scale = origin == null ? 1 : net.minecraft.world.level.dimension.DimensionType
            .getTeleportationScale(origin.dimensionType(), destination.dimensionType());
        BlockPos desired = destination.getWorldBorder().clampToBounds(
            (int) ((source == null ? player.getX() : source.x()) * scale),
            destination.getMinBuildHeight() + destination.getHeight() / 2,
            (int) ((source == null ? player.getZ() : source.z()) * scale));
        BlockPos heightmap = destination.getHeightmapPos(
            net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, desired);
        var landing = SafeLanding.around(destination, heightmap, 24,
            destination.getMinBuildHeight() + 1, destination.getMaxBuildHeight() - 3, pos -> true);
        if (landing.isEmpty()) return false;

        BlockPos safe = landing.get();
        player.setPortalCooldown();
        player.teleportTo(destination, safe.getX() + .5, safe.getY(), safe.getZ() + .5, player.getYRot(), 0);
        return player.serverLevel() == destination;
    }

    private static boolean toOverworld(ServerPlayer player) {
        ResourceKey<Level> respawnDimension = player.getRespawnDimension();
        ServerLevel destination = player.server.getLevel(respawnDimension);
        Vec3 target = null;
        float yaw = player.getRespawnAngle();
        if (Level.OVERWORLD.equals(respawnDimension)
            && destination != null
            && player.getRespawnPosition() != null) {
            var transition = player.findRespawnPositionAndUseSpawnBlock(true,
                net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
            if (transition.newLevel() == destination && !transition.missingRespawnBlock()) {
                target = transition.pos();
                yaw = transition.yRot();
            }
        }

        if (target == null) {
            destination = player.server.overworld();
            BlockPos spawn = destination.getSharedSpawnPos();
            BlockPos safe = destination.getHeightmapPos(
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                spawn);
            target = Vec3.atBottomCenterOf(safe);
            yaw = 0;
        }

        player.teleportTo(destination, target.x, target.y, target.z, yaw, 0);
        return player.serverLevel() == destination;
    }

    private static boolean toNether(ServerPlayer player, ReturnPoint source) {
        ServerLevel destination = player.server.getLevel(Level.NETHER);
        if (destination == null) {
            return false;
        }

        ServerLevel origin = source == null
            ? player.server.overworld()
            : player.server.getLevel(ResourceKey.create(
                Registries.DIMENSION,
                source.dimension()));
        double scale = origin == null
            ? 1
            : net.minecraft.world.level.dimension.DimensionType.getTeleportationScale(
                origin.dimensionType(),
                destination.dimensionType());
        double originX = source == null ? player.getX() : source.x();
        double originY = source == null ? 64 : source.y();
        double originZ = source == null ? player.getZ() : source.z();
        BlockPos desired = destination.getWorldBorder().clampToBounds(
            (int) (originX * scale),
            net.minecraft.util.Mth.clamp((int) originY,
                destination.getMinBuildHeight() + 8, destination.getMaxBuildHeight() - 8),
            (int) (originZ * scale));

        // Nether roof/bedrock are excluded. No portal search or construction is involved.
        var landing = SafeLanding.around(destination, desired, 24,
            destination.getMinBuildHeight() + 1, Math.min(125, destination.getMaxBuildHeight() - 3), pos -> true);
        if (landing.isEmpty()) return false;
        BlockPos safe = landing.get();
        player.setPortalCooldown();
        player.teleportTo(destination, safe.getX() + 0.5, safe.getY(), safe.getZ() + 0.5,
            player.getYRot(), 0);
        return player.serverLevel() == destination;
    }

    private static boolean toEnd(ServerPlayer player) {
        ServerLevel destination = player.server.getLevel(Level.END);
        if (destination == null) {
            return false;
        }
        net.minecraft.world.level.levelgen.feature.EndPlatformFeature.createEndPlatform(destination, ServerLevel.END_SPAWN_POINT.below(), true);
        BlockPos spawn = ServerLevel.END_SPAWN_POINT;
        player.teleportTo(destination, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 90, 0);
        return player.serverLevel() == destination;
    }

    private static boolean toTwilight(ServerPlayer player, ReturnPoint source)
            throws ReflectiveOperationException, IOException {
        ServerLevel destination = TwilightDestination.getOrLoad(player.server);
        if (destination == null) {
            return false;
        }

        ServerLevel origin = source == null ? player.server.overworld() : player.server.getLevel(
            ResourceKey.create(Registries.DIMENSION, source.dimension()));
        double scale = origin == null ? 1 : net.minecraft.world.level.dimension.DimensionType.getTeleportationScale(
            origin.dimensionType(), destination.dimensionType());
        BlockPos desired = destination.getWorldBorder().clampToBounds(
            (source == null ? 0 : source.x()) * scale, 64, (source == null ? 0 : source.z()) * scale);
        destination.getChunk(desired);
        desired = destination.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, desired);
        // Use TF's native progression/biome rerouting without creating a traditional portal.
        var safeCoords = dev.szx.dimensionworks.transfer.mixin.TFTeleporterAccess.dimensionworks$moveToSafeCoords(destination, player, desired);
        boolean enforced = twilightforest.util.landmarks.LandmarkUtil.isProgressionEnforced(destination);
        var landing = SafeLanding.around(destination, BlockPos.containing(safeCoords), 24,
            destination.getMinBuildHeight() + 1, destination.getMaxBuildHeight() - 3,
            pos -> twilightforest.world.TFTeleporter.isSafeAround(destination, pos, player, enforced));
        if (landing.isEmpty()) return false;
        AUTHORIZED_TWILIGHT_TRAVEL.add(player.getUUID());
        boolean previous = player.getPersistentData().getBoolean(TwilightDestination.AUTHORIZATION);
        player.getPersistentData().putBoolean(TwilightDestination.AUTHORIZATION, true);
        try {
            BlockPos safe = landing.get();
            player.setPortalCooldown();
            player.teleportTo(destination, safe.getX() + .5, safe.getY(), safe.getZ() + .5, player.getYRot(), 0);
            return player.serverLevel() == destination;
        } finally {
            AUTHORIZED_TWILIGHT_TRAVEL.remove(player.getUUID());
            if (previous) player.getPersistentData().putBoolean(TwilightDestination.AUTHORIZATION, true);
            else player.getPersistentData().remove(TwilightDestination.AUTHORIZATION);
        }
    }

}
