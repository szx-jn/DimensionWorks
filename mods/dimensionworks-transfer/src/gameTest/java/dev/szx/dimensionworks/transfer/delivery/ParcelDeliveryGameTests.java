package dev.szx.dimensionworks.transfer.delivery;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.index.CMPItems;
import dev.szx.dimensionworks.transfer.FixtureConnection;
import dev.szx.dimensionworks.transfer.WDTransfer;
import java.util.UUID;
import java.util.Map;
import java.util.List;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WDTransfer.MOD_ID)
@PrefixGameTestTemplate(false)
public class ParcelDeliveryGameTests {
    private static ServerPlayer player(GameTestHelper helper, String name) {
        var server = helper.getLevel().getServer();
        var player = new ServerPlayer(server, helper.getLevel(),
            new GameProfile(UUID.randomUUID(), name),
            net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new FixtureConnection(), player,
            CommonListenerCookie.createInitial(player.getGameProfile(), false));
        player.setPos(helper.absolutePos(new BlockPos(2, 2, 2)).getCenter());
        return player;
    }

    private static ItemStack packageOf(ItemStack... contents) {
        ItemStack box = PackageItem.containing(java.util.List.of(contents));
        PackageItem.addAddress(box, "@ParcelTarget");
        return box;
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> online(GameTestHelper helper) {
        try {
            var field = PlayerList.class.getDeclaredField("playersByUUID");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayer>) field.get(helper.getLevel().getServer().getPlayerList());
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> playerList(GameTestHelper helper) {
        try {
            var field = PlayerList.class.getDeclaredField("players");
            field.setAccessible(true);
            return (List<ServerPlayer>) field.get(helper.getLevel().getServer().getPlayerList());
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError(exception);
        }
    }

    @GameTest(template = "empty")
    public static void contentsCommitOnlyWhenAllOrdinaryItemsFit(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        var box = packageOf(new ItemStack(Items.DIAMOND, 3));
        helper.assertTrue(ParcelContentsDelivery.deliver(target, box), "An empty inventory must accept the package");
        helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 3, "All ordinary items must be delivered");

        for (int i = 0; i < target.getInventory().items.size(); i++) {
            target.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        }
        var fullBox = packageOf(new ItemStack(Items.EMERALD, 2));
        helper.assertTrue(!ParcelContentsDelivery.deliver(target, fullBox), "A full inventory must reject the whole package");
        helper.assertTrue(target.getInventory().countItem(Items.EMERALD) == 0
            && target.getInventory().countItem(Items.DIRT) == 36 * 64,
            "Failed delivery must not partially modify inventory");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void spawnEggsUseServerEntitySpawning(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        var box = packageOf(new ItemStack(Items.PIG_SPAWN_EGG, 1));
        helper.assertTrue(ParcelContentsDelivery.deliver(target, box), "A valid spawn egg must complete delivery");
        var center = target.position();
        int pigs = helper.getLevel().getEntities(net.minecraft.world.entity.EntityType.PIG,
            new AABB(center.x - 4, center.y - 1, center.z - 4, center.x + 4, center.y + 6, center.z + 4),
            entity -> true).size();
        helper.assertTrue(pigs == 1, "Spawn eggs must summon entities server-side rather than enter inventory");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void packedMobEggRestoresTheCapturedEntitySnapshot(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        var original = net.minecraft.world.entity.EntityType.PIG.create(helper.getLevel());
        helper.assertTrue(original != null, "Pig fixture must be constructible");
        original.getPersistentData().putInt("parcel_snapshot", 42);
        var snapshot = new net.minecraft.nbt.CompoundTag();
        original.saveWithoutId(snapshot);
        snapshot.putString("id", "minecraft:pig");
        var packedEgg = new ItemStack(CMPItems.PACKED_MOB_SPAWN_EGG.get());
        packedEgg.set(net.minecraft.core.component.DataComponents.ENTITY_DATA, CustomData.of(snapshot));
        original.discard();

        helper.assertTrue(ParcelContentsDelivery.deliver(target, packageOf(packedEgg)),
            "A CMP snapshot egg must restore successfully");
        var center = target.position();
        var pigs = helper.getLevel().getEntities(net.minecraft.world.entity.EntityType.PIG,
            new AABB(center.x - 4, center.y - 1, center.z - 4, center.x + 4, center.y + 6, center.z + 4),
            entity -> entity.getPersistentData().getInt("parcel_snapshot") == 42);
        helper.assertTrue(pigs.size() == 1, "CMP snapshot data must survive targeted delivery");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void targetedThrowConsumesPackageDeliversAndReturnsSender(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var sender = player(helper, "ParcelSender");
        sender.setPos(helper.absolutePos(new BlockPos(1, 2, 1)).getX() + .173,
            helper.absolutePos(new BlockPos(1, 2, 1)).getY(),
            helper.absolutePos(new BlockPos(1, 2, 1)).getZ() + .427);
        var recipient = player(helper, "ParcelTarget");
        recipient.teleportTo(server.getLevel(net.minecraft.world.level.Level.NETHER), .5, 80, .5, 0, 0);
        var players = online(helper);
        var livePlayers = playerList(helper);
        players.put(sender.getUUID(), sender);
        players.put(recipient.getUUID(), recipient);
        livePlayers.add(sender);
        livePlayers.add(recipient);
        helper.getLevel().players().add(sender);
        helper.getLevel().players().add(recipient);
        var origin = sender.position();
        var originalMotionFlags = MotionFlags.capture(sender);
        sender.setItemInHand(InteractionHand.MAIN_HAND, packageOf(new ItemStack(Items.DIAMOND, 5)));
        ItemStack held = sender.getItemInHand(InteractionHand.MAIN_HAND);
        held.getItem().releaseUsing(held, sender.level(), sender, held.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        helper.assertTrue(sender.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(),
            "The thrown package must be consumed immediately");
        assertFrozen(helper, sender, originalMotionFlags);
        helper.runAfterDelay(ParcelThrowRules.WINDUP + 5, () -> assertFrozen(helper, sender, originalMotionFlags));
        helper.runAfterDelay(ParcelThrowRules.ARRIVAL + 5, () -> assertFrozen(helper, sender, originalMotionFlags));
        helper.runAfterDelay(ParcelThrowRules.COMPLETE + 5, () -> {
            try {
                helper.assertTrue(recipient.getInventory().countItem(Items.DIAMOND) == 5,
                    "The online exact-name recipient must receive the full contents");
                helper.assertTrue(sender.position().distanceTo(origin) < 1.0e-6,
                    "The thrower must return to the exact saved position");
                assertMovementRestored(helper, sender, originalMotionFlags);
                helper.succeed();
            } finally {
                players.remove(sender.getUUID());
                players.remove(recipient.getUUID());
                livePlayers.remove(sender);
                livePlayers.remove(recipient);
                helper.getLevel().players().remove(sender);
                helper.getLevel().players().remove(recipient);
                sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                recipient.serverLevel().removePlayerImmediately(recipient, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }

    @GameTest(template = "empty")
    public static void unmatchedAddressConsumesPackageWithoutCreatingFlight(GameTestHelper helper) {
        var sender = player(helper, "ParcelSender");
        var players = online(helper);
        var livePlayers = playerList(helper);
        players.put(sender.getUUID(), sender);
        livePlayers.add(sender);
        helper.getLevel().players().add(sender);
        var box = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND, 5)));
        PackageItem.addAddress(box, "@ParcelMissing");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        ItemStack held = sender.getItemInHand(InteractionHand.MAIN_HAND);

        held.getItem().releaseUsing(held, sender.level(), sender,
            held.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);

        helper.assertTrue(held.isEmpty(), "An unmatched addressed package must still be consumed");
        helper.assertTrue(!ParcelDeliveryState.get(sender.server).sessions.containsKey(sender.getUUID()),
            "An unmatched address must not start an animation session");
        players.remove(sender.getUUID());
        livePlayers.remove(sender);
        helper.getLevel().players().remove(sender);
        sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void recipientLeavingDuringFlightConsumesCargoAndReturnsSender(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var sender = player(helper, "ParcelSender");
        var target = player(helper, "ParcelTarget");
        sender.setPos(helper.absolutePos(new BlockPos(1, 2, 1)).getX() + .173,
            helper.absolutePos(new BlockPos(1, 2, 1)).getY(),
            helper.absolutePos(new BlockPos(1, 2, 1)).getZ() + .427);
        var players = online(helper);
        var livePlayers = playerList(helper);
        players.put(sender.getUUID(), sender);
        players.put(target.getUUID(), target);
        livePlayers.add(sender);
        livePlayers.add(target);
        helper.getLevel().players().add(sender);
        helper.getLevel().players().add(target);
        var origin = sender.position();
        var originalMotionFlags = MotionFlags.capture(sender);
        sender.setItemInHand(InteractionHand.MAIN_HAND, packageOf(new ItemStack(Items.DIAMOND, 5)));
        ItemStack held = sender.getItemInHand(InteractionHand.MAIN_HAND);
        held.getItem().releaseUsing(held, sender.level(), sender,
            held.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        assertFrozen(helper, sender, originalMotionFlags);
        helper.runAfterDelay(2, () -> assertFrozen(helper, sender, originalMotionFlags));

        helper.runAfterDelay(5, () -> {
            players.remove(target.getUUID());
            livePlayers.remove(target);
            helper.getLevel().players().remove(target);
            target.serverLevel().removePlayerImmediately(target, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
        helper.runAfterDelay(ParcelThrowRules.COMPLETE + 5, () -> {
            try {
                helper.assertTrue(sender.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(),
                    "A recipient disconnect must not restore the consumed package");
                helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 0,
                    "Cargo must not be partially delivered after the recipient disconnects");
                helper.assertTrue(sender.position().distanceTo(origin) < 1.0e-6,
                    "The thrower must return after a failed flight");
                assertMovementRestored(helper, sender, originalMotionFlags);
                helper.succeed();
            } finally {
                players.remove(sender.getUUID());
                livePlayers.remove(sender);
                helper.getLevel().players().remove(sender);
                sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }

    private static void assertFrozen(GameTestHelper helper, ServerPlayer sender, MotionFlags originalFlags) {
        helper.assertTrue(ParcelDeliveryController.active(sender), "The movement check must run during delivery");
        var anchor = sender.position();
        sender.setDeltaMovement(1, -2, .5);
        sender.fallDistance = 12;
        sender.move(net.minecraft.world.entity.MoverType.SELF, sender.getDeltaMovement());
        helper.assertTrue(sender.position().distanceTo(anchor) < 1.0e-6,
            "Gravity and self movement must not displace the suspended thrower");
        helper.assertTrue(sender.getDeltaMovement().lengthSqr() == 0 && sender.fallDistance == 0,
            "Suspension must clear injected velocity and accumulated fall distance");
        sender.move(net.minecraft.world.entity.MoverType.PISTON, new net.minecraft.world.phys.Vec3(.3, -.4, 0));
        helper.assertTrue(sender.position().distanceTo(anchor) < 1.0e-6,
            "External movement must not displace the suspended thrower");
        helper.assertTrue(MotionFlags.capture(sender).equals(originalFlags),
            "Suspension must not modify gravity, physics, or player abilities");
    }

    private static void assertMovementRestored(GameTestHelper helper, ServerPlayer sender, MotionFlags originalFlags) {
        helper.assertTrue(!ParcelDeliveryController.active(sender), "Delivery must release its movement lock");
        helper.assertTrue(MotionFlags.capture(sender).equals(originalFlags),
            "Delivery cleanup must preserve the original gravity, physics, and abilities");
        var returned = sender.position();
        sender.move(net.minecraft.world.entity.MoverType.SELF, new net.minecraft.world.phys.Vec3(0, .25, 0));
        helper.assertTrue(Math.abs(sender.getY() - returned.y - .25) < 1.0e-6,
            "Normal player movement must resume after delivery cleanup");
    }

    private record MotionFlags(boolean noGravity, boolean noPhysics, boolean mayFly, boolean flying,
                               boolean invulnerable, boolean instabuild, float flyingSpeed, float walkingSpeed) {
        static MotionFlags capture(ServerPlayer player) {
            var abilities = player.getAbilities();
            return new MotionFlags(player.isNoGravity(), player.noPhysics, abilities.mayfly, abilities.flying,
                abilities.invulnerable, abilities.instabuild, abilities.getFlyingSpeed(), abilities.getWalkingSpeed());
        }
    }
}
