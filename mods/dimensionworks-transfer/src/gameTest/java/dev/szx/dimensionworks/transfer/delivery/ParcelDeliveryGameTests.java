package dev.szx.dimensionworks.transfer.delivery;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.index.CMPItems;
import dev.szx.dimensionworks.transfer.FixtureConnection;
import dev.szx.dimensionworks.transfer.WDTransfer;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WDTransfer.MOD_ID)
@PrefixGameTestTemplate(false)
public class ParcelDeliveryGameTests {
    private static final int STATIONARY_DELIVERY_DEADLINE = ParcelThrowRules.ARRIVAL + 25;

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return player(helper, name, new FixtureConnection());
    }

    private static ServerPlayer player(GameTestHelper helper, String name, FixtureConnection connection) {
        var server = helper.getLevel().getServer();
        var player = new ServerPlayer(server, helper.getLevel(),
            new GameProfile(UUID.randomUUID(), name),
            net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, connection, player,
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
        helper.assertTrue(ParcelContentsDelivery.deliver(target, box).isEmpty(), "An empty inventory must accept the package");
        helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 3, "All ordinary items must be delivered");

        for (int i = 0; i < target.getInventory().items.size(); i++) {
            target.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        }
        var fullBox = packageOf(new ItemStack(Items.EMERALD, 2));
        helper.assertTrue(ItemStack.matches(ParcelContentsDelivery.deliver(target, fullBox), fullBox),
            "A full inventory must return the complete package");
        helper.assertTrue(target.getInventory().countItem(Items.EMERALD) == 0
            && target.getInventory().countItem(Items.DIRT) == 36 * 64,
            "Failed delivery must not partially modify inventory");
        helper.succeed();
    }

    private static void prepareLandingPads(GameTestHelper helper, ServerPlayer target) {
        target.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2))));
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 1, 3), Blocks.STONE);
        helper.setBlock(new BlockPos(2, 2, 3), Blocks.STONE);
    }

    private static ItemStack pigEgg(String name, int count) {
        ItemStack egg = new ItemStack(Items.PIG_SPAWN_EGG, count);
        egg.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return egg;
    }

    @GameTest(template = "empty")
    public static void spawnEggsUseServerEntitySpawning(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        prepareLandingPads(helper, target);
        var box = packageOf(pigEgg("Parcel pig", 2));
        helper.assertTrue(ParcelContentsDelivery.deliver(target, box).isEmpty(), "The valid spawn eggs must complete delivery");
        var center = target.position();
        var pigs = helper.getLevel().getEntities(EntityType.PIG, target.getBoundingBox().inflate(5, 3, 5),
            entity -> entity.getName().getString().equals("Parcel pig"));
        helper.assertTrue(pigs.size() == 2 && target.getInventory().countItem(Items.PIG_SPAWN_EGG) == 0,
            "Every egg must summon a named entity rather than enter inventory");
        for (var pig : pigs) {
            Vec3 offset = pig.position().subtract(center);
            helper.assertTrue(offset.y == 0 && offset.horizontalDistanceSqr() <= 25
                    && !pig.getBoundingBox().intersects(target.getBoundingBox()),
                "Each pig must be at foot level within five horizontal blocks, without intersecting the player");
        }
        helper.assertTrue(!pigs.get(0).getBoundingBox().intersects(pigs.get(1).getBoundingBox()),
            "A batch of eggs must not spawn the entities inside each other");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 155)
    public static void liveCargoHitProtectsRecipientAndSlapReturnsThem(GameTestHelper helper) {
        var sender = player(helper, "SlapSender");
        var recipient = player(helper, "SlapTarget");
        sender.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 3, 1))));
        sender.setYRot(0);
        recipient.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 3, 1))));
        recipient.setYRot(39);
        recipient.setXRot(18);
        var senderOrigin = sender.position();
        var recipientOrigin = recipient.position();
        trackPlayers(helper, sender, recipient);

        var server = helper.getLevel().getServer();
        var state = ParcelDeliveryState.get(server);
        var box = packageOf(pigEgg("Special parcel pig", 1));
        PackageItem.addAddress(box, "@SlapTarget");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        box.getItem().releaseUsing(box, sender.level(), sender, box.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        helper.assertTrue(recipient.getEffect(MobEffects.DAMAGE_RESISTANCE) == null,
            "Protection must start at parcel contact, not launch");
        helper.runAfterDelay(STATIONARY_DELIVERY_DEADLINE, () -> {
            var effect = recipient.getEffect(MobEffects.DAMAGE_RESISTANCE);
            helper.assertTrue(effect != null && effect.getAmplifier() == 254 && effect.getDuration() >= 575
                && effect.getDuration() <= 600, "The recipient must receive 30 seconds of displayed Resistance 255");
            var offer = state.slaps.offers.get(recipient.getUUID());
            helper.assertTrue(offer != null && offer.sender().equals(sender.getUUID()) && sender.position().equals(senderOrigin),
                "The offer must name the real sender after returning them");
            ParcelSlapController.choose(sender, new ParcelSlapNetwork.Choice(offer.id(), true));
            helper.assertTrue(state.slaps.offers.get(recipient.getUUID()) == offer, "Other players cannot use this offer");
            sender.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 600, 254));
            sender.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 1));
            sender.setAbsorptionAmount(6);
            sender.getFoodData().setFoodLevel(14);
            helper.assertTrue(sender.getAbsorptionAmount() == 6, "The sender must have a real absorption shield");
            ParcelSlapController.choose(recipient, new ParcelSlapNetwork.Choice(offer.id(), true));
            helper.assertTrue(ParcelDeliveryController.locksMovement(sender) && ParcelDeliveryController.locksMovement(recipient),
                "The scene must lock movement while the players face one another");
            helper.assertTrue(recipient.getZ() > sender.getZ() && recipient.getLookAngle().dot(sender.getLookAngle()) < -.99,
                "The recipient must stand in front of the sender, facing them");
            sender.move(MoverType.SELF, new Vec3(2, 0, 0));
            helper.assertTrue(sender.position().equals(senderOrigin) && sender.getHealth() == 20,
                "Before impact the sender cannot move and has not lost health");
            ParcelSlapController.choose(recipient, new ParcelSlapNetwork.Choice(offer.id(), true));
        });
        helper.runAfterDelay(STATIONARY_DELIVERY_DEADLINE + ParcelSlapTiming.DURATION + 2, () -> {
            try {
                helper.assertTrue(sender.getHealth() == 18 && sender.getAbsorptionAmount() == 6,
                    "Exactly one hit must bypass Resistance and absorption: health=" + sender.getHealth()
                        + ", absorption=" + sender.getAbsorptionAmount());
                helper.assertTrue(!ParcelDeliveryController.locksMovement(sender) && recipient.position().equals(recipientOrigin)
                    && recipient.getYRot() == 39 && recipient.getXRot() == 18 && !state.returns.containsKey(recipient.getUUID()),
                    "End of scene must restore the full return point and unlock the sender");
                helper.succeed();
            } finally {
                untrackPlayers(helper, sender, recipient);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 90)
    public static void declinedOffersDoNothingAndSlapsCannotKill(GameTestHelper helper) {
        var level = helper.getLevel();
        var state = ParcelDeliveryState.get(level.getServer());
        var sender = player(helper, "LowHealthSender");
        var recipient = player(helper, "DecliningTarget");
        sender.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 3, 1))));
        sender.setYRot(0);
        recipient.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 3, 1))));
        var origin = recipient.position();
        trackPlayers(helper, sender, recipient);

        sender.setHealth(1.75f);
        ParcelSlapController.offer(state, recipient, sender);
        var offer = state.slaps.offers.get(recipient.getUUID());
        ParcelSlapController.choose(recipient, new ParcelSlapNetwork.Choice(offer.id(), false));
        ParcelSlapController.choose(recipient, new ParcelSlapNetwork.Choice(offer.id(), true));
        helper.assertTrue(!ParcelDeliveryController.locksMovement(sender) && recipient.position().equals(origin)
            && sender.getHealth() == 1.75f && !state.returns.containsKey(recipient.getUUID()),
            "Declining (including a replay of that offer) must not teleport, lock, or change health");
        ParcelSlapController.offer(state, recipient, sender);
        ParcelSlapController.choose(recipient, new ParcelSlapNetwork.Choice(state.slaps.offers.get(recipient.getUUID()).id(), true));
        helper.runAfterDelay(ParcelSlapTiming.IMPACT + 2, () -> {
            helper.assertTrue(sender.isAlive() && sender.getHealth() == 1, "Slaps must leave at least half a heart");
            ParcelSlapController.logout(sender);
            try {
                helper.assertTrue(recipient.position().equals(origin) && !ParcelDeliveryController.locksMovement(sender)
                    && !state.returns.containsKey(recipient.getUUID()), "A sender disconnect must immediately return the recipient");
                helper.succeed();
            } finally {
                untrackPlayers(helper, sender, recipient);
            }
        });
    }

    private static void trackPlayers(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) {
            online(helper).put(player.getUUID(), player);
            playerList(helper).add(player);
            helper.getLevel().players().add(player);
        }
    }

    private static void untrackPlayers(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) {
            online(helper).remove(player.getUUID());
            playerList(helper).remove(player);
            player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }
    }

    @GameTest(template = "empty")
    public static void fullMobCargoFallsBackToOneOverheadPosition(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        target.setPos(target.position().add(0, 10, 0));
        var overhead = BlockPos.containing(target.getX(), target.getBoundingBox().maxY + 20, target.getZ());
        var spawn = Vec3.atBottomCenterOf(overhead);
        var box = packageOf(pigEgg("Overhead parcel pig", 64));
        helper.assertTrue(!ParcelContentsDelivery.overloaded(box), "Exactly 64 mobs must be allowed");
        var level = helper.getLevel();
        var previous = level.getBlockState(overhead);
        level.setBlockAndUpdate(overhead, Blocks.STONE.defaultBlockState());
        try {
            helper.assertTrue(ParcelContentsDelivery.deliver(target, box).isEmpty(),
                "The whole batch must deliver even when neither the ground nor the overhead site is clear");
            var pigs = level.getEntities(EntityType.PIG, new net.minecraft.world.phys.AABB(overhead).inflate(1),
                entity -> entity.getName().getString().equals("Overhead parcel pig"));
            helper.assertTrue(pigs.size() == 64 && pigs.stream().allMatch(pig -> pig.position().equals(spawn)),
                "All 64 pigs must be added in the same tick at the exact same overhead site");
            pigs.forEach(net.minecraft.world.entity.Entity::discard);
            helper.succeed();
        } finally {
            level.setBlockAndUpdate(overhead, previous);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 70)
    public static void overloadedParcelCollapsesAtLaunchWithoutDeliveringOrRefunding(GameTestHelper helper) {
        List<String> messages = new ArrayList<>();
        var sender = player(helper, "ParcelOverload", parcelChatRecorder(messages::add));
        var players = online(helper);
        var livePlayers = playerList(helper);
        players.put(sender.getUUID(), sender);
        livePlayers.add(sender);
        helper.getLevel().players().add(sender);
        var origin = sender.position();
        var box = packageOf(pigEgg("Overweight cargo", 64), new ItemStack(Items.COW_SPAWN_EGG),
            new ItemStack(Items.DIAMOND));
        PackageItem.addAddress(box, "@ParcelOverload");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        box.getItem().releaseUsing(box, sender.level(), sender, box.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        helper.assertTrue(box.isEmpty() && ParcelDeliveryController.active(sender) && messages.isEmpty(),
            "An overloaded throw must consume the parcel and wind up before reporting the collapse");
        helper.runAfterDelay(ParcelThrowRules.WINDUP + 1, () -> {
            try {
                helper.assertTrue(!ParcelDeliveryController.active(sender) && sender.position().distanceTo(origin) < 1.0e-6,
                    "Collapse at launch must stop the cinematic and return the sender");
                helper.assertTrue(messages.equals(List.of("message.dimensionworks_transfer.parcel_overloaded")),
                    "Only the overweight message must be sent");
                helper.assertTrue(sender.getInventory().isEmpty(), "None of the cargo may be delivered or returned");
                helper.succeed();
            } finally {
                players.remove(sender.getUUID());
                livePlayers.remove(sender);
                helper.getLevel().players().remove(sender);
                sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }

    @GameTest(template = "empty")
    public static void packedMobEggRestoresTheCapturedEntitySnapshot(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        prepareLandingPads(helper, target);
        var original = EntityType.PIG.create(helper.getLevel());
        helper.assertTrue(original != null, "Pig fixture must be constructible");
        original.getPersistentData().putInt("parcel_snapshot", 42);
        var snapshot = new net.minecraft.nbt.CompoundTag();
        original.saveWithoutId(snapshot);
        snapshot.putString("id", "minecraft:pig");
        var packedEgg = new ItemStack(CMPItems.PACKED_MOB_SPAWN_EGG.get());
        packedEgg.set(net.minecraft.core.component.DataComponents.ENTITY_DATA, CustomData.of(snapshot));
        original.discard();

        helper.assertTrue(ParcelContentsDelivery.deliver(target, packageOf(packedEgg)).isEmpty(),
            "A CMP snapshot egg must restore successfully");
        var center = target.position();
        var pigs = helper.getLevel().getEntities(EntityType.PIG, target.getBoundingBox().inflate(5, 3, 5),
            entity -> entity.getPersistentData().getInt("parcel_snapshot") == 42);
        helper.assertTrue(pigs.size() == 1 && pigs.getFirst().getUUID().equals(original.getUUID()),
            "CMP snapshot identity and data must survive targeted delivery");
        Vec3 offset = pigs.getFirst().position().subtract(center);
        helper.assertTrue(offset.y == 0 && offset.horizontalDistanceSqr() <= 25,
            "The captured entity must use a nearby foot-level placement");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectedEntityJoinReturnsPackageWithoutPartialDelivery(GameTestHelper helper) {
        var target = player(helper, "ParcelTarget");
        prepareLandingPads(helper, target);
        var box = packageOf(pigEgg("Staged parcel pig", 1), pigEgg("Rejected parcel pig", 1),
            new ItemStack(Items.DIAMOND, 3));
        Consumer<EntityJoinLevelEvent> reject = event -> {
            if (event.getLevel() == helper.getLevel()
                && event.getEntity().getName().getString().equals("Rejected parcel pig")) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, EntityJoinLevelEvent.class, reject);
        try {
            helper.assertTrue(ItemStack.matches(ParcelContentsDelivery.deliver(target, box), box),
                "If NeoForge refuses to add the mob, keep the complete original package");
        } finally {
            NeoForge.EVENT_BUS.unregister(reject);
        }
        helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 0
                && helper.getLevel().getEntities(EntityType.PIG, target.getBoundingBox().inflate(5, 3, 5),
                    entity -> entity.getName().getString().endsWith("parcel pig")).isEmpty(),
            "A rejected spawn must roll back earlier entities and not commit ordinary cargo");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 120)
    public static void targetedThrowConsumesPackageDeliversAndReturnsSender(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var sender = player(helper, "ParcelSender");
        sender.setPos(helper.absolutePos(new BlockPos(1, 2, 1)).getX() + .173,
            helper.absolutePos(new BlockPos(1, 2, 1)).getY(),
            helper.absolutePos(new BlockPos(1, 2, 1)).getZ() + .427);
        var recipient = player(helper, "CrossParcelTarget");
        recipient.teleportTo(server.getLevel(net.minecraft.world.level.Level.NETHER), .5, 150, .5, 0, 0);
        recipient.setNoGravity(true);
        var players = online(helper);
        var livePlayers = playerList(helper);
        players.put(sender.getUUID(), sender);
        players.put(recipient.getUUID(), recipient);
        livePlayers.add(sender);
        livePlayers.add(recipient);
        helper.getLevel().players().add(sender);
        var origin = sender.position();
        var undercharged = packageOf(new ItemStack(Items.DIAMOND, 3));
        PackageItem.addAddress(undercharged, "@CrossParcelTarget");
        var originalBox = undercharged.copy();
        sender.setItemInHand(InteractionHand.MAIN_HAND, undercharged);
        sender.setXRot(15);
        undercharged.getItem().releaseUsing(undercharged, sender.level(), sender,
            undercharged.getUseDuration(sender) - (ParcelThrowRules.FULL - 1));
        var nativeThrows = helper.getLevel().getEntitiesOfClass(PackageEntity.class, sender.getBoundingBox().inflate(4),
            entity -> ItemStack.matches(entity.getBox(), originalBox));
        helper.assertTrue(undercharged.isEmpty() && nativeThrows.size() == 1
                && nativeThrows.getFirst().getDeltaMovement().dot(sender.getLookAngle()) > 0
                && !ParcelDeliveryController.active(sender) && sender.position().equals(origin),
            "A valid @address released one tick below full must throw the original box along the player's aim");
        nativeThrows.getFirst().discard();
        sender.setXRot(0);

        var surcharged = packageOf(new ItemStack(Items.DIAMOND, 2));
        PackageItem.addAddress(surcharged, "@CrossParcelTarget");
        var expectedBoostedBox = surcharged.copy();
        sender.setItemInHand(InteractionHand.MAIN_HAND, surcharged);
        surcharged.getItem().releaseUsing(surcharged, sender.level(), sender,
            surcharged.getUseDuration(sender) - (ParcelThrowRules.OVERCHARGE - 1));
        var boostedThrows = helper.getLevel().getEntitiesOfClass(PackageEntity.class,
            sender.getBoundingBox().inflate(4), entity -> ItemStack.matches(entity.getBox(), expectedBoostedBox));
        helper.assertTrue(surcharged.isEmpty() && boostedThrows.size() == 1
                && Math.abs(boostedThrows.getFirst().getDeltaMovement().length() - 10) < 1.0e-5
                && !ParcelDeliveryController.active(sender),
            "A second-stage release below full charge must keep native physics and reach five times its speed: stack="
                + surcharged + ", entities=" + boostedThrows.size() + ", velocity="
                + (boostedThrows.isEmpty() ? "none" : boostedThrows.getFirst().getDeltaMovement()));
        boostedThrows.getFirst().discard();

        sender.setItemInHand(InteractionHand.MAIN_HAND, packageOf(new ItemStack(Items.DIAMOND, 5)));
        ItemStack held = sender.getItemInHand(InteractionHand.MAIN_HAND);
        PackageItem.addAddress(held, "@CrossParcelTarget");
        sender.setDeltaMovement(0, -1.4, 0);
        sender.fallDistance = 26;
        held.getItem().releaseUsing(held, sender.level(), sender, held.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        helper.assertTrue(sender.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(),
            "The thrown package must be consumed immediately");
        var anchor = sender.position();
        sender.setDeltaMovement(0, -1.4, 0);
        sender.move(MoverType.SELF, sender.getDeltaMovement());
        helper.assertTrue(anchor.y > origin.y && sender.position().equals(anchor)
            && sender.getDeltaMovement().equals(Vec3.ZERO) && sender.fallDistance == 0,
            "A downward velocity and a movement tick must not drag the sender down from the cinematic");
        helper.runAfterDelay(STATIONARY_DELIVERY_DEADLINE, () -> {
            try {
                helper.assertTrue(recipient.getInventory().countItem(Items.DIAMOND) == 5,
                    "The online exact-name recipient must receive the full contents");
                helper.assertTrue(recipient.getEffect(MobEffects.DAMAGE_RESISTANCE) == null
                    && !ParcelDeliveryState.get(server).slaps.offers.containsKey(recipient.getUUID()),
                    "Ordinary cargo must not give Resistance or open a slap offer");
                helper.assertTrue(sender.position().distanceTo(origin) < 1.0e-6,
                    "The thrower must return to the exact saved position");
                helper.succeed();
            } finally {
                players.remove(sender.getUUID());
                players.remove(recipient.getUUID());
                livePlayers.remove(sender);
                livePlayers.remove(recipient);
                helper.getLevel().players().remove(sender);
                sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                recipient.serverLevel().removePlayerImmediately(recipient, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 160)
    public static void parcelChasesAMovingRecipientThroughBlocksUntilContact(GameTestHelper helper) {
        var level = helper.getLevel();
        var sender = player(helper, "ChaseSender");
        var target = player(helper, "ChaseRecipient");
        target.setPos(target.position().add(0, 4, 0));
        target.setYRot(0);
        var players = online(helper);
        var livePlayers = playerList(helper);
        for (var player : List.of(sender, target)) {
            players.put(player.getUUID(), player);
            livePlayers.add(player);
            level.players().add(player);
        }
        var origin = sender.position();
        var center = target.getBoundingBox().getCenter();
        BlockPos obstruction = BlockPos.containing(center.add(-5, 0, 5));
        var oldBlock = level.getBlockState(obstruction);
        level.setBlockAndUpdate(obstruction, Blocks.STONE.defaultBlockState());
        var box = packageOf(new ItemStack(Items.DIAMOND, 2));
        PackageItem.addAddress(box, "@ChaseRecipient");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        box.getItem().releaseUsing(box, sender.level(), sender, box.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        var state = ParcelDeliveryState.get(sender.server);
        boolean[] correctEntry = {false};
        boolean[] passedThroughBlock = {false};
        Vec3[] last = {null};
        for (int tick = ParcelThrowRules.ARRIVAL; tick <= ParcelThrowRules.ARRIVAL + 40; tick++) {
            int frame = tick;
            helper.runAfterDelay(tick, () -> {
                var session = state.sessions.get(sender.getUUID());
                if (session != null && session.approach() != null) {
                    var position = session.approach().position();
                    if (last[0] == null) {
                        var entry = position.subtract(center);
                        correctEntry[0] = entry.x < 0 && entry.z > 0 && Math.abs(entry.x + entry.z) < .0001
                            && Math.abs(entry.length() - 10) < .0001 && Math.abs(entry.y) < .0001;
                    } else {
                        helper.assertTrue(Math.abs(last[0].distanceTo(position) - 1) < .0001,
                            "The parcel must move one block on every missed tick");
                    }
                    last[0] = position;
                    passedThroughBlock[0] |= obstruction.equals(BlockPos.containing(position));
                }
                if (frame >= ParcelThrowRules.ARRIVAL + 6) target.setPos(target.position().add(.85, 0, -.85));
            });
        }
        helper.runAfterDelay(STATIONARY_DELIVERY_DEADLINE + 1, () -> {
            helper.assertTrue(correctEntry[0] && passedThroughBlock[0],
                "The parcel must come from 45 degrees to the right-front and pass through solid blocks");
            helper.assertTrue(ParcelDeliveryController.active(sender) && target.getInventory().isEmpty(),
                "A missed parcel must keep moving and may not deliver when the old timer would have ended");
        });
        helper.runAfterDelay(ParcelThrowRules.ARRIVAL + 97, () -> {
            try {
                helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 2
                        && !ParcelDeliveryController.active(sender) && sender.position().distanceTo(origin) < 1.0e-6,
                    "A parcel must eventually contact the stopped recipient, unpack once, and return its sender");
                helper.succeed();
            } finally {
                level.setBlockAndUpdate(obstruction, oldBlock);
                for (var player : List.of(sender, target)) {
                    players.remove(player.getUUID());
                    livePlayers.remove(player);
                    level.players().remove(player);
                    player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                }
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 280)
    public static void parcelVanishesAfterTenSecondsAndOnlyNotifiesTheSender(GameTestHelper helper) {
        List<String> senderMessages = new ArrayList<>();
        List<String> recipientMessages = new ArrayList<>();
        var level = helper.getLevel();
        var server = level.getServer();
        int[] notifiedAt = {-1};
        var sender = player(helper, "TimeoutSender", parcelChatRecorder(message -> {
            senderMessages.add(message);
            notifiedAt[0] = server.getTickCount();
        }));
        var target = player(helper, "TimeoutTarget", parcelChatRecorder(recipientMessages::add));
        target.setPos(target.position().add(0, 4, 0));
        target.setYRot(0);
        var players = online(helper);
        var livePlayers = playerList(helper);
        for (var player : List.of(sender, target)) {
            players.put(player.getUUID(), player);
            livePlayers.add(player);
            level.players().add(player);
        }
        var origin = sender.position();
        var box = packageOf(new ItemStack(Items.DIAMOND));
        PackageItem.addAddress(box, "@TimeoutTarget");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        int started = server.getTickCount();
        box.getItem().releaseUsing(box, sender.level(), sender, box.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        int deadline = ParcelThrowRules.ARRIVAL + 200;
        for (int tick = ParcelThrowRules.ARRIVAL + 1; tick <= deadline; tick++) {
            helper.runAfterDelay(tick, () -> target.setPos(target.position().add(.73, 0, -.73)));
        }
        helper.runAfterDelay(deadline - 2, () -> {
            helper.assertTrue(ParcelDeliveryController.active(sender) && senderMessages.isEmpty(),
                "The sender must still be waiting just before the deadline, got " + senderMessages);
        });
        helper.runAfterDelay(deadline + 1, () -> {
            try {
                helper.assertTrue(!ParcelDeliveryController.active(sender) && sender.position().distanceTo(origin) < 1.0e-6,
                    "A missed parcel must vanish after 200 pursuit ticks and release its sender");
                helper.assertTrue(senderMessages.equals(List.of("message.dimensionworks_transfer.parcel_timeout"))
                    && recipientMessages.isEmpty(), "Only the sender should receive one timeout message");
                helper.assertTrue(notifiedAt[0] == started + deadline,
                    "The timeout message must be sent on the 200th pursuit tick, got tick " + (notifiedAt[0] - started));
                helper.assertTrue(sender.getInventory().isEmpty() && target.getInventory().isEmpty(),
                    "The timed-out payload must neither unpack nor return");
                helper.succeed();
            } finally {
                for (var player : List.of(sender, target)) {
                    players.remove(player.getUUID());
                    livePlayers.remove(player);
                    level.players().remove(player);
                    player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                }
            }
        });
    }

    private static FixtureConnection parcelChatRecorder(Consumer<String> record) {
        return new FixtureConnection() {
            @Override protected void record(Packet<?> packet) {
                if (packet instanceof ClientboundSystemChatPacket chat
                    && chat.content().getContents() instanceof TranslatableContents message
                    && message.getKey().startsWith("message.dimensionworks_transfer.parcel_")) {
                    record.accept(message.getKey());
                }
            }
        };
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void missingOrUnmatchedAddressesPlayThrowWithoutDelivery(GameTestHelper helper) {
        var players = online(helper);
        var livePlayers = playerList(helper);
        var senders = List.of(player(helper, "ParcelNoAddress"), player(helper, "ParcelPlain"),
            player(helper, "ParcelBadAddress"));
        var names = List.of("", "ParcelPlain", "@ParcelMissing");
        var origins = senders.stream().map(ServerPlayer::position).toList();
        for (int i = 0; i < senders.size(); i++) {
            var sender = senders.get(i);
            players.put(sender.getUUID(), sender);
            livePlayers.add(sender);
            helper.getLevel().players().add(sender);
            var box = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND, 5)));
            PackageItem.addAddress(box, names.get(i));
            sender.setItemInHand(InteractionHand.MAIN_HAND, box);
            int duration = box.getUseDuration(sender);
            box.getItem().releaseUsing(box, sender.level(), sender, duration - 2);
            helper.assertTrue(!box.isEmpty() && !ParcelDeliveryController.active(sender),
                "A brief tap must not consume cargo or launch");
            box.getItem().releaseUsing(box, sender.level(), sender, duration - ParcelThrowRules.OVERCHARGE);
            var session = ParcelDeliveryState.get(sender.server).sessions.get(sender.getUUID());
            helper.assertTrue(box.isEmpty() && session != null && session.target() == null,
                "Every full-charge throw must start the cinematic, but only a matching @name may deliver");
        }
        helper.runAfterDelay(ParcelThrowRules.ARRIVAL + 2, () -> {
            try {
                for (int i = 0; i < senders.size(); i++) {
                    var sender = senders.get(i);
                    helper.assertTrue(!ParcelDeliveryController.active(sender)
                        && sender.getInventory().countItem(Items.DIAMOND) == 0
                        && sender.position().distanceTo(origins.get(i)) < 1.0e-6,
                        "A lost throw must return its sender without delivering the parcel");
                }
                helper.succeed();
            } finally {
                for (var sender : senders) {
                    players.remove(sender.getUUID());
                    livePlayers.remove(sender);
                    helper.getLevel().players().remove(sender);
                    sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                }
            }
        });
    }

    @GameTest(template = "empty", timeoutTicks = 100)
    public static void unsuccessfulDeliveryReturnsCargoAfterReturningSender(GameTestHelper helper) {
        var sender = player(helper, "ParcelRefund");
        var target = player(helper, "ParcelFull");
        var players = online(helper);
        var livePlayers = playerList(helper);
        for (var player : List.of(sender, target)) {
            players.put(player.getUUID(), player);
            livePlayers.add(player);
            helper.getLevel().players().add(player);
        }
        for (int i = 0; i < target.getInventory().items.size(); ++i) {
            target.getInventory().items.set(i, new ItemStack(Items.DIRT, 64));
        }
        var origin = sender.position();
        var box = packageOf(new ItemStack(Items.EMERALD, 3));
        PackageItem.addAddress(box, "@ParcelFull");
        sender.setItemInHand(InteractionHand.MAIN_HAND, box);
        box.getItem().releaseUsing(box, sender.level(), sender, box.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);
        helper.runAfterDelay(STATIONARY_DELIVERY_DEADLINE, () -> {
            try {
                ItemStack returned = sender.getItemInHand(InteractionHand.MAIN_HAND);
                helper.assertTrue(!ParcelDeliveryController.active(sender)
                    && sender.position().distanceTo(origin) < 1.0e-6, "The sender must be returned before the refund");
                helper.assertTrue(PackageItem.isPackage(returned) && PackageItem.getAddress(returned).equals("@ParcelFull")
                    && PackageItem.getContents(returned).getStackInSlot(0).getCount() == 3,
                    "A blocked delivery must return the original parcel with all uncommitted cargo");
                helper.assertTrue(target.getInventory().countItem(Items.EMERALD) == 0,
                    "A failed delivery must not duplicate cargo");
                helper.succeed();
            } finally {
                for (var player : List.of(sender, target)) {
                    players.remove(player.getUUID());
                    livePlayers.remove(player);
                    helper.getLevel().players().remove(player);
                    player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
                }
            }
        });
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
        sender.setItemInHand(InteractionHand.MAIN_HAND, packageOf(new ItemStack(Items.DIAMOND, 5)));
        ItemStack held = sender.getItemInHand(InteractionHand.MAIN_HAND);
        held.getItem().releaseUsing(held, sender.level(), sender,
            held.getUseDuration(sender) - ParcelThrowRules.OVERCHARGE);

        helper.runAfterDelay(5, () -> {
            players.remove(target.getUUID());
            livePlayers.remove(target);
            helper.getLevel().players().remove(target);
            target.serverLevel().removePlayerImmediately(target, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        });
        helper.runAfterDelay(10, () -> {
            try {
                helper.assertTrue(sender.getItemInHand(InteractionHand.MAIN_HAND).isEmpty(),
                    "A recipient disconnect must not restore the consumed package");
                helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 0,
                    "Cargo must not be partially delivered after the recipient disconnects");
                helper.assertTrue(sender.position().distanceTo(origin) < 1.0e-6,
                    "The thrower must return after a failed flight");
                helper.succeed();
            } finally {
                players.remove(sender.getUUID());
                livePlayers.remove(sender);
                helper.getLevel().players().remove(sender);
                sender.serverLevel().removePlayerImmediately(sender, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }
}
