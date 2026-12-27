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
    private static final Vec3 SKY = new Vec3(.13, .06, .22);
    private static final Vec3 CLOUD = new Vec3(.25, .13, .37);
    private static final Vec3 HAZE = new Vec3(.27, .14, .36);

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
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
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
