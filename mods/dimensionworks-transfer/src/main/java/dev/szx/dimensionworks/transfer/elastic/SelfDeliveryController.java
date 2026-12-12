package dev.szx.dimensionworks.transfer.elastic;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.handler.UnpackFireworks;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Owns the one-shot choice credential and the reversible, server-authoritative flight. */
@EventBusSubscriber(modid = "dimensionworks_transfer")
public final class SelfDeliveryController {
    private static final String RETURN_TAG = "dimensionworks_self_delivery_return";
    private static final int CHOICE_TIMEOUT = 600;
    private static final int DEPARTURE_TICKS = SelfDeliveryMotion.DEPARTURE_MILLIS / 50;
    private static final int IMPACT_TICKS = SelfDeliveryMotion.IMPACT_MILLIS / 50;
    private static final int FLIGHT_TIMEOUT = 1_200;
    private static final Map<UUID, Choice> CHOICES = new HashMap<>();
    private static final Map<UUID, Flight> FLIGHTS = new HashMap<>();

    private SelfDeliveryController() {}

    /** A full charge becomes a one-use choice only for a live, online server player. */
    public static boolean offerChoice(ServerPlayer player, float pitch, float yaw) {
        if (!validSender(player) || player.server.getPlayerList().getPlayer(player.getUUID()) != player) return false;
        var candidates = player.server.getPlayerList().getPlayers().stream()
            .filter(target -> target != player && validTarget(target)
                && !target.serverLevel().dimension().equals(WDKeys.TRANSFER_LEVEL))
            .map(target -> new ElasticNetwork.SelfTarget(target.getUUID(), target.getGameProfile().getName()))
            .toList();
        CHOICES.put(player.getUUID(), new Choice(pitch, yaw, player.server.getTickCount() + CHOICE_TIMEOUT));
        ElasticNetwork.openChoice(player, candidates);
        return true;
    }

    public static boolean locksMovement(ServerPlayer player) {
        return CHOICES.containsKey(player.getUUID()) || FLIGHTS.containsKey(player.getUUID());
    }

    public static void chooseSuperJump(ServerPlayer player) {
        Choice choice = takeChoice(player);
        if (choice == null || !ElasticParcelState.canCharge(player)) {
            ElasticNetwork.finish(player);
            return;
        }
        Vec3 velocity = Vec3.directionFromRotation(choice.pitch, choice.yaw)
            .scale(ElasticCharge.speed(ElasticCharge.FULL_TICKS));
        player.setDeltaMovement(velocity);
        player.setOnGround(false);
        ElasticNetwork.launch(player);
        ElasticNetwork.finish(player);
    }

    public static void chooseTarget(ServerPlayer player, UUID targetId) {
        Choice choice = takeChoice(player);
        ServerPlayer target = player.server.getPlayerList().getPlayer(targetId);
        if (choice == null || !validSender(player) || !validTarget(target)
            || target == player || target.serverLevel().dimension().equals(WDKeys.TRANSFER_LEVEL)
            || ParcelDeliveryController.active(player) || ParcelFlight.active(player)
            || DispatchController.docked(player) || TransferServices.isTutorialLocked(player)) {
            player.displayClientMessage(Component.translatable("message.dimensionworks_transfer.self_delivery_unavailable"), true);
            ElasticNetwork.finish(player);
            return;
        }

        ReturnPoint origin = new ReturnPoint(player.level().dimension().location(), player.getX(), player.getY(),
            player.getZ(), player.getYRot(), player.getXRot());
        Vec3 anchor = player.position().add(0, SelfDeliveryMotion.HEIGHT, 0);
        var destinationBox = player.getBoundingBox().move(anchor.subtract(player.position()));
        if (!player.serverLevel().noCollision(player, destinationBox)) {
            player.displayClientMessage(Component.translatable("message.dimensionworks_transfer.self_delivery_unavailable"), true);
            ElasticNetwork.finish(player);
            return;
        }

        player.getPersistentData().put(RETURN_TAG, origin.save());
        CHOICES.remove(player.getUUID());
        Flight flight = new Flight(targetId, origin, anchor, Phase.DEPARTURE,
            player.server.getTickCount(), choice.yaw);
        FLIGHTS.put(player.getUUID(), flight);
        player.stopRiding();
        player.teleportTo(player.serverLevel(), anchor.x, anchor.y, anchor.z, choice.yaw, 0);
        player.setDeltaMovement(Vec3.ZERO);
        ElasticNetwork.departure(player, target, anchor);
    }

    public static void cancelSelection(ServerPlayer player) {
        CHOICES.remove(player.getUUID());
        Flight flight = FLIGHTS.get(player.getUUID());
        if (flight != null && flight.phase != Phase.IMPACT) abort(player, flight);
    }

    public static void arrivalReady(ServerPlayer player) {
        Flight flight = FLIGHTS.get(player.getUUID());
        if (flight == null || flight.phase != Phase.LOADING || !validSender(player)) return;
        FLIGHTS.put(player.getUUID(), flight.withArrivalRequested());
    }

    private static void beginApproach(ServerPlayer player, Flight flight) {
        ServerPlayer target = player.server.getPlayerList().getPlayer(flight.target);
        if (!validTarget(target) || target == player) {
            abort(player, flight);
            return;
        }
        if (!target.serverLevel().dimension().location().equals(player.level().dimension().location())) {
            abort(player, flight);
            return;
        }
        if (!chunksReady(target.serverLevel(), BlockPos.containing(target.position()))) return;
        Vec3 start = SelfDeliveryMotion.arrivalStart(target.position(), target.getYRot());
        if (!clearPosition(target.serverLevel(), player, start)
            || !target.serverLevel().getWorldBorder().isWithinBounds(BlockPos.containing(start))) {
            abort(player, flight);
            return;
        }
        Flight arriving = flight.withPhase(Phase.ARRIVAL, player.server.getTickCount(), target.getYRot());
        FLIGHTS.put(player.getUUID(), arriving);
        player.teleportTo(target.serverLevel(), start.x, start.y, start.z, target.getYRot(), -60);
        player.setDeltaMovement(Vec3.ZERO);
        ElasticNetwork.arrival(player, target);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post event) {
        tick(event.getServer());
    }

    public static void tick(MinecraftServer server) {
        for (var entry : List.copyOf(CHOICES.entrySet())) {
            if (server.getTickCount() < entry.getValue().expiresAt) continue;
            CHOICES.remove(entry.getKey());
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player != null) ElasticNetwork.finish(player);
        }
        for (var entry : List.copyOf(FLIGHTS.entrySet())) {
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            if (player == null) continue;
            Flight flight = FLIGHTS.get(entry.getKey());
            if (flight == null) continue;
            if (flight.phase == Phase.IMPACT) {
                hold(player, flight.anchor, flight.yaw, 0);
                if (server.getTickCount() - flight.startedAt >= IMPACT_TICKS) complete(player);
                continue;
            }
            if (!validSender(player) || server.getTickCount() - flight.startedAt > FLIGHT_TIMEOUT) {
                abort(player, flight);
                continue;
            }
            ServerPlayer target = server.getPlayerList().getPlayer(flight.target);
            if (!validTarget(target) || target.serverLevel().dimension().equals(WDKeys.TRANSFER_LEVEL)) {
                abort(player, flight);
                continue;
            }

            if (flight.phase == Phase.DEPARTURE) {
                hold(player, flight.anchor, flight.yaw, 0);
                if (server.getTickCount() - flight.startedAt >= DEPARTURE_TICKS) {
                    beginLoading(player, target, flight);
                }
            } else if (flight.phase == Phase.LOADING) {
                hold(player, flight.anchor, target.getYRot(), -60);
                if (flight.arrivalRequested) beginApproach(player, flight);
            } else if (flight.phase == Phase.ARRIVAL) {
                if (player.serverLevel() != target.serverLevel()) {
                    abort(player, flight);
                    continue;
                }
                int age = server.getTickCount() - flight.startedAt;
                Vec3 goal = SelfDeliveryMotion.arrivalGoal(target.position(), target.getYRot());
                Vec3 position = SelfDeliveryMotion.trackArrival(player.position(), goal, age);
                Vec3 movement = position.subtract(player.position());
                boolean contact = SelfDeliveryMotion.packageTouchesRecipient(
                    player.getBoundingBox().move(movement), target.getBoundingBox());
                boolean clear = contact
                    ? clearContactMovement(player, movement, target)
                    : clearMovement(player, movement);
                if (!clear) {
                    abort(player, flight);
                    continue;
                }
                float yaw = movement.horizontalDistanceSqr() > 1e-8
                    ? (float) Math.toDegrees(Math.atan2(-movement.x, movement.z)) : player.getYRot();
                float pitch = movement.lengthSqr() > 1e-8
                    ? (float) -Math.toDegrees(Math.asin(movement.y / movement.length())) : player.getXRot();
                hold(player, position, yaw, pitch);
                if (contact) {
                    beginImpact(player, flight, position, yaw);
                } else {
                    ElasticNetwork.trackingPosition(player);
                }
            }
        }
    }

    private static void beginImpact(ServerPlayer player, Flight flight, Vec3 position, float yaw) {
        if (!PlayerParcel.unpack(player)) {
            abort(player, flight);
            return;
        }
        UnpackFireworks.limitDuration(player.getUUID(), IMPACT_TICKS);
        player.getPersistentData().remove(RETURN_TAG);
        hold(player, position, yaw, 0);
        Flight impact = flight.withImpact(position, player.server.getTickCount(), yaw);
        FLIGHTS.put(player.getUUID(), impact);
        ElasticNetwork.trackingPosition(player);
        ElasticNetwork.impact(player, position);
    }

    private static void beginLoading(ServerPlayer player, ServerPlayer target, Flight flight) {
        ServerLevel destination = target.serverLevel();
        Vec3 start = SelfDeliveryMotion.arrivalStart(target.position(), target.getYRot());
        if (!clearPosition(destination, player, start)) {
            abort(player, flight);
            return;
        }
        Flight loading = new Flight(flight.target, flight.origin, start, Phase.LOADING,
            player.server.getTickCount(), target.getYRot());
        FLIGHTS.put(player.getUUID(), loading);
        // Send presentation metadata before teleport so the level-screen mixin can replace
        // the receiving screen for every source/destination dimension pair.
        ElasticNetwork.loading(player, target);
        player.teleportTo(destination, start.x, start.y, start.z, target.getYRot(), -60);
        player.setDeltaMovement(Vec3.ZERO);
    }

    private static Choice takeChoice(ServerPlayer player) {
        Choice choice = CHOICES.remove(player.getUUID());
        if (choice == null || player.server.getTickCount() >= choice.expiresAt) return null;
        return choice;
    }

    private static void hold(ServerPlayer player, Vec3 position, float yaw, float pitch) {
        player.setPos(position);
        player.setDeltaMovement(Vec3.ZERO);
        player.setYRot(yaw);
        player.setYBodyRot(yaw);
        player.setXRot(pitch);
        player.fallDistance = 0;
    }

    private static boolean clearPosition(ServerLevel level, ServerPlayer player, Vec3 position) {
        BlockPos block = BlockPos.containing(position);
        return level.hasChunkAt(block)
            && level.noCollision(player, player.getBoundingBox().move(position.subtract(player.position())));
    }

    private static boolean clearMovement(ServerPlayer player, Vec3 movement) {
        ServerLevel level = player.serverLevel();
        BlockPos next = BlockPos.containing(player.position().add(movement));
        return level.hasChunkAt(next) && level.getWorldBorder().isWithinBounds(next)
            && level.noCollision(player, player.getBoundingBox().expandTowards(movement));
    }

    private static boolean clearContactMovement(ServerPlayer player, Vec3 movement, ServerPlayer target) {
        ServerLevel level = player.serverLevel();
        BlockPos next = BlockPos.containing(player.position().add(movement));
        var swept = player.getBoundingBox().expandTowards(movement);
        return level.hasChunkAt(next) && level.getWorldBorder().isWithinBounds(next)
            && level.noBlockCollision(player, swept)
            && level.getEntities(player, swept, entity -> entity != target && entity.canBeCollidedWith()).isEmpty();
    }

    private static boolean chunksReady(ServerLevel level, BlockPos center) {
        int centerX = center.getX() >> 4;
        int centerZ = center.getZ() >> 4;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (level.getChunkSource().getChunk(centerX + dx, centerZ + dz,
                    net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) == null) return false;
            }
        }
        return true;
    }

    private static boolean validSender(ServerPlayer player) {
        return player.isAlive() && !player.isSpectator() && PlayerParcel.isPacked(player)
            && ElasticParcelState.isElastic(player)
            && !player.serverLevel().dimension().equals(WDKeys.TRANSFER_LEVEL)
            && !DispatchController.docked(player) && !ParcelFlight.active(player)
            && !ParcelDeliveryController.active(player) && !TransferServices.isTutorialLocked(player);
    }

    private static boolean validTarget(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator();
    }

    private static void complete(ServerPlayer player) {
        FLIGHTS.remove(player.getUUID());
        player.getPersistentData().remove(RETURN_TAG);
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.setXRot(0);
        player.resetFallDistance();
        ElasticNetwork.finishArrival(player);
    }

    private static void abort(ServerPlayer player, Flight flight) {
        FLIGHTS.remove(player.getUUID());
        if (!player.isAlive()) return;
        restore(player, flight.origin);
        ElasticNetwork.finish(player);
        player.displayClientMessage(Component.translatable("message.dimensionworks_transfer.self_delivery_cancelled"), true);
    }

    private static void restore(ServerPlayer player, ReturnPoint point) {
        var key = net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, point.dimension());
        ServerLevel origin = player.server.getLevel(key);
        if (origin == null) {
            throw new IllegalStateException("Self-delivery origin dimension missing: " + point.dimension());
        }
        player.teleportTo(origin, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        player.getPersistentData().remove(RETURN_TAG);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CHOICES.remove(player.getUUID());
            Flight flight = FLIGHTS.remove(player.getUUID());
            if (flight != null && flight.phase != Phase.IMPACT && player.isAlive()) restore(player, flight.origin);
        }
    }

    @SubscribeEvent
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FLIGHTS.remove(player.getUUID());
            CHOICES.remove(player.getUUID());
            restorePersistent(player);
        }
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) restorePersistent(player);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppingEvent event) {
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) {
            Flight flight = FLIGHTS.remove(player.getUUID());
            if (flight != null && flight.phase != Phase.IMPACT && player.isAlive()) restore(player, flight.origin);
        }
        CHOICES.clear();
        FLIGHTS.clear();
    }

    private static void restorePersistent(ServerPlayer player) {
        var data = player.getPersistentData();
        if (!data.contains(RETURN_TAG, net.minecraft.nbt.Tag.TAG_COMPOUND)) return;
        ReturnPoint origin = ReturnPoint.load(data.getCompound(RETURN_TAG));
        restore(player, origin);
        ElasticNetwork.finish(player);
    }

    private enum Phase { DEPARTURE, LOADING, ARRIVAL, IMPACT }
    private record Choice(float pitch, float yaw, int expiresAt) {}
    private record Flight(UUID target, ReturnPoint origin, Vec3 anchor, Phase phase, int startedAt,
                          float yaw, boolean arrivalRequested) {
        private Flight(UUID target, ReturnPoint origin, Vec3 anchor, Phase phase, int startedAt, float yaw) {
            this(target, origin, anchor, phase, startedAt, yaw, false);
        }
        private Flight withPhase(Phase next, int started, float nextYaw) {
            return new Flight(target, origin, anchor, next, started, nextYaw);
        }
        private Flight withImpact(Vec3 position, int started, float impactYaw) {
            return new Flight(target, origin, position, Phase.IMPACT, started, impactYaw);
        }
        private Flight withArrivalRequested() {
            return new Flight(target, origin, anchor, phase, startedAt, yaw, true);
        }
    }
}
