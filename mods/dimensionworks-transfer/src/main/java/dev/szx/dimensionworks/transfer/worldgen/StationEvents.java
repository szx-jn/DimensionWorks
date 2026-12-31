package dev.szx.dimensionworks.transfer.worldgen;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import dev.szx.dimensionworks.rpmlimit.api.IGearHeartProgressService.Fusion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork.StationBeat;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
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
        var progress = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (progress.getBoolean(ARRIVED)) {
            if (!data.firstArrivalClaimed()) data.claimFirstArrival();
            return;
        }
        boolean first = data.claimFirstArrival();
        boolean atStation = first && enter(player, data);
        BlockPos openingOrigin = atStation ? data.belt() : safeOpeningPosition(level, player);
        TransferNetwork.station(player, openingOrigin, StationBeat.ARRIVAL);
        progress.putBoolean(ARRIVED, true);
        player.getPersistentData().put(Player.PERSISTED_NBT_TAG, progress);
    }

    public static void runaway(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD || player instanceof FakePlayer) return;
        var data = RelayWorldData.get(level);
        if (data == null || data.entry() == null) return;
        if (!player.isAlive() || player.isSpectator()) {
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
        if (player.getRespawnPosition() == null && player.level().dimension() == Level.OVERWORLD) {
            if (!data.firstArrivalClaimed() && data.entry().equals(player.serverLevel().getSharedSpawnPos())) {
                enter(player, data);
            } else {
                safeOpeningPosition(player.serverLevel(), player);
            }
        }
        StormEvents.sync(player, data);
    }

    private static boolean enter(ServerPlayer player, RelayWorldData data) {
        var level = player.server.overworld();
        var pos = data.entry();
        if (!level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) return false;
        if (!level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.above())) return false;
        player.teleportTo(level, pos.getX() + .5, pos.getY(), pos.getZ() + .5, 0, 0);
        return true;
    }

    private static BlockPos safeOpeningPosition(ServerLevel level, ServerPlayer player) {
        BlockPos anchor = player.blockPosition();
        for (int radius = 0; radius <= 16; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = anchor.getX() + dx;
                    int z = anchor.getZ() + dz;
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
                    BlockPos candidate = new BlockPos(x, y, z);
                    if (!level.getFluidState(candidate).isEmpty() || !level.getFluidState(candidate.above()).isEmpty()) continue;
                    if (!level.getBlockState(candidate.below()).isFaceSturdy(level, candidate.below(), net.minecraft.core.Direction.UP)) continue;
                    if (!level.isEmptyBlock(candidate) || !level.isEmptyBlock(candidate.above())) continue;
                    player.teleportTo(level, x + .5, y, z + .5, player.getYRot(), player.getXRot());
                    return candidate;
                }
            }
        }
        return player.blockPosition();
    }
}
