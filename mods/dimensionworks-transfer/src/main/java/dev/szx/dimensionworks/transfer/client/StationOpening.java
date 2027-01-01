package dev.szx.dimensionworks.transfer.client;

import com.google.gson.JsonParseException;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.network.TransferNetwork.StationBeat;
import dev.szx.dimensionworks.transfer.worldgen.StormCycle;
import java.io.IOException;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import static dev.szx.dimensionworks.transfer.client.FusionMotion.ease;
import static dev.szx.dimensionworks.transfer.client.FusionMotion.HIT;

/** 服务端只确认融合和天气，观看进度仅存于本机。 */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class StationOpening extends Screen {
    private static BlockPos belt;
    private static OpeningHistory history;
    private static boolean pending, watched;
    final FusionMotion motion;
    final boolean storm;
    private final CameraType previous;
    private final long started = Util.getMillis();
    private double last = -1;
    private boolean returned;
    private int openingLightning;

    private StationOpening(Minecraft mc, boolean storm) {
        super(Component.literal("末班货件"));
        this.storm = storm;
        motion = new FusionMotion(mc.player.position(), belt.getCenter());
        previous = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    static void signal(BlockPos pos, StationBeat beat) {
        if (beat == StationBeat.ARRIVAL) {
            belt = pos;
            pending = true;
            return;
        }
        var mc = Minecraft.getInstance();
        if (!pos.equals(belt) || watched || !(mc.screen instanceof Shutter) || mc.player == null) return;
        if (beat == StationBeat.FAILED || mc.level.dimension() != Level.OVERWORLD) {
            mc.setScreen(null);
            pending = true;
            return;
        }
        mc.setScreen(new StationOpening(mc, beat == StationBeat.FIRST_STORM));
    }

    private static void prepare(Minecraft mc) {
        pending = false;
        try {
            var server = mc.getSingleplayerServer();
            String key;
            if (server != null) {
                key = OpeningHistory.worldKey(server.getWorldPath(LevelResource.ROOT));
            } else {
                var address = ServerAddress.parseString(mc.getCurrentServer() != null ? mc.getCurrentServer().ip
                    : mc.getConnection().getConnection().getRemoteAddress().toString().replaceFirst("^.*/", ""));
                key = OpeningHistory.serverKey(address.getHost(), address.getPort());
            }
            history = new OpeningHistory(mc.gameDirectory.toPath().resolve("dimensionworks/opening.json"), key);
            watched = history.watched();
        } catch (IOException | JsonParseException | IllegalStateException e) {
            WDTransfer.LOGGER.error("读取本机开场记录失败，本次不覆盖原文件", e);
            history = null;
        }
        if (watched) TransferNetwork.stationReady();
        else {
            mc.setScreen(new Shutter());
            mc.player.playSound(SoundEvents.IRON_DOOR_OPEN, .48f, .52f);
        }
    }

    @SubscribeEvent
    public static void ready(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (pending && mc.player != null && mc.level != null && mc.screen == null && mc.getOverlay() == null
            && !mc.player.isSpectator() && mc.player.isAlive() && mc.level.dimension() == Level.OVERWORLD
            && mc.player.distanceToSqr(belt.north(3).getBottomCenter()) < 1.44 && mc.level.hasChunkAt(belt)) prepare(mc);
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (Minecraft.getInstance().screen instanceof StationOpening scene) scene.restore();
        pending = watched = false;
        belt = null;
        history = null;
    }

    @SubscribeEvent
    public static void shutter(RenderGuiEvent.Pre event) {
        var screen = Minecraft.getInstance().screen;
        if (screen instanceof StationOpening || screen instanceof Shutter) event.setCanceled(true);
    }

    private static final class Shutter extends Screen {
        private final long started = Util.getMillis();
        private boolean sent;

        Shutter() { super(Component.literal("零号中继站")); }
        @Override public boolean isPauseScreen() { return false; }
        @Override public boolean shouldCloseOnEsc() { return false; }
        @Override public void tick() {
            if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.level.dimension() != Level.OVERWORLD) {
                onClose();
                return;
            }
            if (!sent && Util.getMillis() - started >= 3250) {
                sent = true;
                TransferNetwork.stationReady();
            }
        }

        @Override public void render(GuiGraphics g, int x, int y, float partial) {
            drawShutter(g, (Util.getMillis() - started) / 1000.0);
        }
    }

    private static void drawShutter(GuiGraphics g, double t) {
        var mc = Minecraft.getInstance();
        int w = g.guiWidth(), h = g.guiHeight();
        int y = (int) ((h + 12) * (1 - ease(t, .54, 2.45)));
        if (y > 0) {
            for (int i = y; i > 0; i -= 12) {
                g.fillGradient(0, i - 12, w, i - 1, 0xff28332f, 0xff111816);
                g.fill(0, i - 1, w, i, 0xff070b09);
            }
            for (int x = -16; x < w; x += 22) for (int i = 0; i < 6; i++) {
                g.fill(x + i, y - i - 1, x + i + 11, y - i, 0xffaa824a);
            }
            g.fill(0, y, w, y + 1, 0xffd3b77f);
        }
        int a = (int) (255 * ease(t, 0, .35) * (1 - ease(t, 2.7, 3.25)));
        if (a > 4) {
            g.fillGradient(0, h * 2 / 3, w, h, 0x000b100d, (a * 3 / 4) << 24 | 0x0b100d);
            g.drawCenteredString(mc.font, "零号中继站", w / 2, h * 4 / 5, a << 24 | 0xffc4a36c);
            g.drawCenteredString(mc.font, "停运后的第七年。", w / 2, h * 4 / 5 + 14, a << 24 | 0xfffaf2);
        }
    }

    double seconds() { return (Util.getMillis() - started) / 1000.0; }
    @Override public boolean isPauseScreen() { return false; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void removed() { restore(); }

    private void restore() {
        if (!returned) Minecraft.getInstance().options.setCameraType(previous);
        returned = true;
    }

    private void cue(double t, double at, SoundEvent sound, float volume, float pitch) {
        if (last < at && t >= at) minecraft.player.playSound(sound, volume, pitch);
    }

    private double duration() { return storm ? 12.65 : 8; }

    @Override public void tick() {
        if (minecraft.player == null || !minecraft.player.isAlive() || minecraft.level.dimension() != Level.OVERWORLD) {
            onClose();
            return;
        }
        double t = seconds();
        cue(t, 0, SoundEvents.IRON_TRAPDOOR_OPEN, .52f, .55f);
        cue(t, .54, SoundEvents.PISTON_CONTRACT, .62f, .83f);
        cue(t, .83, SoundEvents.PISTON_EXTEND, .58f, 1.36f);
        cue(t, FusionMotion.LEAP, SoundEvents.SLIME_BLOCK_FALL, .72f, 1.62f);
        cue(t, HIT, SoundEvents.WOOD_BREAK, .92f, .68f);
        cue(t, HIT + .06, SoundEvents.AMETHYST_BLOCK_RESONATE, .84f, .86f);
        cue(t, 2.55, SoundEvents.PLAYER_SMALL_FALL, .52f, .67f);
        cue(t, 3.3, SoundEvents.BEACON_ACTIVATE, .49f, 1.34f);
        cue(t, 5.42, SoundEvents.TRIDENT_RIPTIDE_1.value(), .39f, 1.3f);
        if (storm) {
            cue(t, 7.29, SoundEvents.AMETHYST_BLOCK_CHIME, .6f, 1.76f);
            cue(t, 7.83, SoundEvents.RESPAWN_ANCHOR_CHARGE, .63f, .61f);
            int expectedLightning = (int) Math.floor(Math.clamp((t - 1.2) / (duration() - 1.2), 0, 1)
                * StormSky.OPENING_LIGHTNING_COUNT);
            while (openingLightning < expectedLightning) {
                StormSky.openingFlash(belt.south(12), ++openingLightning);
            }
            cue(t, 10.41, SoundEvents.LIGHTNING_BOLT_THUNDER, .67f, .72f);
        } else {
            cue(t, 6.82, SoundEvents.AMETHYST_BLOCK_CHIME, .6f, 1.36f);
        }
        last = t;
        if (t >= duration() - .58) restore();
        if (t < duration()) return;
        watched = true;
        onClose();
        try {
            if (history != null) history.complete();
        } catch (IOException | JsonParseException | IllegalStateException e) {
            WDTransfer.LOGGER.error("保存本机开场记录失败", e);
        }
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        double t = seconds();
        double end = duration();
        int bars = (int) (height * .074 * ease(t, 0, .38) * (1 - ease(t, end - .58, end)));
        g.fill(0, 0, width, bars, 0xff070b09);
        g.fill(0, height - bars, width, height, 0xff070b09);
        double impact = ease(t, HIT - .035, HIT + .02) - ease(t, HIT + .02, HIT + .19);
        if (impact > 0) g.fill(0, bars, width, height - bars, ((int) (66 * impact) << 24) | 0xffcba56d);
        double fade = Math.max(1 - ease(t, 0, .36), ease(t, end - 1.03, end - .63) * (1 - ease(t, end - .42, end)));
        if (storm) fade = Math.max(fade, ease(t, 8.86, 9.01) - ease(t, 9.1, 9.34));
        if (fade > .005) g.fill(0, 0, width, height, ((int) (255 * fade) << 24) | 0x0d1712);
    }

    public static TransitSequence.CameraFrame camera() {
        if (!(Minecraft.getInstance().screen instanceof StationOpening scene) || scene.returned) return null;
        double t = scene.seconds();
        var eye = scene.motion.eye(t);
        var d = scene.motion.target(t).subtract(eye);
        return new TransitSequence.CameraFrame(eye, (float) Math.toDegrees(Math.atan2(-d.x, d.z)),
            (float) -Math.toDegrees(Math.atan2(d.y, d.horizontalDistance())), true);
    }

    public static boolean actor(LivingEntity entity) {
        var mc = Minecraft.getInstance();
        return entity == mc.player && mc.screen instanceof StationOpening scene && !scene.returned;
    }

    static double preludeStrength() {
        if (!(Minecraft.getInstance().screen instanceof StationOpening scene) || !scene.storm) return 0;
        long elapsed = (long) Math.max(0, (scene.seconds() - HIT) * 1000);
        var player = Minecraft.getInstance().player;
        double distance = Math.hypot(player.getX() - scene.motion.belt().x, player.getZ() - scene.motion.belt().z);
        return StormCycle.strength(elapsed, 13000 - elapsed, distance);
    }

    static double cloudEcho(double rise, double peak, double fall) {
        if (!(Minecraft.getInstance().screen instanceof StationOpening scene) || !scene.storm) return 0;
        double t = scene.seconds();
        return ease(t, rise, peak) * (1 - ease(t, peak, fall));
    }

    public static void orient(PoseStack stack) {
        var scene = (StationOpening) Minecraft.getInstance().screen;
        Vec3 d = scene.motion.belt().subtract(scene.motion.feet());
        double t = scene.seconds();
        float fall = (float) ease(t, HIT, 2.56);
        float bounce = (float) (ease(t, 2.56, 2.66) - ease(t, 2.66, 2.84));
        stack.mulPose(Axis.YP.rotationDegrees(180 + (float) Math.toDegrees(Math.atan2(d.x, d.z))));
        stack.translate(0, .24 * fall, .26 * fall);
        stack.mulPose(Axis.XP.rotationDegrees(89 * fall - 5 * bounce));
    }

    public static void pose(PlayerModel<?> model) {
        double t = ((StationOpening) Minecraft.getInstance().screen).seconds();
        float look = (float) (ease(t, .96, 1.68) - ease(t, HIT, 2.19));
        float block = (float) (ease(t, 1.47, 1.95) - ease(t, 2.08, 2.65));
        float kick = (float) (ease(t, HIT, 2.25) - ease(t, 2.25, 2.83));
        float limp = (float) ease(t, HIT, 2.68);
        model.head.setRotation(-.62f * look + .27f * kick, -.31f * limp, -.07f * limp);
        model.leftArm.setRotation(-1.71f * block, .17f * block, -.57f * limp);
        model.rightArm.setRotation(-1.13f * block, -.14f * block, .82f * limp);
        model.rightLeg.setRotation(-.66f * kick, 0, .17f * limp);
        model.leftLeg.setRotation(-.23f * kick, 0, -.11f * limp);
        model.hat.copyFrom(model.head);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }
}
