package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageRenderer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.elastic.ElasticCharge;
import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Client presentation for the server-authorized self-delivery state machine. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class SelfDeliveryClient {
    public enum Phase { IDLE, CHOOSING, DEPARTURE, LOADING, ARRIVAL, IMPACT }
    private static final long ARRIVAL_SAMPLE_NANOS = 50_000_000L;
    private static final long ARRIVAL_TIMEOUT_MILLIS = 65_000;
    private static Phase phase = Phase.IDLE;
    private static UUID target;
    private static String targetName = "";
    private static ResourceLocation targetDimension;
    private static Vec3 departureAnchor = Vec3.ZERO;
    private static float departureYaw;
    private static long phaseStartedAt;
    private static CameraType previousCamera;
    private static boolean loadingTransitionPending;
    private static boolean arrivalRequested;
    private static boolean demo;
    private static int demoStage;
    private static boolean launchSoundPlayed;
    private static boolean demoHudCaptured;
    private static boolean previousHideGui;
    private static Vec3 demoOrigin;
    private static Vec3 arrivalFrom = Vec3.ZERO;
    private static Vec3 arrivalTo = Vec3.ZERO;
    private static long arrivalSampleNanos;

    private SelfDeliveryClient() {}

    public static void openChoice(ElasticNetwork.OpenSelfChoice packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        phase = Phase.CHOOSING;
        client.setScreen(new SelfDeliveryChoiceScreen(packet.targets()));
    }

    public static void departure(ElasticNetwork.SelfDeliveryDeparture packet) {
        rememberThirdPerson();
        target = packet.target();
        targetName = packet.targetName();
        departureAnchor = packet.anchor();
        departureYaw = packet.yaw();
        phase = Phase.DEPARTURE;
        phaseStartedAt = net.minecraft.Util.getMillis();
        arrivalRequested = false;
        loadingTransitionPending = false;
        launchSoundPlayed = false;
        Minecraft.getInstance().setScreen(new SelfDeliveryDepartureScreen());
    }

    public static void loading(ElasticNetwork.SelfDeliveryLoading packet) {
        rememberThirdPerson();
        target = packet.target();
        targetName = packet.targetName();
        targetDimension = packet.dimension();
        loadingTransitionPending = true;
        phase = Phase.LOADING;
        phaseStartedAt = net.minecraft.Util.getMillis();
        Minecraft client = Minecraft.getInstance();
        if (client.level != null && client.level.dimension().location().equals(targetDimension)) {
            client.setScreen(new SelfDeliveryLoadingScreen(() -> true, ReceivingLevelScreen.Reason.OTHER));
            loadingTransitionPending = false;
        }
    }

    public static ReceivingLevelScreen receivingScreen(
            net.neoforged.neoforge.client.DimensionTransitionScreenManager.ReceivingLevelScreenFactory original,
            BooleanSupplier levelReady, ReceivingLevelScreen.Reason reason) {
        if (phase == Phase.LOADING && loadingTransitionPending) {
            loadingTransitionPending = false;
            return new SelfDeliveryLoadingScreen(levelReady, reason);
        }
        return original.create(levelReady, reason);
    }

    public static void arrival(ElasticNetwork.SelfDeliveryArrival packet) {
        target = packet.target();
        targetName = packet.targetName();
        phase = Phase.ARRIVAL;
        phaseStartedAt = net.minecraft.Util.getMillis();
        arrivalRequested = false;
        arrivalFrom = arrivalTo = Minecraft.getInstance().player.position();
        arrivalSampleNanos = System.nanoTime();
        Minecraft.getInstance().setScreen(null);
    }

    public static void trackingPosition(Vec3 position) {
        if (phase != Phase.ARRIVAL) return;
        long now = System.nanoTime();
        arrivalFrom = arrivalPosition(now);
        arrivalTo = position;
        arrivalSampleNanos = now;
    }

    public static void impact(Vec3 position) {
        if (phase != Phase.ARRIVAL) return;
        long now = System.nanoTime();
        arrivalFrom = arrivalPosition(now);
        arrivalTo = position;
        arrivalSampleNanos = now;
        phase = Phase.IMPACT;
        phaseStartedAt = net.minecraft.Util.getMillis();
    }

    private static Vec3 arrivalPosition(long now) {
        if (phase != Phase.ARRIVAL) return arrivalTo;
        double partial = Mth.clamp((now - arrivalSampleNanos) / (double) ARRIVAL_SAMPLE_NANOS, 0, 1);
        return arrivalFrom.lerp(arrivalTo, partial);
    }

    public static void finish() {
        finish(false);
    }

    public static void finish(boolean arrived) {
        Minecraft client = Minecraft.getInstance();
        if (demoHudCaptured) {
            client.options.hideGui = previousHideGui;
            demoHudCaptured = false;
        }
        if (demo && demoOrigin != null && client.player != null) {
            Vec3 origin = demoOrigin;
            UUID playerId = client.player.getUUID();
            client.player.setPos(origin);
            client.player.setDeltaMovement(Vec3.ZERO);
            var server = client.getSingleplayerServer();
            if (server != null) {
                server.execute(() -> {
                    if (client.getSingleplayerServer() != server) return;
                    ServerPlayer demoPlayer = server.getPlayerList().getPlayer(playerId);
                    if (demoPlayer != null) {
                        demoPlayer.teleportTo(demoPlayer.serverLevel(), origin.x, origin.y, origin.z,
                            demoPlayer.getYRot(), demoPlayer.getXRot());
                        demoPlayer.setDeltaMovement(Vec3.ZERO);
                    }
                });
            }
        }
        phase = Phase.IDLE;
        target = null;
        targetName = "";
        targetDimension = null;
        departureAnchor = Vec3.ZERO;
        loadingTransitionPending = false;
        arrivalRequested = false;
        demo = false;
        demoOrigin = null;
        arrivalFrom = arrivalTo = Vec3.ZERO;
        arrivalSampleNanos = 0;
        if (client.screen instanceof SelfDeliveryDepartureScreen || client.screen instanceof SelfDeliveryLoadingScreen
            || client.screen instanceof SelfDeliveryChoiceScreen || client.screen instanceof SelfDeliveryTargetScreen) {
            client.setScreen(null);
        }
        if (arrived) {
            previousCamera = null;
            client.options.setCameraType(CameraType.FIRST_PERSON);
        } else {
            restoreCamera();
        }
    }

    public static void requestArrival() {
        if (phase != Phase.LOADING || arrivalRequested) return;
        arrivalRequested = true;
        if (demo) {
            Minecraft client = Minecraft.getInstance();
            Player recipient = client.level == null || target == null ? null : client.level.getPlayerByUUID(target);
            Vec3 start = recipient == null ? client.player.position()
                : SelfDeliveryMotion.arrivalStart(recipient.position(), recipient.getYRot());
            arrivalFrom = arrivalTo = start;
            arrivalSampleNanos = System.nanoTime();
            client.player.setPos(start);
            client.player.setDeltaMovement(Vec3.ZERO);
            phase = Phase.ARRIVAL;
            phaseStartedAt = net.minecraft.Util.getMillis();
            client.setScreen(null);
            return;
        }
        ElasticNetwork.arrivalReady();
    }

    public static void cancel() {
        if (phase == Phase.IDLE) return;
        ElasticNetwork.cancelSelfDelivery();
        finish();
    }

    public static void startDemo() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        if (demoOrigin == null) demoOrigin = client.player.position();
        if (!demoHudCaptured) {
            previousHideGui = client.options.hideGui;
            demoHudCaptured = true;
        }
        client.options.hideGui = true;
        demo = true;
        rememberThirdPerson();
        target = UUID.nameUUIDFromBytes("dimensionworks.demo.target".getBytes(StandardCharsets.UTF_8));
        targetName = "玩家示例";
        targetDimension = client.level.dimension().location();
        departureYaw = client.player.getYRot();
        departureAnchor = demoOrigin.add(0, SelfDeliveryMotion.HEIGHT, 0);
        Vec3 anchor = departureAnchor;
        UUID playerId = client.player.getUUID();
        client.player.setPos(anchor);
        client.player.setDeltaMovement(Vec3.ZERO);
        var server = client.getSingleplayerServer();
        if (server != null) {
            server.execute(() -> {
                if (client.getSingleplayerServer() != server) return;
                ServerPlayer demoPlayer = server.getPlayerList().getPlayer(playerId);
                if (demoPlayer != null) {
                    demoPlayer.teleportTo(demoPlayer.serverLevel(), anchor.x, anchor.y, anchor.z,
                        departureYaw, 0);
                    demoPlayer.setDeltaMovement(Vec3.ZERO);
                }
            });
        }
        arrivalRequested = false;
        loadingTransitionPending = false;
        demoStage = 0;
        phase = Phase.CHOOSING;
        phaseStartedAt = net.minecraft.Util.getMillis();
        client.setScreen(new SelfDeliveryDemoChargeScreen());
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (phase == Phase.IDLE) return;
        if (client.player == null) {
            finish();
            return;
        }
        if (client.options.getCameraType() != CameraType.THIRD_PERSON_BACK) {
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        long now = net.minecraft.Util.getMillis();
        if (demo && phase == Phase.CHOOSING) {
            long elapsed = now - phaseStartedAt;
            if (demoStage == 0 && elapsed >= ElasticCharge.FULL_TICKS * 50L + 600) {
                demoStage = 1;
                phaseStartedAt = now;
                client.setScreen(new SelfDeliveryChoiceScreen(
                    java.util.List.of(new ElasticNetwork.SelfTarget(target, targetName))));
            } else if (demoStage == 1 && elapsed >= 1_800) {
                demoStage = 2;
                phaseStartedAt = now;
                var targets = java.util.List.of(new ElasticNetwork.SelfTarget(target, targetName));
                var parent = new SelfDeliveryChoiceScreen(targets);
                client.setScreen(new SelfDeliveryTargetScreen(parent, targets));
            } else if (demoStage == 2 && elapsed >= 1_500) {
                phase = Phase.DEPARTURE;
                phaseStartedAt = now;
                launchSoundPlayed = false;
                client.setScreen(new SelfDeliveryDepartureScreen());
            }
            return;
        }
        if (phase == Phase.DEPARTURE) {
            double elapsed = now - phaseStartedAt;
            if (!launchSoundPlayed && elapsed >= SelfDeliveryMotion.CHARGE_MILLIS) {
                launchSoundPlayed = true;
                client.level.playLocalSound(client.player,
                    net.minecraft.sounds.SoundEvents.WIND_CHARGE_BURST.value(),
                    net.minecraft.sounds.SoundSource.PLAYERS, .8f, .72f);
            }
            if (elapsed >= SelfDeliveryMotion.DEPARTURE_MILLIS) {
                phase = Phase.LOADING;
                phaseStartedAt = now;
                client.setScreen(new SelfDeliveryLoadingScreen(() -> false, ReceivingLevelScreen.Reason.OTHER));
            }
        }
        if (phase == Phase.LOADING && now - phaseStartedAt > 90_000) {
            cancel();
        }
        if (demo && phase == Phase.ARRIVAL) {
            Player recipient = client.level == null || target == null ? null : client.level.getPlayerByUUID(target);
            if (recipient != null) {
                long nowNanos = System.nanoTime();
                Vec3 current = arrivalPosition(nowNanos);
                Vec3 goal = SelfDeliveryMotion.arrivalGoal(recipient.position(), recipient.getYRot());
                Vec3 next = SelfDeliveryMotion.trackArrival(current, goal,
                    (now - phaseStartedAt) / 50.0);
                boolean contact = SelfDeliveryMotion.packageTouchesRecipient(
                    client.player.getBoundingBox().move(next.subtract(client.player.position())),
                    recipient.getBoundingBox());
                arrivalFrom = current;
                arrivalTo = next;
                arrivalSampleNanos = nowNanos;
                if (contact) impact(next);
            }
        }
        if (demo && phase == Phase.IMPACT
            && now - phaseStartedAt >= SelfDeliveryMotion.IMPACT_MILLIS) {
            finish(true);
            return;
        }
        if (phase == Phase.ARRIVAL && now - phaseStartedAt > ARRIVAL_TIMEOUT_MILLIS) {
            finish();
        }
    }

    @SubscribeEvent
    public static void renderDepartureParcel(RenderLevelStageEvent event) {
        Minecraft client = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
            || client.player == null || client.level == null
            || !client.level.dimension().location().equals(client.player.level().dimension().location())) return;
        if (phase == Phase.CHOOSING && demo) {
            renderElasticPackage(client.player, event.getPoseStack(), event.getCamera().getPosition(),
                client.player.position().add(0, .9, 0), client.player.getYRot() + 28, 1);
            return;
        }
        if (phase == Phase.IMPACT) return;
        if (phase == Phase.ARRIVAL) {
            Player recipient = client.level.getPlayerByUUID(target);
            Vec3 position = arrivalPosition(System.nanoTime());
            float yaw = recipient == null ? departureYaw
                : (float) Math.toDegrees(Math.atan2(
                    -(recipient.getBoundingBox().getCenter().x - position.x),
                    recipient.getBoundingBox().getCenter().z - position.z));
            renderElasticPackage(client.player, event.getPoseStack(), event.getCamera().getPosition(),
                position, yaw, 1.15f);
            return;
        }
        if (phase != Phase.DEPARTURE) return;
        double age = net.minecraft.Util.getMillis() - phaseStartedAt;
        Vec3 parcel = SelfDeliveryMotion.departure(departureAnchor, departureYaw, age);
        Vec3 deform = SelfDeliveryMotion.parcelScale(age);
        float scale = (float) (1 + SelfDeliveryMotion.launchProgress(age) * .22);
        renderElasticPackage(client.player, event.getPoseStack(), event.getCamera().getPosition(), parcel,
            departureYaw + 55, deform.scale(scale));
    }

    @SubscribeEvent
    public static void hideOriginalDepartureWrapper(RenderPlayerEvent.Pre event) {
        if (event.getEntity() == Minecraft.getInstance().player
            && (phase == Phase.DEPARTURE || phase == Phase.ARRIVAL || phase == Phase.CHOOSING && demo)) {
            event.setCanceled(true);
        }
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, float scale) {
        renderElasticPackage(player, pose, camera, position, yaw, new Vec3(scale, scale, scale),
            Minecraft.getInstance().renderBuffers().bufferSource());
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, Vec3 scale) {
        renderElasticPackage(player, pose, camera, position, yaw, scale,
            Minecraft.getInstance().renderBuffers().bufferSource());
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, float scale, net.minecraft.client.renderer.MultiBufferSource source) {
        renderElasticPackage(player, pose, camera, position, yaw, new Vec3(scale, scale, scale), source);
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, Vec3 scale,
                                            net.minecraft.client.renderer.MultiBufferSource source) {
        if (AllPartialModels.PACKAGES_TO_HIDE_AS.isEmpty()) return;
        int modelIndex = Math.floorMod(player.getUUID().hashCode(), AllPartialModels.PACKAGES_TO_HIDE_AS.size());
        var model = AllPartialModels.PACKAGES_TO_HIDE_AS.get(modelIndex);
        pose.pushPose();
        try {
            pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(22));
            pose.scale(.8f * (float) scale.x, .8f * (float) scale.y, .8f * (float) scale.z);
            pose.translate(0, 2 / 16f, 0);
            PackageRenderer.renderBox(player, yaw, pose, ElasticParcelClient.slimeBuffers(source),
                LightTexture.FULL_BRIGHT, model);
            if (source instanceof net.minecraft.client.renderer.MultiBufferSource.BufferSource buffers) {
                buffers.endBatch();
            }
        } finally {
            pose.popPose();
        }
    }

    public static TransitSequence.CameraFrame cameraFrame() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || phase == Phase.IDLE || phase == Phase.CHOOSING) return null;
        if (phase == Phase.DEPARTURE) {
            double elapsed = net.minecraft.Util.getMillis() - phaseStartedAt;
            Vec3 position = SelfDeliveryMotion.camera(departureAnchor, departureYaw, elapsed);
            double launch = SelfDeliveryMotion.launchProgress(elapsed);
            float yaw = (float) (departureYaw + 65 - 8 * Math.max(0, 1 - launch * 2));
            float pitch = (float) (-30 - 8 * Math.max(0, 1 - launch * 1.7));
            return new TransitSequence.CameraFrame(position, yaw, pitch, true);
        }
        if (phase == Phase.ARRIVAL || phase == Phase.IMPACT) {
            Player recipient = client.level == null || target == null ? null : client.level.getPlayerByUUID(target);
            Vec3 parcel = arrivalPosition(System.nanoTime());
            Vec3 end = recipient == null ? arrivalTo : recipient.getBoundingBox().getCenter();
            Vec3 heading = end.subtract(parcel);
            if (heading.lengthSqr() < 1e-8) heading = arrivalTo.subtract(arrivalFrom);
            if (heading.lengthSqr() < 1e-8) heading = Vec3.directionFromRotation(0, client.player.getYRot());
            Vec3 camera = SelfDeliveryMotion.arrivalCamera(parcel, heading.normalize());
            Vec3 focus = recipient == null ? parcel.add(heading.normalize().scale(5))
                : recipient.getBoundingBox().getCenter();
            Vec3 look = focus.subtract(camera).normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
            return new TransitSequence.CameraFrame(camera, yaw, pitch, true);
        }
        return null;
    }

    public static boolean holdsLocalPlayer(Player player) {
        return phase == Phase.CHOOSING || phase == Phase.DEPARTURE || phase == Phase.LOADING
            || phase == Phase.ARRIVAL || phase == Phase.IMPACT
            ? Minecraft.getInstance().player == player : false;
    }

    public static int loadedChunks() {
        if (demo && phase == Phase.LOADING) return 9;
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || client.player == null || targetDimension == null
            || !client.level.dimension().location().equals(targetDimension)) return 0;
        int centerX = client.player.chunkPosition().x;
        int centerZ = client.player.chunkPosition().z;
        int count = 0;
        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                if (client.level.getChunkSource().getChunk(centerX + dx, centerZ + dz,
                    net.minecraft.world.level.chunk.status.ChunkStatus.FULL, false) != null) count++;
            }
        }
        return count;
    }

    public static Phase phase() { return phase; }
    public static boolean isDemo() { return demo; }
    public static UUID target() { return target; }
    public static String targetName() { return targetName; }
    public static ResourceLocation targetDimension() { return targetDimension; }
    public static long phaseAge() { return Math.max(0, net.minecraft.Util.getMillis() - phaseStartedAt); }
    static Vec3 arrivalPositionForEffects() { return arrivalTo; }
    static Vec3 currentArrivalPosition() { return arrivalPosition(System.nanoTime()); }
    public static Vec3 parcelPosition(double elapsed) {
        return SelfDeliveryMotion.departure(departureAnchor, departureYaw, elapsed);
    }
    public static Vec3 demoOrigin() { return demoOrigin; }
    public static float departureYaw() { return departureYaw; }

    private static void rememberThirdPerson() {
        Minecraft client = Minecraft.getInstance();
        if (previousCamera == null) previousCamera = client.options.getCameraType();
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private static void restoreCamera() {
        if (previousCamera == null) return;
        Minecraft.getInstance().options.setCameraType(previousCamera);
        previousCamera = null;
    }
}
