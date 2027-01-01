package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.worldgen.StormCycle;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class StormSky {
    private static long start, end;
    private static BlockPos center = BlockPos.ZERO;
    private static final Vec3 SKY = new Vec3(.09, .11, .11);
    private static final Vec3 CLOUD = new Vec3(.15, .19, .17);
    private static final Vec3 HAZE = new Vec3(.24, .24, .20);
    static final int OPENING_LIGHTNING_COUNT = 50;
    private static final double OPENING_LIGHTNING_RADIUS = 12;

    private StormSky() {}

    public static boolean replacesClouds() {
        var mc = Minecraft.getInstance();
        return mc.screen instanceof StationOpening || strength(mc.level, 0) > .65;
    }

    static void update(BlockPos origin, long delay, long left) {
        center = origin;
        long now = Util.getMillis();
        start = now + delay;
        end = left == 0 ? 0 : now + left;
    }

    static void flash(BlockPos pos) {
        var level = Minecraft.getInstance().level;
        if (strength(level, 0) <= .05) return;
        spawnVisualBolt(level, pos);
    }

    static void openingFlash(BlockPos anchor, int index) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        double angle = index * 2.399963229728653;
        double radius = 12 + OPENING_LIGHTNING_RADIUS * index / (OPENING_LIGHTNING_COUNT - 1.0);
        int x = anchor.getX() + (int) Math.round(Math.cos(angle) * radius);
        int z = anchor.getZ() + (int) Math.round(Math.sin(angle) * radius);
        int y = anchor.getY() + 18 + (index % 9) * 4;
        spawnVisualBolt(level, new BlockPos(x, y, z));
    }

    private static void spawnVisualBolt(ClientLevel level, BlockPos pos) {
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        if (bolt == null) return;
        bolt.setVisualOnly(true);
        bolt.moveTo(Vec3.atBottomCenterOf(pos));
        level.addEntity(bolt);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { end = 0; }

    public static double strength(ClientLevel level, double partial) {
        if (level == null || level.dimension() != Level.OVERWORLD) return 0;
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        double distance = Math.hypot(player.getX() - center.getX(), player.getZ() - center.getZ());
        double prelude = StationOpening.preludeStrength();
        if (end == 0) return prelude;
        long now = Util.getMillis();
        return Math.max(StormCycle.strength(now - start, end - now, distance), prelude);
    }

    public static Vec3 tint(ClientLevel level, Vec3 color, float partial, boolean clouds) {
        double intensity = strength(level, partial);
        if (intensity <= 0) return color;
        double flash = level.getSkyFlashTime() > 0 ? .36 : 1;
        return color.lerp(clouds ? CLOUD : SKY, .84 * intensity * flash);
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.ComputeFogColor event) {
        var level = Minecraft.getInstance().level;
        double intensity = strength(level, event.getPartialTick());
        if (intensity <= 0 || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        double surface = Math.clamp((event.getCamera().getPosition().y - level.getSeaLevel() + 14) / 14, 0, 1);
        var color = new Vec3(event.getRed(), event.getGreen(), event.getBlue()).lerp(HAZE, .68 * intensity * surface);
        event.setRed((float) color.x);
        event.setGreen((float) color.y);
        event.setBlue((float) color.z);
    }
}
