package dev.szx.dimensionworks.magicegg;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid = DimensionWorksMagicEgg.MOD_ID)
public final class MagicEggSelection {
    public static final int DURATION_TICKS = 20 * 60 * 30;
    private static final String PENDING = "dw_magic_century_egg_pending";
    private static final String DEADLINE = "dw_magic_century_egg_deadline";
    private static final Map<UUID, SelectionSession> SESSIONS = new HashMap<>();

    private MagicEggSelection() {}

    /** KubeJS 食用事件调用；物品与制作链仍由 KubeJS 注册。必须在服务端线程调用。 */
    public static void open(ServerPlayer player, CompoundTag countdownData) {
        if (!player.isAlive() || countdownData.getBoolean(PENDING)) return;
        player.closeContainer();
        List<String> catalogue = BuiltInRegistries.MOB_EFFECT.stream()
                .sorted(Comparator.comparingInt(effect -> categoryOrder(effect.getCategory())))
                .map(effect -> BuiltInRegistries.MOB_EFFECT.getKey(effect).toString()).toList();
        SelectionSession session = new SelectionSession(catalogue,
                SelectionHistory.readChoices(player.getPersistentData()),
                SelectionHistory.exists(player.getPersistentData()), countdownData);
        SESSIONS.put(player.getUUID(), session);
        MagicEggNetwork.open(player, session);
    }

    private static int categoryOrder(MobEffectCategory category) {
        return category == MobEffectCategory.BENEFICIAL ? 0 : category == MobEffectCategory.NEUTRAL ? 1 : 2;
    }

    /** 收到客户端等级清单后只进行授权与校验；此时还不应用效果。 */
    public static void prepare(ServerPlayer player, UUID token, List<SelectionSession.Choice> requested) {
        SelectionSession session = SESSIONS.get(player.getUUID());
        if (session == null || !player.isAlive() || session.countdownData().getBoolean(PENDING)) return;
        List<SelectionSession.Choice> accepted = session.prepare(token, requested);
        if (accepted != null) MagicEggNetwork.prepared(player, token, accepted);
    }

    /** 客户端完成注入及爆裂动画后调用，效果与三十分钟死亡倒计时在此刻一起生效。 */
    public static void complete(ServerPlayer player, UUID token) {
        SelectionSession session = SESSIONS.get(player.getUUID());
        if (session == null || !player.isAlive() || session.countdownData().getBoolean(PENDING)) return;
        List<SelectionSession.Choice> choices = session.complete(token);
        if (choices == null) return;

        SESSIONS.remove(player.getUUID());
        SelectionHistory.saveChoices(player.getPersistentData(), choices);
        session.countdownData().putBoolean(PENDING, true);
        session.countdownData().putLong(DEADLINE, player.tickCount + DURATION_TICKS);

        for (SelectionSession.Choice choice : choices) {
            var holder = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceLocation.parse(choice.id())).orElseThrow();
            MobEffect effect = holder.value();
            int amplifier = choice.level() - 1;
            if (effect.isInstantenous()) {
                effect.applyInstantenousEffect(player, player, player, amplifier, 1.0);
            } else {
                player.addEffect(new MobEffectInstance(holder, DURATION_TICKS, amplifier, false, true));
            }
            if (!player.isAlive()) return;
        }
    }

    public static void cancel(ServerPlayer player, UUID token) {
        SelectionSession session = SESSIONS.get(player.getUUID());
        if (session != null && session.token().equals(token)) SESSIONS.remove(player.getUUID());
    }

    /** Clears the KubeJS-owned death countdown and any open selection for an administrator recovery command. */
    public static void clearCountdown(ServerPlayer player, CompoundTag countdownData) {
        SESSIONS.remove(player.getUUID());
        countdownData.putBoolean(PENDING, false);
        countdownData.putLong(DEADLINE, 0);
    }

    @SubscribeEvent
    public static void clonePlayer(PlayerEvent.Clone event) {
        SESSIONS.remove(event.getEntity().getUUID());
        SelectionHistory.copy(event.getOriginal().getPersistentData(), event.getEntity().getPersistentData());
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        SESSIONS.clear();
    }
}
