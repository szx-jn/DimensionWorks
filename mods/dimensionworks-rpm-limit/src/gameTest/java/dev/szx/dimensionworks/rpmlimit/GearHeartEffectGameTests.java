package dev.szx.dimensionworks.rpmlimit;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundRespawnPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.api.CuriosApi;

@GameTestHolder(DimensionWorksRpmLimit.MOD_ID)
@PrefixGameTestTemplate(false)
public class GearHeartEffectGameTests {
    static class RecordingConnection extends Connection {
        final ArrayList<Packet<?>> packets = new ArrayList<>();
        RecordingConnection() {
            super(PacketFlow.SERVERBOUND);
            new io.netty.channel.embedded.EmbeddedChannel(this);
            net.neoforged.neoforge.network.registration.NetworkRegistry.configureMockConnection(this);
        }
        @Override public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
            packets.add(packet);
        }
    }

    static ServerPlayer equipped(GameTestHelper helper, RecordingConnection connection) {
        var player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(),
            new GameProfile(UUID.randomUUID(), "HeartTest"),
            net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(helper.getLevel().getServer(), connection, player,
            new net.minecraft.server.network.CommonListenerCookie(player.getGameProfile(), 0,
                net.minecraft.server.level.ClientInformation.createDefault(), false,
                net.neoforged.neoforge.network.connection.ConnectionType.NEOFORGE));
        RpmLimitManager.init(player);
        helper.assertTrue(GearHeartEffects.ensureGearHeartSlots(player),
            "A new player must receive the Gear Heart in its dedicated Curios slot");
        GearHeartEffects.tickPlayer(player);
        return player;
    }

    static void close(ServerPlayer player) {
        GearHeartEffects.clearPlayer(player);
        player.serverLevel().removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        ((io.netty.channel.embedded.EmbeddedChannel) player.connection.getConnection().channel()).finishAndReleaseAll();
    }

    private static ItemStack heart(ServerPlayer player) {
        return CuriosApi.getCuriosInventory(player).orElseThrow()
            .findCurios(GearHeartState.SLOT_ID).get(0).stack();
    }

    @GameTest(template="empty")
    public static void newPlayersReceiveNormalUncursedGearHeart(GameTestHelper helper) {
        var player = equipped(helper, new RecordingConnection());
        try {
            ItemStack stack = heart(player);
            helper.assertTrue(GearHeartState.isNormalGearHeart(stack),
                "The starting item must use the normal Gear Heart item");
            helper.assertTrue(!stack.has(DataComponents.CUSTOM_MODEL_DATA),
                "The starting item must not select the damaged texture");
            helper.assertTrue(!stack.has(DataComponents.CUSTOM_DATA),
                "The starting item must not carry legacy curse state");
            helper.assertTrue(!GearHeartEffects.hasQuota(player.getUUID()),
                "The Gear Heart must not register any industrial quota");
            helper.assertTrue(RpmLimitManager.getEffectiveLimit(player.getUUID()) == 10240,
                "A new player must not inherit the old 32 RPM curse cap");
            helper.assertTrue(GearHeartEffects.outgoingDamageMultiplier(player) == 1.0F,
                "The Gear Heart must not penalize or multiply outgoing damage");
            helper.assertTrue(player.getEffect(MobEffects.DIG_SPEED).getAmplifier() == 1
                && player.hasEffect(MobEffects.NIGHT_VISION),
                "The original positive baseline effects must remain");
            var reach = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
            helper.assertTrue(Math.abs(reach.getValue() - reach.getBaseValue() - 2.0D) < 0.00001D,
                "The original +2 interaction reach bonus must remain");
            helper.succeed();
        } finally {
            close(player);
        }
    }

    @GameTest(template="empty")
    public static void legacyDamagedHeartIsMigratedWithoutLosingUnrelatedData(GameTestHelper helper) {
        var player = equipped(helper, new RecordingConnection());
        try {
            ItemStack legacy = GearHeartState.createUnrepairedCursedHeart();
            legacy.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(1));
            legacy.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("自定义心脏"));
            CustomData.update(DataComponents.CUSTOM_DATA, legacy, tag -> {
                tag.putInt(GearHeartState.REPAIRED_MASK_KEY, 3);
                tag.putString("dw_test_marker", "preserved");
            });
            CuriosApi.getCuriosInventory(player).orElseThrow()
                .setEquippedCurio(GearHeartState.SLOT_ID, 0, legacy);

            helper.assertTrue(GearHeartEffects.ensureGearHeartSlots(player),
                "Legacy equipped hearts must be migrated on login");
            ItemStack normalized = heart(player);
            helper.assertTrue(GearHeartState.isNormalGearHeart(normalized)
                && !normalized.has(DataComponents.CUSTOM_MODEL_DATA),
                "Legacy hearts must use the normal texture");
            CompoundTag tag = normalized.get(DataComponents.CUSTOM_DATA).copyTag();
            helper.assertTrue(!tag.contains(GearHeartState.REPAIRED_MASK_KEY)
                && tag.getString("dw_test_marker").equals("preserved"),
                "Migration must remove curse state while preserving unrelated custom data");
            helper.assertTrue(normalized.get(DataComponents.CUSTOM_NAME).getString().equals("自定义心脏"),
                "Migration must preserve a player's custom name");
            helper.succeed();
        } finally {
            close(player);
        }
    }

    @GameTest(template="empty")
    public static void explicitRpmOverrideAndDimensionEffectSyncRemainSupported(GameTestHelper helper) {
        var connection = new RecordingConnection();
        var player = equipped(helper, connection);
        try {
            RpmLimitManager.setLimit(player, 128);
            GearHeartEffects.tickPlayer(player);
            helper.assertTrue(RpmLimitManager.getEffectiveLimit(player.getUUID()) == 128,
                "An explicit operator RPM override must remain respected");

            var haste = player.getEffect(MobEffects.DIG_SPEED);
            var night = player.getEffect(MobEffects.NIGHT_VISION);
            connection.packets.clear();
            var destination = helper.getLevel().getServer().getLevel(Level.NETHER);
            player.teleportTo(destination, 0.5, 80, 0.5, 0, 0);
            helper.assertTrue(player.serverLevel() == destination,
                "The player's dimension transfer must succeed");
            int respawn = -1, effects = 0, attributes = 0;
            for (int i = 0; i < connection.packets.size(); i++) {
                var packet = connection.packets.get(i);
                if (packet instanceof ClientboundRespawnPacket) respawn = i;
                if (packet instanceof ClientboundUpdateMobEffectPacket && respawn >= 0 && i > respawn) effects++;
                if (packet instanceof ClientboundUpdateAttributesPacket && respawn >= 0 && i > respawn) attributes++;
            }
            helper.assertTrue(effects >= 2 && attributes >= 1,
                "Heart effects and reach attributes must be resent after dimension transfer");
            helper.assertTrue(player.getEffect(MobEffects.DIG_SPEED) == haste
                && player.getEffect(MobEffects.NIGHT_VISION) == night,
                "Dimension transfer must preserve the positive heart effects");
            helper.succeed();
        } finally {
            close(player);
        }
    }
}
