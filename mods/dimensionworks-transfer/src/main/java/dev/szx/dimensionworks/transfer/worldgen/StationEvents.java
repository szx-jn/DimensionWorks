package dev.szx.dimensionworks.transfer.worldgen;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import dev.szx.dimensionworks.rpmlimit.api.IGearHeartProgressService.Fusion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork.StationBeat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID)
public final class StationEvents {
    private static final String ARRIVED = "dw_station_arrived";

    private StationEvents() {}

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void newWorld(LevelEvent.CreateSpawnPosition event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && !level.isDebug()) {
            RelayWorldData.plan(level);
        }
    }

    // 原版选址和区块装饰都完成后最后落站，不与地形特征争抢生成顺序。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void ready(ServerStartedEvent event) {
        var level = event.getServer().overworld();
        var data = RelayWorldData.get(level);
        if (data != null) data.buildIfPending(level);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void arrive(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        var level = player.server.overworld();
        var data = RelayWorldData.get(level);
        if (data == null) return;
        StormEvents.sync(player, data);
        TransferNetwork.station(player, data.belt(), StationBeat.ARRIVAL);
        var progress = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (progress.getBoolean(ARRIVED)) return;
        enter(player, data);
        progress.putBoolean(ARRIVED, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, progress);
    }

    public static void runaway(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD || player instanceof FakePlayer) return;
        var data = RelayWorldData.get(level);
        if (data == null || data.entry() == null) return;
        // 不以可被拆走的机器为进度凭据，后来的玩家也能在原站址融合。
        if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(data.entry().getBottomCenter()) > 4) {
            TransferNetwork.station(player, data.belt(), StationBeat.FAILED);
            return;
        }
        var result = GearHeartProgressServices.fuse(player);
        if (result == Fusion.UNAVAILABLE) {
            TransferNetwork.station(player, data.belt(), StationBeat.FAILED);
            player.displayClientMessage(net.minecraft.network.chat.Component.literal("融合失败，请检查齿轮之心专属槽后重新入站。"), true);
            return;
        }
        boolean first = result == Fusion.EQUIPPED && data.firstFusion(data.belt(), System.currentTimeMillis());
        if (first) StormEvents.broadcast(level, data);
        TransferNetwork.station(player, data.belt(), first ? StationBeat.FIRST_STORM : StationBeat.FLIGHT);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.isEndConquered()) return;
        var data = RelayWorldData.get(player.server.overworld());
        if (data == null) return;
        if (player.getRespawnPosition() == null && player.level().dimension() == Level.OVERWORLD
            && data.entry().equals(player.serverLevel().getSharedSpawnPos())) enter(player, data);
        StormEvents.sync(player, data);
    }

    private static void enter(ServerPlayer player, RelayWorldData data) {
        var level = player.server.overworld();
        var pos = data.entry();
        if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) return;
        if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return;
        player.teleportTo(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
    }
}
