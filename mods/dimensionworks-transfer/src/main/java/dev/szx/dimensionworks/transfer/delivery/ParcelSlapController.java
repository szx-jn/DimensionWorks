package dev.szx.dimensionworks.transfer.delivery;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.dispatch.AlexCavesDestination;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.dispatch.TwilightDestination;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class ParcelSlapController {
    private static final int PROTECTION_TICKS = 30 * 20;

    private ParcelSlapController() {}

    static void protect(ServerPlayer recipient) {
        // The displayed level is one higher than the stored amplifier.
        recipient.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, PROTECTION_TICKS, 254));
    }

    static void offer(ParcelDeliveryState state, ServerPlayer recipient, ServerPlayer sender) {
        if (recipient == sender || !recipient.isAlive()) return;
        var offer = new Offer(UUID.randomUUID(), sender.getUUID());
        state.slaps.offers.put(recipient.getUUID(), offer);
        ParcelSlapNetwork.prompt(recipient, new ParcelSlapNetwork.Prompt(offer.id(), sender.getGameProfile().getName()));
    }

    static void choose(ServerPlayer recipient, ParcelSlapNetwork.Choice choice) {
        MinecraftServer server = recipient.server;
        var state = ParcelDeliveryState.get(server);
        var offer = state.slaps.offers.get(recipient.getUUID());
        if (offer == null || !offer.id().equals(choice.offer())) return;
        state.slaps.offers.remove(recipient.getUUID());
        if (!choice.slap()) return;

        var sender = server.getPlayerList().getPlayer(offer.sender());
        if (!available(recipient, state) || !available(sender, state)
            || !canStage(recipient.serverLevel(), sender.serverLevel())) {
            unavailable(recipient);
            return;
        }

        ServerLevel level = sender.serverLevel();
        Vec3 senderPosition = sender.position();
        float yaw = sender.getYRot();
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        double distance = (sender.getBbWidth() + recipient.getBbWidth()) / 2 + .65;
        Vec3 facing = senderPosition.add(forward.scale(distance));
        if (!level.hasChunkAt(BlockPos.containing(facing))
            || !level.getWorldBorder().isWithinBounds(BlockPos.containing(facing))
            || !level.noCollision(recipient, recipient.getBoundingBox().move(facing.subtract(recipient.position())))) {
            unavailable(recipient);
            return;
        }

        var origin = new ReturnPoint(recipient.level().dimension().location(), recipient.getX(), recipient.getY(),
            recipient.getZ(), recipient.getYRot(), recipient.getXRot());
        state.returns.put(recipient.getUUID(), origin);
        state.setDirty();
        recipient.closeContainer();
        float opposite = Mth.wrapDegrees(yaw + 180);
        recipient.teleportTo(level, facing.x, facing.y, facing.z, opposite, 0);
        if (recipient.serverLevel() != level || recipient.position().distanceToSqr(facing) > 1.0e-6) {
            ParcelDeliveryController.recover(recipient);
            unavailable(recipient);
            return;
        }

        var scene = new Scene(offer.id(), recipient.getUUID(), sender.getUUID(), level.dimension(),
            facing, senderPosition, yaw, server.getTickCount());
        state.slaps.playing.put(scene.recipient(), scene);
        state.slaps.playing.put(scene.sender(), scene);
        hold(recipient, facing, opposite);
        hold(sender, senderPosition, yaw);
        ParcelSlapNetwork.scene(recipient, sender, scene.visual(true));
    }

    private static boolean available(ServerPlayer player, ParcelDeliveryState state) {
        return player != null && player.isAlive() && !player.isSpectator() && !player.isPassenger()
            && !PlayerParcel.isPacked(player) && !state.returns.containsKey(player.getUUID())
            && !state.slaps.locked(player.getUUID()) && !ParcelFlight.active(player)
            && !DispatchController.docked(player) && !TransferServices.isTutorialLocked(player);
    }

    private static boolean canStage(ServerLevel source, ServerLevel destination) {
        return !source.dimension().equals(WDKeys.TRANSFER_LEVEL)
            && !destination.dimension().equals(WDKeys.TRANSFER_LEVEL)
            && (source == destination || (!gated(source.dimension()) && !gated(destination.dimension())));
    }

    private static boolean gated(ResourceKey<Level> dimension) {
        return TwilightDestination.KEY.equals(dimension) || AlexCavesDestination.fromKey(dimension) != null;
    }

    private static void unavailable(ServerPlayer recipient) {
        recipient.sendSystemMessage(Component.translatable("message.dimensionworks_transfer.parcel_slap_unavailable"));
    }

    static void tick(MinecraftServer server, ParcelDeliveryState state) {
        int tick = server.getTickCount();
        if (state.slaps.playing.isEmpty()) return;
        for (var scene : Set.copyOf(state.slaps.playing.values())) {
            var recipient = server.getPlayerList().getPlayer(scene.recipient());
            var sender = server.getPlayerList().getPlayer(scene.sender());
            int age = tick - scene.started();
            if (!present(recipient, scene.dimension()) || !present(sender, scene.dimension())
                || age >= ParcelSlapTiming.DURATION) {
                finish(state, scene, recipient, sender);
                continue;
            }
            hold(recipient, scene.recipientPosition(), Mth.wrapDegrees(scene.yaw() + 180));
            hold(sender, scene.senderPosition(), scene.yaw());
            if (age == ParcelSlapTiming.IMPACT) impact(recipient, sender);
        }
    }

    private static boolean present(ServerPlayer player, ResourceKey<Level> dimension) {
        return player != null && player.isAlive() && !player.isSpectator() && player.level().dimension().equals(dimension);
    }

    private static void hold(ServerPlayer player, Vec3 position, float yaw) {
        player.setPos(position);
        player.setDeltaMovement(Vec3.ZERO);
        player.setYRot(yaw);
        player.setYHeadRot(yaw);
        player.setYBodyRot(yaw);
        player.setXRot(0);
        player.resetFallDistance();
    }

    private static void impact(ServerPlayer recipient, ServerPlayer sender) {
        // This cinematic changes health directly so armor, absorption, and hurt timers do not absorb the slap.
        if (sender.getHealth() > 1) sender.setHealth(Math.max(1, sender.getHealth() - 2));
        recipient.swing(InteractionHand.MAIN_HAND, true);
        Vec3 face = sender.getEyePosition().add(sender.getLookAngle().scale(.28));
        sender.serverLevel().sendParticles(ParticleTypes.CRIT, face.x, face.y, face.z, 11, .18, .13, .18, .12);
        sender.serverLevel().playSound(null, face.x, face.y, face.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK,
            SoundSource.PLAYERS, 1, 1.1f);
    }

    private static void finish(ParcelDeliveryState state, Scene scene, ServerPlayer recipient, ServerPlayer sender) {
        state.slaps.playing.remove(scene.recipient());
        state.slaps.playing.remove(scene.sender());
        ParcelSlapNetwork.scene(recipient, sender, scene.visual(false));
        if (recipient != null && recipient.isAlive()) ParcelDeliveryController.recover(recipient);
    }

    static void logout(ServerPlayer player) {
        var server = player.server;
        var state = ParcelDeliveryState.get(server);
        state.slaps.offers.remove(player.getUUID());
        var scene = state.slaps.playing.get(player.getUUID());
        if (scene != null) {
            var players = server.getPlayerList();
            var actor = scene.recipient().equals(player.getUUID()) ? player : players.getPlayer(scene.recipient());
            finish(state, scene, actor, players.getPlayer(scene.sender()));
        }
    }

    static void stop(MinecraftServer server) {
        var state = ParcelDeliveryState.get(server);
        for (var scene : Set.copyOf(state.slaps.playing.values())) {
            var players = server.getPlayerList();
            finish(state, scene, players.getPlayer(scene.recipient()), players.getPlayer(scene.sender()));
        }
    }

    static final class State {
        final Map<UUID, Offer> offers = new HashMap<>();
        private final Map<UUID, Scene> playing = new HashMap<>();

        boolean locked(UUID player) {
            return playing.containsKey(player);
        }
    }

    record Offer(UUID id, UUID sender) {}

    private record Scene(UUID id, UUID recipient, UUID sender, ResourceKey<Level> dimension,
                         Vec3 recipientPosition, Vec3 senderPosition, float yaw, int started) {
        ParcelSlapNetwork.Visual visual(boolean active) {
            return new ParcelSlapNetwork.Visual(id, recipient, sender, active);
        }
    }
}
