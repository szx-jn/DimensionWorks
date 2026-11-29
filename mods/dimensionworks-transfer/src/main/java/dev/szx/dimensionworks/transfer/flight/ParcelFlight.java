package dev.szx.dimensionworks.transfer.flight;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Server-thread ownership of in-flight players; dimension changes happen outside level ticking. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID)
public final class ParcelFlight {
    private static final Map<UUID, Flight> ACTIVE = new HashMap<>();

    private ParcelFlight() {}

    public static boolean active(ServerPlayer player) {
        return ACTIVE.containsKey(player.getUUID());
    }

    public static boolean start(ServerPlayer player, ResourceLocation destination, Vec3 emitter,
                                PackingPolicy packingPolicy,
                                Predicate<ServerPlayer> travel) {
        if (!player.isAlive() || player.isSpectator() || active(player)) return false;
        boolean temporary = packingPolicy == PackingPolicy.ENSURE_PACKED && !PlayerParcel.isPacked(player);
        player.stopRiding();
        if (packingPolicy == PackingPolicy.ENSURE_PACKED && !PlayerParcel.pack(player)) return false;
        hold(player, player.position());
        ACTIVE.put(player.getUUID(), new Flight(player.level().dimension(), player.position(), temporary,
            travel, player.server.getTickCount() + FlightMotion.DEPARTURE));
        TransferNetwork.flight(player, destination, emitter);
        return true;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    public static void tick(ServerPlayer player) {
        Flight flight = ACTIVE.get(player.getUUID());
        if (flight == null) return;
        if (!player.isAlive() || !player.level().dimension().equals(flight.dimension)) {
            ACTIVE.remove(player.getUUID());
            finish(player, flight, true);
            return;
        }
        hold(player, flight.anchor);
        if (player.server.getTickCount() < flight.until) return;
        if (flight.travel == null) {
            ACTIVE.remove(player.getUUID());
            finish(player, flight, true);
            return;
        }
        boolean arrived;
        try {
            arrived = flight.travel.test(player);
        } catch (RuntimeException exception) {
            WDTransfer.LOGGER.error("Parcel flight failed for {}", player.getGameProfile().getName(), exception);
            arrived = false;
        }
        if (arrived) {
            ACTIVE.put(player.getUUID(), new Flight(player.level().dimension(), player.position(), flight.temporary,
                null, player.server.getTickCount() + 1200));
            TransferNetwork.arrived(player, player.position());
        } else {
            ACTIVE.remove(player.getUUID());
            finish(player, flight, true);
        }
    }

    public static void arrivedClient(ServerPlayer player) {
        Flight flight = ACTIVE.get(player.getUUID());
        if (flight != null && flight.travel == null) {
            ACTIVE.remove(player.getUUID());
            finish(player, flight, false);
        }
    }

    private static void hold(ServerPlayer player, Vec3 anchor) {
        player.setPos(anchor);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
    }

    private static void finish(ServerPlayer player, Flight flight, boolean cancel) {
        if (cancel && flight.temporary) PlayerParcel.unpack(player);
        if (cancel) TransferNetwork.cancelCinematic(player);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) discard(player);
    }

    @SubscribeEvent
    public static void stop(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) discard(player);
        ACTIVE.clear();
    }

    private static void discard(ServerPlayer player) {
        Flight flight = ACTIVE.remove(player.getUUID());
        if (flight != null) finish(player, flight, true);
    }

    private record Flight(ResourceKey<Level> dimension, Vec3 anchor, boolean temporary,
                          Predicate<ServerPlayer> travel, int until) {}

    public enum PackingPolicy {
        ENSURE_PACKED,
        PRESERVE
    }
}
