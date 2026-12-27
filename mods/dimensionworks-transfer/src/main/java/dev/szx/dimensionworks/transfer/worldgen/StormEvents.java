package dev.szx.dimensionworks.transfer.worldgen;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID)
public final class StormEvents {
    private StormEvents() {}

    static void sync(ServerPlayer player, RelayWorldData data) {
        long now = System.currentTimeMillis();
        boolean visible = player.level().dimension() == Level.OVERWORLD && data.stormEnd() > now;
        TransferNetwork.storm(player, data.center(), visible ? data.stormStart() - now : 0,
            visible ? data.stormEnd() - now : 0);
    }

    static void broadcast(ServerLevel level, RelayWorldData data) {
        for (var player : level.players()) sync(player, data);
    }

    public static boolean rainingAt(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return false;
        var data = RelayWorldData.get(level);
        long now = System.currentTimeMillis();
        return data != null && data.active(now) && StormCycle.strength(now - data.stormStart(), data.stormEnd() - now,
            Math.hypot(pos.getX() - data.center().getX(), pos.getZ() - data.center().getZ())) > .2;
    }

    @SubscribeEvent
    public static void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var data = RelayWorldData.get(player.server.overworld());
        if (data != null) sync(player, data);
    }

    @SubscribeEvent
    public static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        var data = RelayWorldData.get(level);
        if (data == null || data.entry() == null) return;
        boolean enabled = level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE);
        long now = System.currentTimeMillis();
        if (data.stormEnd() != 0 && (now >= data.stormEnd() || !enabled && !data.opening())) {
            data.stop();
            broadcast(level, data);
        }
        if (data.due(now)) {
            data.advance(now);
            if (enabled && !data.active(now) && !level.players().isEmpty()) {
                var target = level.players().get(level.random.nextInt(level.players().size()));
                BlockPos center = target.blockPosition().offset(level.random.nextInt(129) - 64, 0, level.random.nextInt(129) - 64);
                start(level, data, center, now);
            }
        }
        if (data.active(now) && !level.players().isEmpty() && level.getGameTime() % 48 == 0) flash(level, data.center());
    }

    private static void start(ServerLevel level, RelayWorldData data, BlockPos center, long now) {
        int seconds = level.random.nextIntBetweenInclusive(StormCycle.MIN_SECONDS, StormCycle.MAX_SECONDS);
        data.start(center, now, seconds * 1000);
        broadcast(level, data);
    }

    private static void flash(ServerLevel level, BlockPos center) {
        double angle = level.random.nextDouble() * Math.PI * 2;
        int radius = 22 + level.random.nextInt(36);
        int x = center.getX() + (int) (radius * Math.cos(angle));
        int z = center.getZ() + (int) (radius * Math.sin(angle));
        if (!level.hasChunk(x >> 4, z >> 4)) return;
        var pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);
        for (var player : level.players()) {
            if (Math.hypot(player.getX() - center.getX(), player.getZ() - center.getZ()) < StormCycle.RADIUS) {
                TransferNetwork.flash(player, pos);
            }
        }
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dw").then(Commands.literal("storm").requires(s -> s.hasPermission(2))
            .then(Commands.literal("status").executes(ctx -> control(ctx.getSource(), "status")))
            .then(Commands.literal("start").executes(ctx -> control(ctx.getSource(), "start")))
            .then(Commands.literal("stop").executes(ctx -> control(ctx.getSource(), "stop")))));
    }

    private static int control(CommandSourceStack source, String action) {
        var level = source.getServer().overworld();
        var data = RelayWorldData.get(level);
        if (data == null || data.entry() == null) {
            source.sendFailure(Component.literal("本世界没有零号中继站。"));
            return 0;
        }
        if (action.equals("start") && !level.getGameRules().getBoolean(GameRules.RULE_WEATHER_CYCLE)) {
            source.sendFailure(Component.literal("天气循环已关闭。"));
            return 0;
        }
        long now = System.currentTimeMillis();
        if (action.equals("start") && data.stormEnd() == 0) start(level, data, BlockPos.containing(source.getPosition()), now);
        if (action.equals("stop") && data.stormEnd() != 0) {
            data.stop();
            broadcast(level, data);
        }
        source.sendSuccess(() -> Component.literal(data.active(now)
            ? "裂隙风暴中心：" + data.center().toShortString() + "，剩余 " + (data.stormEnd() - now + 999) / 1000 + " 秒"
            : data.stormStart() > now ? "开场风暴正在形成" : "当前没有裂隙风暴"), false);
        return 1;
    }
}
