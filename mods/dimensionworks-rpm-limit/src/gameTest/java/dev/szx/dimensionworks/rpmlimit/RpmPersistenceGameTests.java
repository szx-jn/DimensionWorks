package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DimensionWorksRpmLimit.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RpmPersistenceGameTests {
    private static CompoundTag repairedOfflinePlayer() {
        return offlinePlayerWithHeart("kubejs:gear_heart_enchanted", GearHeartState.ALL_RECONSTRUCTIONS);
    }
    private static CompoundTag offlinePlayerWithHeart(String itemId, int repairedMask) {
        CompoundTag heart = new CompoundTag(); heart.putString("id", itemId);
        heart.putInt("count", 1);
        CompoundTag tag = new CompoundTag(); tag.putInt(GearHeartState.REPAIRED_MASK_KEY, repairedMask);
        CompoundTag components = new CompoundTag(); components.put("minecraft:custom_data", tag);
        heart.put("components", components);
        ListTag items = new ListTag(); items.add(heart);
        CompoundTag stacks = new CompoundTag(); stacks.put("Items", items);
        CompoundTag handler = new CompoundTag(); handler.put("Stacks", stacks);
        CompoundTag slot = new CompoundTag(); slot.putString("Identifier", "gear_heart"); slot.put("StacksHandler", handler);
        ListTag slots = new ListTag(); slots.add(slot);
        CompoundTag inventory = new CompoundTag(); inventory.put("Curios", slots);
        CompoundTag caps = new CompoundTag(); caps.put("curios:inventory", inventory);
        CompoundTag player = new CompoundTag(); player.put(net.neoforged.neoforge.attachment.AttachmentHolder.ATTACHMENTS_NBT_KEY, caps);
        CompoundTag data = new CompoundTag();
        data.putInt(RpmPlayerState.LIMIT, 256 + Integer.bitCount(repairedMask) * 512);
        data.putBoolean(RpmPlayerState.INITIALIZED, true);
        RpmPlayerState.persist(data); player.put("NeoForgeData", data); return player;
    }
    @GameTest(template = "empty")
    public static void reconstructedOfflineOwnerRestoresGlobalDefaultRpm(GameTestHelper helper) {
        RpmPlayerState.Profile profile = RpmPlayerState.fromPlayerNbt(repairedOfflinePlayer());
        helper.assertTrue(profile.base() == RpmLimitConfig.DEFAULT_RPM.get()
                && profile.effective() == RpmLimitConfig.DEFAULT_RPM.get(),
            "A fully reconstructed heart must not raise the configured global RPM default");
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void offlineProfilesIgnoreRetiredGearHeartRpmStages(GameTestHelper helper) {
        for (int stage = 0; stage <= GearHeartState.REPAIR_STAGES; stage++) {
            String item = stage == GearHeartState.REPAIR_STAGES
                ? "kubejs:gear_heart_enchanted" : "kubejs:gear_heart";
            CompoundTag player = offlinePlayerWithHeart(item, (1 << stage) - 1);
            RpmPlayerState.Profile profile = RpmPlayerState.fromPlayerNbt(player);
            helper.assertTrue(profile.base() == RpmLimitConfig.DEFAULT_RPM.get()
                    && profile.effective() == RpmLimitConfig.DEFAULT_RPM.get(),
                "Historical Gear Heart stage RPM must migrate to the configured global default");
        }
        var reopened = RpmPlayerState.fromPlayerNbt(offlinePlayerWithHeart("kubejs:gear_heart", 0b1111011));
        helper.assertTrue(reopened.base() == RpmLimitConfig.DEFAULT_RPM.get()
                && reopened.effective() == RpmLimitConfig.DEFAULT_RPM.get(),
            "Reopening a reconstruction must not add an RPM cap");
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void repairedHeartPreservesExplicitCommandLimit(GameTestHelper helper) {
        CompoundTag player = repairedOfflinePlayer(), data = new CompoundTag();
        data.putInt(RpmPlayerState.LIMIT, 64); data.putBoolean(RpmPlayerState.OVERRIDE, true);
        RpmPlayerState.persist(data); player.put("NeoForgeData", data);
        RpmPlayerState.Profile profile = RpmPlayerState.fromPlayerNbt(player);
        helper.assertTrue(profile.base() == 64 && profile.effective() == 64 && profile.commandOverride(),
            "Repaired heart overwrote an explicit command limit");
        helper.succeed();
    }
    @GameTest(template = "empty")
    public static void rpmAndCommandOverrideSurvivePlayerClone(GameTestHelper helper) {
        CompoundTag oldData = new CompoundTag(), newData = new CompoundTag();
        oldData.putInt(RpmPlayerState.LIMIT, 10240); oldData.putBoolean(RpmPlayerState.INITIALIZED, true);
        oldData.putBoolean(RpmPlayerState.OVERRIDE, true); RpmPlayerState.persist(oldData);
        // NeoForge only guarantees PlayerPersisted data across a player replacement.
        CompoundTag persistedOnly = new CompoundTag();
        persistedOnly.put(Player.PERSISTED_NBT_TAG, oldData.getCompound(Player.PERSISTED_NBT_TAG).copy());
        RpmPlayerState.copy(persistedOnly, newData);
        helper.assertTrue(newData.getInt(RpmPlayerState.LIMIT) == 10240 && newData.getBoolean(RpmPlayerState.OVERRIDE),
            "Clone lost the stored RPM or command override");
        helper.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void unownedRelayInheritsRealParticipantInsteadOfDefault32(GameTestHelper helper) {
        BlockPos a = new BlockPos(2, 1, 2), b = new BlockPos(5, 1, 2);
        var motorBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "creative_motor"));
        var shaftBlock = net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "shaft"));
        helper.setBlock(a, motorBlock.defaultBlockState()); helper.setBlock(b, shaftBlock.defaultBlockState());
        helper.runAfterDelay(20, () -> {
            var motor = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) helper.getBlockEntity(a);
            var shaft = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) helper.getBlockEntity(b);
            motor.getPersistentData().putUUID("dimensionworks_owner", new java.util.UUID(104, motor.getBlockPos().asLong()));
            motor.getPersistentData().putInt("dimensionworks_machine_rpm_limit", 512);
            shaft.setNetwork(motor.network);
            var network = motor.getOrCreateNetwork();
            dev.szx.dimensionworks.rpmlimit.optimizer.KineticNetworkOptimizer.invalidate(network);
            shaft.setSpeed(256);
            helper.assertTrue(shaft.getTheoreticalSpeed() == 256 && shaft.getSpeed() == 256,
                "Unowned relay was irreversibly capped to default RPM");
            helper.assertTrue(RpmLimitManager.clamp(motor, 512) == 512,
                "Unowned relay lowered the whole network to default RPM");
            helper.succeed();
        });
    }
}
