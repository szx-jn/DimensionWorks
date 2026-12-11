package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.flight.LoadingProgressAnimation;
import dev.szx.dimensionworks.transfer.flight.TransitPortalVisualEntity;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.CameraType;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Client-only camera and beam animation; authoritative player movement stays server-side. */
@EventBusSubscriber(modid = "dimensionworks_transfer", value = Dist.CLIENT)
public final class TransitSequence {
    private enum Phase { IDLE, CABIN, SELECTING, CABIN_EXIT, FLIGHT, LANDING }
    private static final LoadingProgressAnimation LOADING_ANIMATION = new LoadingProgressAnimation();
    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static int color = 0x59C9FF;
    private static Vec3 emitter = Vec3.ZERO;
    private static Vec3 arrival;
    private static Vec3 cameraOffset = new Vec3(0, 0, -4);
    private static float cameraYaw;
    private static float cameraPitch;
    private static ResourceLocation sourceDimension;
    private static ResourceLocation targetDimension;
    private static CameraType previousCameraType;
    private static boolean targetReady;
    private static double loadedProgress;
    private static int loadedChunks;
    private static int loadingSampleTicks;
    private static final int LOADING_SAMPLE_INTERVAL_TICKS = 10;
    private static int cabinExitTicks;
    private static int successfulFlights;
    private static long flightStartedAt;
    private static boolean departureScreenShown;
    private static TransitPortalVisualEntity portalVisual;
    private static int nextPortalEntityId = -100_000_000;

    private TransitSequence() {}

    public static void cabin(BlockPos terminal, Vec3 start) {
        rememberAndSetThirdPerson();
        phase = Phase.CABIN;
        ticks = 0;
        arrival = null;
    }

    public static void cabinExit() {
        rememberAndSetThirdPerson();
        phase = Phase.CABIN_EXIT;
        cabinExitTicks = 0;
        ticks = 0;
    }

    public static void selecting() {
        if (phase == Phase.CABIN) {
            phase = Phase.SELECTING;
            ticks = 0;
        }
    }

    public static void flight(int rgb, Vec3 origin, ResourceLocation source, ResourceLocation destination) {
        removePortalVisual();
        captureFlightCamera(origin);
        rememberAndSetThirdPerson();
        phase = Phase.FLIGHT;
        ticks = 0;
        flightStartedAt = Util.getMillis();
        departureScreenShown = false;
        CinematicSnapshot.release();
        CinematicSnapshot.prepare();
        LOADING_ANIMATION.reset();
        color = rgb & 0xFFFFFF;
        emitter = origin;
        arrival = null;
        sourceDimension = source;
        targetDimension = destination;
        targetReady = false;
        loadedProgress = 0;
        loadedChunks = 0;
        loadingSampleTicks = 0;
        Minecraft client = Minecraft.getInstance();
        if (client.level != null) {
            portalVisual = dev.szx.dimensionworks.transfer.flight.TransitPortalEntityTypes.PORTAL.get()
                .create(client.level);
            if (portalVisual == null) throw new IllegalStateException("Could not create transit portal visual entity");
            portalVisual.setId(nextPortalEntityId--);
            portalVisual.setPos(origin.x, FlightMotion.ASCENT_TARGET_Y + 6, origin.z);
            portalVisual.setYRot(cameraYaw);
            portalVisual.setOldPosAndRot();
            client.level.addEntity(portalVisual);
        }
        DispatchScreen.beginCinematicClose();
    }

    public static void markArrival(Vec3 position) {
        arrival = position;
    }

    public static void beginLanding(Vec3 position) {
        if (phase == Phase.FLIGHT) {
            phase = Phase.LANDING;
            ticks = 0;
            arrival = position;
            targetReady = true;
        }
    }

    public static void targetReady() {
        targetReady = true;
    }

    public static boolean flightActive() {
        return phase == Phase.FLIGHT;
    }

    public static boolean landingActive() {
        return phase == Phase.LANDING;
    }

    public static int landingTicks() {
        return ticks;
    }

    public static Vec3 arrival() {
        return arrival;
    }

    public static double loadingProgress() {
        return loadedProgress;
    }

    public static void observeLoadingAnimation(long now) {
        LOADING_ANIMATION.observe(loadedProgress, now);
    }

    public static double displayedLoadingProgress(long now) {
        return LOADING_ANIMATION.progress(now);
    }

    public static int loadedChunks() {
        return loadedChunks;
    }

    public static boolean arrivalReady() {
        return targetReady;
    }

    private static void sampleLoadingProgress() {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || targetDimension == null
            || !client.level.dimension().location().equals(targetDimension)) {
            loadedProgress = 0;
            loadedChunks = 0;
            return;
        }
        int centerX = client.player.chunkPosition().x;
        int centerZ = client.player.chunkPosition().z;
        int loaded = 0;
        int expected = 9;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (client.level.getChunkSource().getChunk(centerX + dx, centerZ + dz,
                    net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null) loaded++;
            }
        }
        loadedChunks = loaded;
        loadedProgress = loaded / (double) expected;
    }

    public static double flightHeight(float partialTick) {
        if (phase == Phase.FLIGHT) {
            long elapsed = flightElapsedMillis();
            long ascentDuration = FlightMotion.ascentDurationMillis(emitter.y);
            if (elapsed <= ascentDuration) return FlightMotion.ascentWorldY(emitter.y, elapsed);
            double entry = FlightMotion.portalEntryProgress(elapsed - ascentDuration);
            return FlightMotion.ASCENT_TARGET_Y + 6 * entry;
        }
        return phase == Phase.LANDING
            ? FlightMotion.HEIGHT * (1 - FlightMotion.accelerate(
                FlightMotion.progress(ticks + partialTick, FlightMotion.DESCENT)))
            : 0;
    }

    public static Vec3 orbPosition(float partialTick) {
        if (phase == Phase.FLIGHT) {
            return new Vec3(emitter.x, flightHeight(partialTick), emitter.z);
        }
        if (phase == Phase.LANDING && arrival != null) {
            return arrival.add(0, flightHeight(partialTick) + 0.8, 0);
        }
        return null;
    }

    public static long topElapsedMillis() {
        return Math.max(0, flightElapsedMillis() - FlightMotion.ascentDurationMillis(emitter.y));
    }

    public static float cameraYaw() {
        return cameraYaw + 90 * (float) FlightMotion.cameraPullProgress(topElapsedMillis());
    }

    public static double portalOpenProgress() {
        return FlightMotion.portalOpenProgress(topElapsedMillis());
    }

    public static float orbRadius(float partialTick) {
        if (phase == Phase.FLIGHT) {
            double travelled = Math.abs(flightHeight(partialTick) - emitter.y);
            double entry = FlightMotion.portalEntryProgress(topElapsedMillis());
            return (float) ((0.2 + 0.45 * FlightMotion.smooth(FlightMotion.progress(travelled, 10)))
                * (1 - entry));
        }
        return (float) (0.2 + 0.4 * FlightMotion.smooth(FlightMotion.progress(flightHeight(partialTick), 10)));
    }

    public static float blackout(float partialTick) {
        if (phase == Phase.FLIGHT) return (float) FlightMotion.portalEntryProgress(topElapsedMillis());
        return (float) FlightMotion.fadeToBlack(ticks + partialTick, FlightMotion.DEPARTURE);
    }

    public static CameraFrame cameraFrame(float partialTick) {
        if (phase == Phase.FLIGHT || phase == Phase.LANDING) {
            Vec3 orb = orbPosition(partialTick);
            double pull = FlightMotion.cameraPullProgress(topElapsedMillis());
            Vec3 sideViewOffset = offsetBehind(cameraYaw + 90, 45, 26);
            Vec3 viewOffset = cameraOffset.lerp(sideViewOffset, pull);
            float yaw = cameraYaw + 90 * (float) pull;
            float pitch = cameraPitch + (45 - cameraPitch) * (float) pull;
            return new CameraFrame(orb.add(viewOffset), yaw, pitch, true);
        }
        if (phase == Phase.CABIN || phase == Phase.SELECTING || phase == Phase.CABIN_EXIT) {
            float fraction = (float) FlightMotion.progress(ticks + partialTick, FlightMotion.DOCK);
            return new CameraFrame(null, Float.NaN, 18 + 3 * (float) FlightMotion.smooth(fraction), false);
        }
        return null;
    }

    public static Vec3 clipLandingCamera(Vec3 desiredPosition, BlockGetter level, Entity cameraEntity) {
        Vec3 orb = orbPosition(0);
        if (!landingActive() || orb == null) return desiredPosition;
        Vec3 direction = desiredPosition.subtract(orb);
        var hit = level.clip(new ClipContext(orb, desiredPosition,
            ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cameraEntity));
        if (hit.getType() != HitResult.Type.BLOCK) return desiredPosition;
        return hit.getLocation().subtract(direction.normalize().scale(0.15));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (phase != Phase.IDLE && client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (phase == Phase.CABIN && ++ticks >= FlightMotion.DOCK + 2) {
            phase = Phase.SELECTING;
            ticks = 0;
        } else if (phase == Phase.CABIN_EXIT && ++cabinExitTicks >= FlightMotion.EJECT + 1) {
            phase = Phase.IDLE;
            ticks = 0;
            restoreCameraType();
        } else if (phase == Phase.FLIGHT) {
            if (++loadingSampleTicks >= LOADING_SAMPLE_INTERVAL_TICKS) {
                loadingSampleTicks = 0;
                sampleLoadingProgress();
            }
        } else if (phase == Phase.LANDING) {
            ticks++;
            if (ticks >= FlightMotion.DESCENT + FlightMotion.SETTLE) {
                finish();
                if (client.screen instanceof TransitFlightScreen) client.setScreen(null);
            }
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (phase != Phase.FLIGHT || client.screen instanceof TransitFlightScreen
            || client.screen instanceof TransitDepartureScreen || departureScreenShown) return;
        if (topElapsedMillis() >= FlightMotion.SPACE_RUPTURE_START_MILLIS) {
            CinematicSnapshot.capture();
            departureScreenShown = true;
            client.setScreen(new TransitDepartureScreen());
        }
    }

    @SubscribeEvent
    public static void hidePackedPlayer(RenderPlayerEvent.Pre event) {
        if ((phase == Phase.FLIGHT || phase == Phase.LANDING)
            && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true);
        }
    }

    static void renderBeam(GuiGraphics graphics, int overlayAlpha, float partialTick) {
        if (phase != Phase.FLIGHT && phase != Phase.LANDING) return;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int x = width / 2;
        double time = ticks + partialTick;
        double progress = phase == Phase.FLIGHT
            ? FlightMotion.progress(time - FlightMotion.CHARGE, FlightMotion.ASCENT)
            : FlightMotion.progress(time, FlightMotion.DESCENT);
        double fade = phase == Phase.FLIGHT
            ? 1 - FlightMotion.progress(time - FlightMotion.ASCENT_END + 8, 8)
            : 1 - FlightMotion.progress(time - FlightMotion.DESCENT, FlightMotion.SETTLE);
        int orbY = height / 2;
        if (overlayAlpha > 0) {
            graphics.fill(0, 0, width, height, overlayAlpha << 24);
        }
        int tailLength = Math.max(4, (int) ((phase == Phase.FLIGHT ? progress : 1 - progress) * height * .72));
        int direction = phase == Phase.FLIGHT ? 1 : -1;
        for (int segment = 0; segment < 20; segment++) {
            double portion = segment / 20.0;
            int y1 = orbY + direction * (int) (tailLength * portion);
            int y2 = orbY + direction * (int) (tailLength * (portion + .05));
            int alpha = (int) (175 * (1 - portion) * fade);
            graphics.fill(x - 2, Math.min(y1, y2), x + 3, Math.max(y1, y2) + 1, alpha << 24 | color);
        }
        if (phase == Phase.LANDING) {
            drawOrb(graphics, x, orbY, (float) (time * 0.24), color);
        }
    }

    public static void finish() {
        if (phase == Phase.LANDING) {
            successfulFlights++;
            TransferNetwork.flightFinished();
        }
        phase = Phase.IDLE;
        removePortalVisual();
        ticks = 0;
        flightStartedAt = 0;
        departureScreenShown = false;
        LOADING_ANIMATION.reset();
        CinematicSnapshot.release();
        arrival = null;
        emitter = Vec3.ZERO;
        cameraOffset = new Vec3(0, 0, -4);
        sourceDimension = null;
        targetDimension = null;
        targetReady = false;
        loadedProgress = 0;
        loadedChunks = 0;
        loadingSampleTicks = 0;
        cabinExitTicks = 0;
        Minecraft.getInstance().options.setCameraType(CameraType.FIRST_PERSON);
        previousCameraType = null;
    }

    public static void cancel() {
        phase = Phase.IDLE;
        removePortalVisual();
        ticks = 0;
        flightStartedAt = 0;
        departureScreenShown = false;
        LOADING_ANIMATION.reset();
        CinematicSnapshot.release();
        arrival = null;
        emitter = Vec3.ZERO;
        cameraOffset = new Vec3(0, 0, -4);
        sourceDimension = null;
        targetDimension = null;
        targetReady = false;
        loadedProgress = 0;
        loadedChunks = 0;
        loadingSampleTicks = 0;
        cabinExitTicks = 0;
        restoreCameraType();
    }

    private static void rememberAndSetThirdPerson() {
        Minecraft client = Minecraft.getInstance();
        if (previousCameraType == null) previousCameraType = client.options.getCameraType();
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private static void removePortalVisual() {
        if (portalVisual != null && !portalVisual.isRemoved()) portalVisual.discard();
        portalVisual = null;
    }

    private static void captureFlightCamera(Vec3 origin) {
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.getMainCamera();
        CameraType currentType = client.options.getCameraType();
        if (currentType == CameraType.THIRD_PERSON_BACK) {
            cameraYaw = camera.getYRot();
            cameraPitch = camera.getXRot();
            cameraOffset = camera.getPosition().subtract(origin);
            if (cameraOffset.length() < 2.5) {
                cameraOffset = offsetBehind(cameraYaw, cameraPitch, 4);
            }
            return;
        }

        cameraYaw = client.player.getYRot();
        cameraPitch = client.player.getXRot();
        cameraOffset = offsetBehind(cameraYaw, cameraPitch, 4);
    }

    private static long flightElapsedMillis() {
        return Math.max(0, Util.getMillis() - flightStartedAt);
    }

    private static Vec3 offsetBehind(float yaw, float pitch, double distance) {
        double yawRadians = Math.toRadians(yaw);
        double pitchRadians = Math.toRadians(pitch);
        double horizontal = Math.cos(pitchRadians) * distance;
        return new Vec3(Math.sin(yawRadians) * horizontal,
            Math.sin(pitchRadians) * distance,
            -Math.cos(yawRadians) * horizontal);
    }

    private static void restoreCameraType() {
        if (previousCameraType == null) return;
        Minecraft.getInstance().options.setCameraType(previousCameraType);
        previousCameraType = null;
    }

    private static void drawOrb(GuiGraphics graphics, int cx, int cy, float rotation, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(cx, cy, 0);
        for (int layer = 0; layer < 3; layer++) {
            graphics.pose().pushPose();
            graphics.pose().mulPose(com.mojang.math.Axis.ZP.rotation(rotation + layer * (float) Math.PI / 3));
            int halfSize = layer == 1 ? 6 : 5;
            int alpha = layer == 2 ? 0xA0 : 0xD8;
            graphics.fill(-halfSize, -halfSize, halfSize, halfSize, alpha << 24 | color);
            graphics.pose().popPose();
        }
        graphics.fill(-2, -2, 2, 2, 0xFFFFFFFF);
        graphics.pose().popPose();
    }

    public static ResourceLocation sourceDimension() { return sourceDimension; }
    public static ResourceLocation targetDimension() { return targetDimension; }
    public static int orbColor() { return color; }
    public static int successfulFlights() { return successfulFlights; }

    public record CameraFrame(Vec3 absolutePosition, float yaw, float pitch, boolean absolute) {}
}
