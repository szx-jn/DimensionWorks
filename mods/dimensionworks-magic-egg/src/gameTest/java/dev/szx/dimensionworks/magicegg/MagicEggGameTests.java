package dev.szx.dimensionworks.magicegg;

import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

@GameTestHolder(DimensionWorksMagicEgg.MOD_ID)
@PrefixGameTestTemplate(false)
@SuppressWarnings("removal")
public final class MagicEggGameTests {
    @GameTest(template = "empty")
    public static void effectsApplyOnlyAfterAnimationReleaseAndRespectRequestedLevels(GameTestHelper helper) throws Exception {
        var player = helper.makeMockServerPlayerInLevel();
        NetworkRegistry.configureMockConnection(player.connection.getConnection());
        var countdown = new CompoundTag();
        MagicEggSelection.open(player, countdown);
        var field = MagicEggSelection.class.getDeclaredField("SESSIONS");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var sessions = (Map<UUID, SelectionSession>) field.get(null);
        try {
            var session = sessions.get(player.getUUID());
            helper.assertTrue(session != null, "食用应创建服务端会话");
            var choices = List.of(
                    new SelectionSession.Choice("minecraft:speed", 255),
                    new SelectionSession.Choice("minecraft:poison", 1));
            MagicEggSelection.prepare(player, UUID.randomUUID(), choices);
            helper.assertTrue(!countdown.getBoolean("dw_magic_century_egg_pending"), "无效 token 不能启动倒计时");
            helper.assertTrue(!player.hasEffect(MobEffects.MOVEMENT_SPEED), "准备阶段不能提前给予效果");

            MagicEggSelection.prepare(player, session.token(), choices);
            helper.assertTrue(!countdown.getBoolean("dw_magic_century_egg_pending"), "注入动画前不能启动倒计时");
            helper.assertTrue(!player.hasEffect(MobEffects.MOVEMENT_SPEED), "注入动画前不能提前给予效果");

            MagicEggSelection.complete(player, session.token());
            helper.assertTrue(MagicEggSelection.DURATION_TICKS == 36000, "效果与死亡倒计时应为30分钟");
            var speed = player.getEffect(MobEffects.MOVEMENT_SPEED);
            var poison = player.getEffect(MobEffects.POISON);
            helper.assertTrue(speed != null && speed.getAmplifier() == 254 && speed.getDuration() == MagicEggSelection.DURATION_TICKS,
                    "255级应映射为 amplifier 254，持续30分钟");
            helper.assertTrue(poison != null && poison.getAmplifier() == 0 && poison.getDuration() == MagicEggSelection.DURATION_TICKS,
                    "1级应映射为 amplifier 0，持续30分钟");
            helper.assertTrue(countdown.getBoolean("dw_magic_century_egg_pending"), "释放动画后必须启动死亡倒计时");
            helper.assertTrue(countdown.getLong("dw_magic_century_egg_deadline") == player.tickCount + MagicEggSelection.DURATION_TICKS,
                    "倒计时必须沿用玩家 tickCount");
            helper.assertTrue(SelectionHistory.readChoices(player.getPersistentData()).equals(choices),
                    "必须保存每个效果的实际等级");

            MagicEggSelection.complete(player, session.token());
            helper.assertTrue(player.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier() == 254,
                    "会话释放不能被重放");
        } finally {
            sessions.remove(player.getUUID());
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void effectPayloadRejectsOversizedCollectionBeforeAllocating(GameTestHelper helper) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
        try {
            buffer.writeUUID(UUID.randomUUID());
            buffer.writeVarInt(4097);
            boolean rejected = false;
            try {
                MagicEggNetwork.Prepare.CODEC.decode(buffer);
            } catch (DecoderException expected) {
                rejected = true;
            }
            helper.assertTrue(rejected, "超出注册表规模的集合必须在读取内容前拒绝");
        } finally {
            buffer.release();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void administratorRecoveryClearsCountdownAndOpenSelection(GameTestHelper helper) throws Exception {
        var player = helper.makeMockServerPlayerInLevel();
        var countdown = new CompoundTag();
        countdown.putBoolean("dw_magic_century_egg_pending", true);
        countdown.putLong("dw_magic_century_egg_deadline", 12345);
        var field = MagicEggSelection.class.getDeclaredField("SESSIONS");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var sessions = (Map<UUID, SelectionSession>) field.get(null);
        sessions.put(player.getUUID(), new SelectionSession(List.of(), List.of(), false, countdown));
        try {
            helper.assertTrue(sessions.containsKey(player.getUUID()), "测试前应存在未完成的选择会话");
            MagicEggSelection.clearCountdown(player, countdown);
            helper.assertTrue(!countdown.getBoolean("dw_magic_century_egg_pending"), "必须清除立即处决标记");
            helper.assertTrue(countdown.getLong("dw_magic_century_egg_deadline") == 0, "必须清空死亡截止时间");
            helper.assertTrue(!sessions.containsKey(player.getUUID()), "必须取消该玩家未完成的选择会话");
        } finally {
            sessions.remove(player.getUUID());
            player.discard();
        }
        helper.succeed();
    }
}
