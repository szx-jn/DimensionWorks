package dev.szx.dimensionworks.transfer.delivery;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.dispatch.AlexCavesDestination;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.dispatch.TwilightDestination;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** All authoritative transitions run on the server thread, outside world entity ticking. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID)
public final class ParcelDeliveryController {
    private ParcelDeliveryController() {}

    public static boolean active(ServerPlayer player) {
        return player.server.isSameThread() && ParcelDeliveryState.get(player.server).sessions.containsKey(player.getUUID());
    }

    public static boolean locksMovement(ServerPlayer player) {
        if (!player.server.isSameThread()) return false;
        var state = ParcelDeliveryState.get(player.server);
        return state.sessions.containsKey(player.getUUID()) || state.slaps.locked(player.getUUID());
    }

    /** Called only by the native item release path; the client cannot supply cargo or charge duration. */
    public static void release(ServerPlayer sender, ItemStack held) {
        if (held.isEmpty() || !PackageItem.isPackage(held) || locksMovement(sender) || !valid(sender)
            || ParcelFlight.active(sender) || DispatchController.docked(sender) || TransferServices.isTutorialLocked(sender)) return;
        String address = PackageItem.getAddress(held);
        var target = sender.server.getPlayerList().getPlayers().stream()
            .filter(player -> valid(player) && ParcelThrowRules.matches(address, player.getGameProfile().getName()))
            .findFirst().orElse(null);
        ItemStack cargo = held.copyWithCount(1);
        held.shrink(1);
        sender.inventoryMenu.broadcastChanges();
        var origin = new ReturnPoint(sender.level().dimension().location(), sender.getX(), sender.getY(),
            sender.getZ(), sender.getYRot(), sender.getXRot());
        double y = Math.max(sender.getY(), Math.min(sender.getY() + 250, sender.level().getMaxBuildHeight() - 4));
        Vec3 anchor = new Vec3(sender.getX(), y, sender.getZ());
        if (!sender.level().noCollision(sender, sender.getBoundingBox().move(anchor.subtract(sender.position())))) {
            anchor = sender.position();
        }
        sender.closeContainer();
        sender.stopRiding();
        var state = ParcelDeliveryState.get(sender.server);
        boolean leftArm = (sender.getUsedItemHand() == InteractionHand.MAIN_HAND)
            == (sender.getMainArm() == HumanoidArm.LEFT);
        var session = new ParcelDeliveryState.Session(UUID.randomUUID(), target == null ? null : target.getUUID(),
            origin, anchor, Vec3.directionFromRotation(0, sender.getYRot()), cargo, leftArm,
            sender.server.getTickCount(), null, null);
        state.returns.put(sender.getUUID(), origin);
        state.sessions.put(sender.getUUID(), session);
        state.setDirty();
        sender.teleportTo(sender.serverLevel(), anchor.x, anchor.y, anchor.z, sender.getYRot(), 0);
        hold(sender, session);
        sender.connection.send(new ClientboundSetEntityMotionPacket(sender));
        ParcelDeliveryNetwork.send(sender, sender.getUUID(), session, ParcelDeliveryNetwork.START);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) { tick(event.getServer()); }

    public static void tick(MinecraftServer server) {
        var state = ParcelDeliveryState.get(server);
        for (UUID uuid : List.copyOf(state.sessions.keySet())) {
            var session = state.sessions.get(uuid);
            var sender = server.getPlayerList().getPlayer(uuid);
            var target = target(server, session);
            if (sender == null) { state.sessions.remove(uuid); continue; }
            int age = server.getTickCount() - session.started();
            if (!valid(sender) || !sender.level().dimension().location().equals(session.heldDimension())
                || (session.target() != null && !valid(target))
                || (age >= ParcelThrowRules.ARRIVAL && target == null)) {
                finish(sender, false);
                continue;
            }
            if (age == ParcelThrowRules.ARRIVAL) {
                var view = moveToRecipientView(sender, target, session);
                if (view != null) {
                    session = session.atRecipient(view);
                    state.sessions.put(uuid, session);
                }
            }
            hold(sender, session);
            if (age == ParcelThrowRules.WINDUP) {
                sender.serverLevel().playSound(null, sender.blockPosition(), SoundEvents.TRIDENT_THROW.value(),
                    SoundSource.PLAYERS, 1, .6f);
                if (ParcelContentsDelivery.overloaded(session.box())) {
                    finish(sender, false, ItemStack.EMPTY, "message.dimensionworks_transfer.parcel_overloaded");
                    continue;
                }
            }
            if (age < ParcelThrowRules.WINDUP && age % 2 == 0) {
                Vec3 flame = session.anchor().add(session.direction().scale(.35)).add(0, 1.2, 0);
                sender.serverLevel().sendParticles(ParticleTypes.FLAME, flame.x, flame.y, flame.z,
                    3, .12, .18, .12, .01);
                sender.serverLevel().sendParticles(ParticleTypes.SMOKE, flame.x, flame.y, flame.z,
                    2, .18, .22, .18, .008);
            }
            if (age == ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT / 2
                || age == ParcelThrowRules.ARRIVAL - 3) {
                Vec3 sonicWall = session.anchor().add(0, 1.2, 0)
                    .add(session.direction().scale(ParcelThrowRules.distance(age)));
                sender.serverLevel().sendParticles(ParticleTypes.SONIC_BOOM, sonicWall.x, sonicWall.y,
                    sonicWall.z, 1, 0, 0, 0, 0);
                sender.serverLevel().sendParticles(ParticleTypes.CLOUD, sonicWall.x, sonicWall.y,
                    sonicWall.z, 10, .18, .18, .18, .04);
            }
            if (age >= ParcelThrowRules.ARRIVAL) approach(state, sender, target, session, age - ParcelThrowRules.ARRIVAL);
        }
        ParcelSlapController.tick(server, state);
    }

    private static void approach(ParcelDeliveryState state, ServerPlayer sender, ServerPlayer target,
                                 ParcelDeliveryState.Session session, int pursuitTicks) {
        var dimension = target.level().dimension().location();
        var targetBox = target.getBoundingBox();
        var previous = session.approach();
        ParcelApproach.Step step;
        if (previous == null || !previous.dimension().equals(dimension)) {
            Vec3 forward = Vec3.directionFromRotation(0, target.getYRot());
            step = new ParcelApproach.Step(ParcelApproach.entry(targetBox.getCenter(), forward), false);
        } else {
            var style = ((PackageItem) session.box().getItem()).style;
            double halfWidth = style.width() * ParcelThrowRules.ARRIVAL_MODEL_SCALE / 32;
            double halfHeight = style.height() * ParcelThrowRules.ARRIVAL_MODEL_SCALE / 32;
            step = ParcelApproach.advance(previous.position(), targetBox.inflate(halfWidth, halfHeight, halfWidth));
        }
        session = session.advanceApproach(new ParcelDeliveryState.View(dimension, step.position()));
        state.sessions.put(sender.getUUID(), session);
        ParcelDeliveryNetwork.send(target, sender.getUUID(), session, ParcelDeliveryNetwork.APPROACH);
        if (sender != target) {
            ParcelDeliveryNetwork.sendTo(sender, target, sender.getUUID(), session, ParcelDeliveryNetwork.APPROACH);
        }
        if (step.hit()) {
            boolean liveCargo = ParcelContentsDelivery.containsLiveCargo(session.box());
            if (liveCargo) ParcelSlapController.protect(target);
            ItemStack remainder = ParcelContentsDelivery.deliver(target, session.box());
            finish(sender, remainder.isEmpty(), remainder);
            if (liveCargo) ParcelSlapController.offer(state, target, sender);
        } else if (pursuitTicks >= ParcelThrowRules.PURSUIT_TIMEOUT) {
            Vec3 end = step.position();
            target.serverLevel().sendParticles(ParticleTypes.POOF, end.x, end.y, end.z, 14, .23, .23, .23, .03);
            target.serverLevel().playSound(null, end.x, end.y, end.z, SoundEvents.FIRE_EXTINGUISH,
                SoundSource.PLAYERS, .45f, 1.25f);
            finish(sender, false, ItemStack.EMPTY, "message.dimensionworks_transfer.parcel_timeout");
        }
    }

    private static void hold(ServerPlayer player, ParcelDeliveryState.Session session) {
        player.setPos(session.heldPosition());
        player.setDeltaMovement(Vec3.ZERO);
        player.setYRot(session.origin().yaw());
        player.setYBodyRot(session.origin().yaw());
        player.setXRot(0);
        player.resetFallDistance();
    }

    private static ParcelDeliveryState.View moveToRecipientView(ServerPlayer sender, ServerPlayer target,
                                                                ParcelDeliveryState.Session session) {
        ServerLevel level = target.serverLevel();
        var source = sender.serverLevel().dimension();
        // A viewing shot must not leave an isolated plot or carry the sender out of an entry-gated dimension.
        if (sender.serverLevel() != level && (source.equals(WDKeys.TRANSFER_LEVEL) || level.dimension().equals(WDKeys.TRANSFER_LEVEL)
            || AlexCavesDestination.fromKey(source) != null || source.equals(TwilightDestination.KEY))) return null;
        if (sender == target) {
            var origin = session.origin();
            sender.teleportTo(level, origin.x(), origin.y(), origin.z(), origin.yaw(), 0);
            return new ParcelDeliveryState.View(level.dimension().location(), sender.position());
        }
        Vec3 destination = target.position().add(session.direction().scale(-4)).add(0, .2, 0);
        if (!clearView(sender, level, destination)) {
            destination = target.position().add(0, 8, 0);
            if (!clearView(sender, level, destination)) return null;
        }
        sender.teleportTo(level, destination.x, destination.y, destination.z, target.getYRot(), target.getXRot());
        return sender.serverLevel() == level
            ? new ParcelDeliveryState.View(level.dimension().location(), sender.position()) : null;
    }

    private static boolean clearView(ServerPlayer sender, ServerLevel level, Vec3 destination) {
        return level.hasChunkAt(BlockPos.containing(destination))
            && level.noCollision(sender, sender.getBoundingBox().move(destination.subtract(sender.position())));
    }

    private static boolean valid(ServerPlayer player) {
        return player != null && player.isAlive() && !player.isSpectator();
    }

    private static ServerPlayer target(MinecraftServer server, ParcelDeliveryState.Session session) {
        return session.target() == null ? null : server.getPlayerList().getPlayer(session.target());
    }

    public static void finish(ServerPlayer sender, boolean success) {
        finish(sender, success, ItemStack.EMPTY);
    }

    private static void finish(ServerPlayer sender, boolean success, ItemStack remainder) {
        finish(sender, success, remainder, "message.dimensionworks_transfer.parcel_lost");
    }

    private static void finish(ServerPlayer sender, boolean success, ItemStack remainder, String failureMessage) {
        var state = ParcelDeliveryState.get(sender.server);
        var session = state.sessions.remove(sender.getUUID());
        if (session == null) return;
        ParcelDeliveryNetwork.send(sender, sender.getUUID(), session, ParcelDeliveryNetwork.END);
        ServerPlayer target = target(sender.server, session);
        if (target != null) {
            if (target != sender) ParcelDeliveryNetwork.send(target, sender.getUUID(), session, ParcelDeliveryNetwork.END);
            if (success) {
                Vec3 head = target.position().add(0, target.getBbHeight() + .75, 0);
                target.serverLevel().sendParticles(ParticleTypes.POOF, head.x, head.y, head.z, 24, .45, .35, .45, .05);
                target.serverLevel().playSound(null, target.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS,
                    SoundSource.PLAYERS, 1, 1);
            }
        }
        if (sender.isAlive()) recover(sender);
        if (!remainder.isEmpty()) {
            sender.getInventory().placeItemBackInInventory(remainder);
            sender.inventoryMenu.broadcastChanges();
            sender.sendSystemMessage(Component.translatable("message.dimensionworks_transfer.parcel_returned"));
        } else if (!success) {
            sender.sendSystemMessage(Component.translatable(failureMessage));
        }
    }

    public static void recover(ServerPlayer player) {
        var state = ParcelDeliveryState.get(player.server);
        ReturnPoint point = state.returns.get(player.getUUID());
        if (point == null) return;
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, point.dimension()));
        if (level == null) throw new IllegalStateException("Parcel return dimension missing: " + point.dimension());
        player.teleportTo(level, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        if (player.serverLevel() != level) {
            WDTransfer.LOGGER.warn("Parcel return to {} was refused for {}; keeping the return point",
                point.dimension(), player.getGameProfile().getName());
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.resetFallDistance();
        state.returns.remove(player.getUUID());
        state.setDirty();
    }

    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active(player)
            && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            finish(player, false);
            ParcelSlapController.logout(player);
        }
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) recover(player);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) recover(player);
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        ParcelSlapController.stop(event.getServer());
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) finish(player, false);
    }
}
