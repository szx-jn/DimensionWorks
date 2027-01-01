package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.flight.LoadingProgressAnimation;
import dev.szx.dimensionworks.transfer.flight.TransitPortalVisualEntity;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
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

/** Client-only camera and orb animation; authoritative player movement stays server-side. */
@EventBusSubscriber(modid = "dimensionworks_transfer", value = Dist.CLIENT)
public final class TransitSequence {
    private enum Phase { IDLE, CABIN, SELECTING, CABIN_EXIT, FLIGHT, LANDING }
    private static final LoadingProgressAnimation LOADING_ANIMATION = new LoadingProgressAnimation();
    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static int color = 0x69B59A;
    private static Vec3 emitter = Vec3.ZERO;
    private static Vec3 arrival;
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
    private static final double PORTAL_FRAME_SHOWCASE_DISTANCE_FACTOR = 0.96;
    private static final double PORTAL_FRAME_SHOWCASE_HORIZONTAL_FACTOR = 0.25;
    private static final double PORTAL_FRAME_SHOWCASE_VERTICAL_FACTOR = 0.97;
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
        captureFlightCamera();
        rememberAndSetThirdPerson();
        phase = Phase.FLIGHT;
        ticks = 0;
        flightStartedAt = Util.getMillis();
        departureScreenShown = false;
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
            Vec3 landingPoint = arrival == null ? position : arrival;
            removePortalVisual();
            phase = Phase.LANDING;
            ticks = 0;
            arrival = landingPoint;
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
        return phase == Phase.LANDING ? FlightMotion.descentHeight(ticks + partialTick) : 0;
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

    public static Vec3 orbPositionAtLandingTick(double landingTick) {
        if (phase != Phase.LANDING || arrival == null) return null;
        return arrival.add(0, FlightMotion.descentHeight(landingTick) + 0.8, 0);
    }

    public static double landingProgress(float partialTick) {
        return phase == Phase.LANDING
            ? FlightMotion.smooth(FlightMotion.progress(ticks + partialTick, FlightMotion.DESCENT)) : 0;
    }

    public static long topElapsedMillis() {
        return Math.max(0, flightElapsedMillis() - FlightMotion.ascentDurationMillis(emitter.y));
    }

    static long flightElapsedMillis() {
        return flightElapsedMillisInternal();
    }

    static Vec3 orbPositionAtFlightElapsed(long elapsedMillis) {
        long ascentDuration = FlightMotion.ascentDurationMillis(emitter.y);
        if (elapsedMillis <= ascentDuration) {
            return new Vec3(emitter.x, FlightMotion.ascentWorldY(emitter.y, elapsedMillis), emitter.z);
        }
        double entry = FlightMotion.portalEntryProgress(elapsedMillis - ascentDuration);
        return new Vec3(emitter.x, FlightMotion.ASCENT_TARGET_Y + 6 * entry, emitter.z);
    }

    static Vec3 portalCenter() {
        return new Vec3(emitter.x, FlightMotion.ASCENT_TARGET_Y + 6, emitter.z);
    }

    public static boolean portalApertureCoversViewport() {
        Minecraft client = Minecraft.getInstance();
        double aspect = client.getWindow().getWidth() / (double) client.getWindow().getHeight();
        double fov = client.options.fov().get();
        CameraFrame frame = cameraFrame(0);
        if (frame == null || frame.absolutePosition() == null) return false;
        double distance = Math.abs(frame.absolutePosition().y - portalCenter().y);
        double minimumRadius = TransitPortalModel.APERTURE_RADIUS_BLOCKS * 1.2 * 0.95;
        return PortalApertureProjection.coversViewport(minimumRadius, distance, fov, aspect);
    }

    public static boolean portalOuterFrameFitsViewport() {
        Minecraft client = Minecraft.getInstance();
        double aspect = client.getWindow().getWidth() / (double) client.getWindow().getHeight();
        double fov = client.options.fov().get();
        CameraFrame frame = cameraFrame(0);
        if (frame == null || frame.absolutePosition() == null) return false;
        double distance = Math.abs(frame.absolutePosition().y - portalCenter().y);
        double radius = TransitPortalModel.OUTER_FRAME_RADIUS_MODEL_UNITS / 16.0
            * TransitPortalModel.VISUAL_SCALE * 1.025;
        return PortalApertureProjection.fitsFrame(radius, distance, fov, aspect);
    }

    private static double portalFrameStandOff() {
        Minecraft client = Minecraft.getInstance();
        double aspect = client.getWindow().getWidth() / (double) client.getWindow().getHeight();
        double fov = client.options.fov().get();
        double radius = TransitPortalModel.OUTER_FRAME_RADIUS_MODEL_UNITS / 16.0
            * TransitPortalModel.VISUAL_SCALE * 1.025;
        return PortalApertureProjection.fullFrameDistance(radius, fov, aspect)
            * PORTAL_FRAME_SHOWCASE_DISTANCE_FACTOR;
    }

    private static double portalCameraStandOff() {
        Minecraft client = Minecraft.getInstance();
        double aspect = client.getWindow().getWidth() / (double) client.getWindow().getHeight();
        double fov = client.options.fov().get();
        double minimumRadius = TransitPortalModel.APERTURE_RADIUS_BLOCKS * 1.2 * 0.95;
        return PortalApertureProjection.cameraDistance(minimumRadius, fov, aspect);
    }

    public static float cameraYaw() {
        return cameraYaw + 35 * (float) FlightMotion.cameraPullProgress(topElapsedMillis());
    }

    public static double portalOpenProgress() {
        return FlightMotion.portalOpenProgress(topElapsedMillis());
    }

    public static float orbRadius(float partialTick) {
        if (phase == Phase.FLIGHT) {
            long elapsed = flightElapsedMillis();
            if (elapsed < FlightMotion.ORB_CHARGE_MILLIS) {
                double charge = FlightMotion.chargeProgress(elapsed);
                double pulse = 0.045 * Math.sin(elapsed * 0.035);
                return (float) (0.24 + 0.42 * charge + pulse);
            }
            double travelled = Math.abs(flightHeight(partialTick) - emitter.y);
            double entry = FlightMotion.portalEntryProgress(topElapsedMillis());
            return (float) ((0.66 + 0.28 * FlightMotion.smooth(FlightMotion.progress(travelled, 35)))
                * (1 - entry));
        }
        return (float) (0.56 + 0.35 * FlightMotion.smooth(FlightMotion.progress(flightHeight(partialTick), 30)));
    }

    public static float blackout(float partialTick) {
        if (phase == Phase.FLIGHT) return (float) FlightMotion.portalEntryProgress(topElapsedMillis());
        return (float) FlightMotion.fadeToBlack(ticks + partialTick, FlightMotion.DEPARTURE);
    }

    public static CameraFrame cameraFrame(float partialTick) {
        if (phase == Phase.LANDING) {
            Vec3 orb = orbPosition(partialTick);
            float yaw = cameraYaw + 35;
            float pitch = 28;
            Vec3 position = orb.add(offsetBehind(yaw, pitch, 7.0));
            double settle = FlightMotion.smooth(FlightMotion.progress(
                ticks + partialTick - FlightMotion.DESCENT, FlightMotion.SETTLE));
            if (settle > 0) {
                CameraFrame destinationView = restoredCameraFrame(partialTick);
                position = position.lerp(destinationView.absolutePosition(), settle);
                yaw = net.minecraft.util.Mth.rotLerp((float) settle, yaw, destinationView.yaw());
                pitch = net.minecraft.util.Mth.lerp((float) settle, pitch, destinationView.pitch());
            }
            return new CameraFrame(position, yaw, pitch, true);
        }
        if (phase == Phase.FLIGHT) {
            Vec3 orb = orbPosition(partialTick);
            double pull = FlightMotion.cameraPullProgress(topElapsedMillis());
            Vec3 approachOffset = offsetBehind(cameraYaw, cameraPitch, 4.5);
            Vec3 closeViewOffset = offsetBehind(cameraYaw + 35, -38, 8.0);
            Vec3 viewOffset = approachOffset.lerp(closeViewOffset, pull);
            float yaw = cameraYaw + 35 * (float) pull;
            float pitch = cameraPitch + (-38 - cameraPitch) * (float) pull;
            Vec3 position = orb.add(viewOffset);
            if (phase == Phase.FLIGHT) {
                double showcase = FlightMotion.portalShowcaseProgress(topElapsedMillis());
                if (showcase > 0) {
                    double standOff = portalFrameStandOff();
                    Vec3 fullFrameView = portalCenter().add(
                        standOff * PORTAL_FRAME_SHOWCASE_HORIZONTAL_FACTOR,
                        -standOff * PORTAL_FRAME_SHOWCASE_VERTICAL_FACTOR, 0);
                    position = position.lerp(fullFrameView, showcase);
                    Vec3 focus = portalCenter().subtract(position);
                    double horizontal = focus.horizontalDistance();
                    if (horizontal > 1.0e-6) yaw = (float) Math.toDegrees(Math.atan2(-focus.x, focus.z));
                    pitch = (float) -Math.toDegrees(Math.atan2(focus.y, horizontal));
                }
                double entry = FlightMotion.cameraEnterProgress(topElapsedMillis());
                Vec3 apertureApproach = portalCenter().add(0, -portalCameraStandOff(), 0);
                position = position.lerp(apertureApproach, entry);
                if (entry > 0) {
                    Vec3 focus = portalCenter().subtract(position);
                    double horizontal = focus.horizontalDistance();
                    if (horizontal > 1.0e-6) yaw = (float) Math.toDegrees(Math.atan2(-focus.x, focus.z));
                    pitch = (float) -Math.toDegrees(Math.atan2(focus.y, horizontal));
                }
                double portalCrossing = FlightMotion.loadingBackgroundProgress(topElapsedMillis());
                if (portalCrossing > 0) {
                    Vec3 beyondAperture = portalCenter().add(0, 0.7, 0);
                    position = apertureApproach.lerp(beyondAperture, portalCrossing);
                }
            }
            return new CameraFrame(position, yaw, pitch, true);
        }
        if (phase == Phase.CABIN || phase == Phase.SELECTING || phase == Phase.CABIN_EXIT) {
            float fraction = (float) FlightMotion.progress(ticks + partialTick, FlightMotion.DOCK);
            return new CameraFrame(null, Float.NaN, 18 + 3 * (float) FlightMotion.smooth(fraction), false);
        }
        return null;
    }

    private static CameraFrame restoredCameraFrame(float partialTick) {
        Minecraft client = Minecraft.getInstance();
        Entity player = client.player;
        if (player == null) return new CameraFrame(Vec3.ZERO, cameraYaw, cameraPitch, true);
        if (previousCameraType == CameraType.THIRD_PERSON_BACK) {
            Camera camera = client.gameRenderer.getMainCamera();
            return new CameraFrame(camera.getPosition(), camera.getYRot(), camera.getXRot(), true);
        }
        if (previousCameraType == CameraType.THIRD_PERSON_FRONT) {
            float yaw = player.getYRot() + 180;
            float pitch = -player.getXRot();
            Vec3 eye = player.getEyePosition(partialTick);
            Vec3 position = eye.add(player.getViewVector(partialTick).scale(4));
            Vec3 direction = position.subtract(eye);
            HitResult hit = client.level.clip(new ClipContext(eye, position,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                position = hit.getLocation().subtract(direction.normalize().scale(0.15));
            }
            return new CameraFrame(position, yaw, pitch, true);
        }
        return new CameraFrame(player.getEyePosition(partialTick), player.getYRot(), player.getXRot(), true);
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
        if ((phase == Phase.FLIGHT || phase == Phase.LANDING) && client.player != null && !client.player.isAlive()) {
            cancel();
            return;
        }
        if ((phase == Phase.FLIGHT || phase == Phase.LANDING) && client.level != null
            && sourceDimension != null && targetDimension != null) {
            ResourceLocation current = client.level.dimension().location();
            if (!current.equals(sourceDimension) && !current.equals(targetDimension)) {
                cancel();
                return;
            }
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
        if (topElapsedMillis() >= FlightMotion.CAMERA_ENTER_START_MILLIS) {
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
        arrival = null;
        emitter = Vec3.ZERO;
        sourceDimension = null;
        targetDimension = null;
        targetReady = false;
        loadedProgress = 0;
        loadedChunks = 0;
        loadingSampleTicks = 0;
        cabinExitTicks = 0;
        restoreCameraType();
    }

    public static void cancel() {
        phase = Phase.IDLE;
        removePortalVisual();
        ticks = 0;
        flightStartedAt = 0;
        departureScreenShown = false;
        LOADING_ANIMATION.reset();
        arrival = null;
        emitter = Vec3.ZERO;
        sourceDimension = null;
        targetDimension = null;
        targetReady = false;
        loadedProgress = 0;
        loadedChunks = 0;
        loadingSampleTicks = 0;
        cabinExitTicks = 0;
        restoreCameraType();
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof TransitFlightScreen || client.screen instanceof TransitDepartureScreen) {
            client.setScreen(null);
        }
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

    private static void captureFlightCamera() {
        Minecraft client = Minecraft.getInstance();
        Camera camera = client.gameRenderer.getMainCamera();
        CameraType currentType = client.options.getCameraType();
        if (currentType == CameraType.THIRD_PERSON_BACK) {
            cameraYaw = camera.getYRot();
        } else {
            cameraYaw = client.player.getYRot();
        }
        cameraPitch = -8;
    }

    private static long flightElapsedMillisInternal() {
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

    public static double starfieldBlend(ResourceLocation currentDimension) {
        boolean inTransferDimension = currentDimension != null
            && currentDimension.equals(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_ID);
        if (phase != Phase.FLIGHT && phase != Phase.LANDING) return inTransferDimension ? 1 : 0;
        if (sourceDimension == null || targetDimension == null) return inTransferDimension ? 1 : 0;

        boolean entering = targetDimension.equals(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_ID)
            && !sourceDimension.equals(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_ID);
        boolean exiting = sourceDimension.equals(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_ID)
            && !targetDimension.equals(dev.szx.dimensionworks.transfer.WDKeys.TRANSFER_ID);
        if (phase == Phase.LANDING) {
            if (entering && inTransferDimension) return 1;
            if (exiting && !inTransferDimension) {
                return 1 - FlightMotion.smooth(FlightMotion.progress(ticks + 1,
                    FlightMotion.DESCENT + FlightMotion.SETTLE));
            }
            return inTransferDimension ? 1 : 0;
        }

        if (exiting) return 1;

        double duration = FlightMotion.ascentDurationMillis(emitter.y) + FlightMotion.topSequenceDurationMillis();
        double progress = FlightMotion.smooth(FlightMotion.progress(flightElapsedMillis(), duration));
        if (entering) return progress;
        return inTransferDimension ? 1 : 0;
    }

    public static ResourceLocation sourceDimension() { return sourceDimension; }
    public static ResourceLocation targetDimension() { return targetDimension; }
    public static int orbColor() { return color; }
    public static int successfulFlights() { return successfulFlights; }

    public record CameraFrame(Vec3 absolutePosition, float yaw, float pitch, boolean absolute) {}
}
