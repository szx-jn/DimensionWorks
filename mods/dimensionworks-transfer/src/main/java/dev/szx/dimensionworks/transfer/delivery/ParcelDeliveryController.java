package dev.szx.dimensionworks.transfer.delivery;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import java.util.List;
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
import net.minecraft.tags.DamageTypeTags;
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

    public static boolean addressed(ItemStack box) {
        return PackageItem.isPackage(box) && ParcelThrowRules.addressed(PackageItem.getAddress(box));
    }

    /** Called only by the native item release path; the client cannot supply cargo or charge duration. */
    public static void release(ServerPlayer sender, ItemStack held) {
        if (held.isEmpty() || !addressed(held) || active(sender) || !sender.isAlive() || sender.isSpectator()
            || ParcelFlight.active(sender) || DispatchController.docked(sender) || TransferServices.isTutorialLocked(sender)) return;
        String address = PackageItem.getAddress(held);
        var target = sender.server.getPlayerList().getPlayers().stream()
            .filter(player -> ParcelThrowRules.matches(address, player.getGameProfile().getName())).findFirst().orElse(null);
        ItemStack cargo = held.copyWithCount(1);
        held.shrink(1);
        sender.inventoryMenu.broadcastChanges();
        if (target == null || !target.isAlive() || target.isSpectator()) { lost(sender); return; }
        var origin = new ReturnPoint(sender.level().dimension().location(), sender.getX(), sender.getY(),
            sender.getZ(), sender.getYRot(), sender.getXRot());
        double y = Math.min(sender.getY() + 250, sender.level().getMaxBuildHeight() - 4);
        Vec3 anchor = new Vec3(sender.getX(), y, sender.getZ());
        if (!sender.level().noCollision(sender, sender.getBoundingBox().move(anchor.subtract(sender.position())))) {
            lost(sender);
            return;
        }
        sender.closeContainer();
        sender.stopRiding();
        var state = ParcelDeliveryState.get(sender.server);
        boolean leftArm = (sender.getUsedItemHand() == net.minecraft.world.InteractionHand.MAIN_HAND)
            == (sender.getMainArm() == HumanoidArm.LEFT);
        var session = new ParcelDeliveryState.Session(UUID.randomUUID(), target.getUUID(), origin, anchor,
            Vec3.directionFromRotation(0, sender.getYRot()), cargo, leftArm, sender.server.getTickCount());
        state.returns.put(sender.getUUID(), origin);
        state.sessions.put(sender.getUUID(), session);
        state.setDirty();
        sender.teleportTo(sender.serverLevel(), anchor.x, anchor.y, anchor.z, sender.getYRot(), 0);
        hold(sender, session);
        ParcelDeliveryNetwork.send(sender, sender.getUUID(), session, ParcelDeliveryNetwork.START);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) { tick(event.getServer()); }

    public static void tick(MinecraftServer server) {
        var state = ParcelDeliveryState.get(server);
        for (UUID uuid : List.copyOf(state.sessions.keySet())) {
            var session = state.sessions.get(uuid);
            var sender = server.getPlayerList().getPlayer(uuid);
            var target = server.getPlayerList().getPlayer(session.target());
            if (sender == null) { state.sessions.remove(uuid); continue; }
            int age = server.getTickCount() - session.started();
            if (!sender.isAlive() || target == null || !target.isAlive() || target.isSpectator()) {
                finish(sender, false);
                continue;
            }
            if (age >= ParcelThrowRules.ARRIVAL
                && !sender.level().dimension().equals(target.level().dimension())) {
                if (age != ParcelThrowRules.ARRIVAL
                    || !moveToRecipientView(sender, target, session.direction())) {
                    finish(sender, false);
                    continue;
                }
            }
            var expectedDimension = age < ParcelThrowRules.ARRIVAL
                ? session.origin().dimension() : target.level().dimension().location();
            if (!sender.level().dimension().location().equals(expectedDimension)) {
                finish(sender, false);
                continue;
            }
            hold(sender, session);
            if (age == ParcelThrowRules.WINDUP) {
                sender.serverLevel().playSound(null, sender.blockPosition(), SoundEvents.TRIDENT_THROW.value(),
                    SoundSource.PLAYERS, 1, .6f);
            }
            if (age < ParcelThrowRules.WINDUP && age % 2 == 0) {
                Vec3 right = new Vec3(-session.direction().z, 0, session.direction().x);
                Vec3 flame = session.anchor().add(session.direction().scale(-.45))
                    .add(right.scale(.55)).add(0, 1.46, 0);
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
            if (age >= ParcelThrowRules.ARRIVAL && age < ParcelThrowRules.COMPLETE) {
                ParcelDeliveryNetwork.send(target, uuid, session, ParcelDeliveryNetwork.HOVER);
                ParcelDeliveryNetwork.sendTo(sender, target, uuid, session, ParcelDeliveryNetwork.HOVER);
            }
            if (age >= ParcelThrowRules.COMPLETE) {
                finish(sender, ParcelContentsDelivery.deliver(target, session.box()));
            }
        }
    }

    private static void hold(ServerPlayer player, ParcelDeliveryState.Session session) {
        if (player.level().dimension().location().equals(session.origin().dimension())) {
            player.setPos(session.anchor());
        }
        player.setDeltaMovement(Vec3.ZERO);
        player.setYRot(session.origin().yaw());
        player.setYBodyRot(session.origin().yaw());
        player.setXRot(0);
        player.fallDistance = 0;
    }

    private static boolean moveToRecipientView(ServerPlayer sender, ServerPlayer target, Vec3 direction) {
        ServerLevel level = target.serverLevel();
        Vec3 offset = direction.normalize().scale(-4).add(0, .2, 0);
        Vec3 destination = target.position().add(offset);
        var movedBox = sender.getBoundingBox().move(destination.subtract(sender.position()));
        if (!level.noCollision(sender, movedBox)) return false;
        sender.teleportTo(level, destination.x, destination.y, destination.z,
            target.getYRot(), target.getXRot());
        return true;
    }

    public static void finish(ServerPlayer sender, boolean success) {
        var state = ParcelDeliveryState.get(sender.server);
        var session = state.sessions.remove(sender.getUUID());
        if (session == null) return;
        ParcelDeliveryNetwork.send(sender, sender.getUUID(), session, ParcelDeliveryNetwork.END);
        ServerPlayer target = sender.server.getPlayerList().getPlayer(session.target());
        if (target != null) {
            ParcelDeliveryNetwork.send(target, sender.getUUID(), session, ParcelDeliveryNetwork.END);
            if (success) {
                Vec3 head = target.position().add(0, target.getBbHeight() + .75, 0);
                target.serverLevel().sendParticles(ParticleTypes.POOF, head.x, head.y, head.z, 24, .45, .35, .45, .05);
                target.serverLevel().playSound(null, target.blockPosition(), SoundEvents.BUNDLE_DROP_CONTENTS,
                    SoundSource.PLAYERS, 1, 1);
            }
        }
        if (!success) lost(sender);
        if (sender.isAlive()) recover(sender);
    }

    public static void recover(ServerPlayer player) {
        var state = ParcelDeliveryState.get(player.server);
        ReturnPoint point = state.returns.get(player.getUUID());
        if (point == null) return;
        ServerLevel level = player.server.getLevel(ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, point.dimension()));
        if (level == null) throw new IllegalStateException("Parcel return dimension missing: " + point.dimension());
        player.teleportTo(level, point.x(), point.y(), point.z(), point.yaw(), point.pitch());
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        state.returns.remove(player.getUUID());
        state.setDirty();
    }

    private static void lost(ServerPlayer sender) {
        sender.sendSystemMessage(Component.translatable("message.dimensionworks_transfer.parcel_lost"));
    }

    @SubscribeEvent public static void damage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && active(player)
            && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) event.setCanceled(true);
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) finish(player, false);
    }

    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) recover(player);
    }

    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) recover(player);
    }

    @SubscribeEvent public static void stop(ServerStoppingEvent event) {
        for (ServerPlayer player : List.copyOf(event.getServer().getPlayerList().getPlayers())) finish(player, false);
    }
}
