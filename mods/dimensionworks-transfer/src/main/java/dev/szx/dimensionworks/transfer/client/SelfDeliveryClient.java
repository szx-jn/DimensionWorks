package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageRenderer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.elastic.ElasticNetwork;
import dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Vector3f;

/** Client presentation for the server-authorized self-delivery state machine. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class SelfDeliveryClient {
    public enum Phase { IDLE, CHOOSING, DEPARTURE, LOADING, ARRIVAL }
    private static final DustParticleOptions[] FIRE_DUST = {
        new DustParticleOptions(new Vector3f(1, .92f, .28f), .78f),
        new DustParticleOptions(new Vector3f(1, .48f, .08f), .72f),
        new DustParticleOptions(new Vector3f(.86f, .14f, .025f), .68f)
    };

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
        Minecraft.getInstance().setScreen(null);
    }

    public static void finish() {
        Minecraft client = Minecraft.getInstance();
        phase = Phase.IDLE;
        target = null;
        targetName = "";
        targetDimension = null;
        departureAnchor = Vec3.ZERO;
        loadingTransitionPending = false;
        arrivalRequested = false;
        demo = false;
        if (client.screen instanceof SelfDeliveryDepartureScreen || client.screen instanceof SelfDeliveryLoadingScreen
            || client.screen instanceof SelfDeliveryChoiceScreen || client.screen instanceof SelfDeliveryTargetScreen) {
            client.setScreen(null);
        }
        restoreCamera();
    }

    public static void requestArrival() {
        if (phase != Phase.LOADING || arrivalRequested) return;
        arrivalRequested = true;
        if (demo) {
            phase = Phase.ARRIVAL;
            phaseStartedAt = net.minecraft.Util.getMillis();
            Minecraft.getInstance().setScreen(null);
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
        demo = true;
        rememberThirdPerson();
        target = UUID.nameUUIDFromBytes("dimensionworks.demo.target".getBytes(StandardCharsets.UTF_8));
        targetName = "玩家示例";
        targetDimension = client.level.dimension().location();
        departureAnchor = client.player.position();
        departureYaw = client.player.getYRot();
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
            if (demoStage == 0 && elapsed >= 2_000) {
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
                client.setScreen(new SelfDeliveryDepartureScreen());
            }
            return;
        }
        if (phase == Phase.DEPARTURE) {
            double elapsed = now - phaseStartedAt;
            emitFireTrail(client, elapsed);
            if (elapsed >= SelfDeliveryMotion.DEPARTURE_MILLIS) {
                phase = Phase.LOADING;
                phaseStartedAt = now;
                client.setScreen(new SelfDeliveryLoadingScreen(() -> false, ReceivingLevelScreen.Reason.OTHER));
            }
        }
        if (phase == Phase.LOADING && now - phaseStartedAt > 90_000) {
            cancel();
        }
        if (phase == Phase.ARRIVAL && now - phaseStartedAt > SelfDeliveryMotion.ARRIVAL_TICKS * 50L + 4_000) {
            finish();
        }
    }

    private static void emitFireTrail(Minecraft client, double elapsed) {
        if (client.level == null) return;
        Vec3 direction = SelfDeliveryMotion.departureDirection(departureYaw);
        Vec3 parcel = SelfDeliveryMotion.departure(departureAnchor, departureYaw, elapsed);
        for (int sample = 0; sample < 6; sample++) {
            double distance = .35 + sample * .48;
            Vec3 point = parcel.subtract(direction.scale(distance))
                .add(0, Math.sin(elapsed * .021 + sample * 1.7) * (.035 + sample * .018), 0);
            double fade = 1 - sample / 8.0;
            Vec3 drift = direction.scale(-.035 * fade)
                .add(Math.sin(elapsed * .01 + sample) * .012, .025 * fade, Math.cos(elapsed * .013 + sample) * .012);
            client.level.addParticle(FIRE_DUST[Math.min(2, sample / 2)], point.x, point.y, point.z,
                drift.x, drift.y, drift.z);
            if (sample % 2 == 0 && (client.level.getGameTime() + sample) % 2 == 0) {
                client.level.addParticle(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
                    drift.x * 1.4, drift.y * 1.4, drift.z * 1.4);
            }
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
        if (phase == Phase.ARRIVAL && demo) {
            Player recipient = client.level.getPlayerByUUID(target);
            if (recipient == null) recipient = client.player;
            Vec3 end = recipient.getBoundingBox().getCenter();
            Vec3 start = SelfDeliveryMotion.arrivalStart(end, recipient.getYRot());
            Vec3 position = SelfDeliveryMotion.arrival(start, end, phaseAge()
                / (double) (SelfDeliveryMotion.ARRIVAL_TICKS * 50));
            renderElasticPackage(client.player, event.getPoseStack(), event.getCamera().getPosition(),
                position, recipient.getYRot() + 35, 1);
            return;
        }
        if (phase != Phase.DEPARTURE) return;
        double age = net.minecraft.Util.getMillis() - phaseStartedAt;
        Vec3 parcel = SelfDeliveryMotion.departure(departureAnchor, departureYaw, age);
        renderElasticPackage(client.player, event.getPoseStack(), event.getCamera().getPosition(), parcel,
            (float) (departureYaw + 55 + age * .002), 1.0f);
    }

    @SubscribeEvent
    public static void hideOriginalDepartureWrapper(RenderPlayerEvent.Pre event) {
        if ((phase == Phase.DEPARTURE || phase == Phase.CHOOSING && demo)
            && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true);
        }
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, float scale) {
        renderElasticPackage(player, pose, camera, position, yaw, scale,
            Minecraft.getInstance().renderBuffers().bufferSource());
    }

    public static void renderElasticPackage(Player player, PoseStack pose, Vec3 camera, Vec3 position,
                                            float yaw, float scale, net.minecraft.client.renderer.MultiBufferSource source) {
        if (AllPartialModels.PACKAGES_TO_HIDE_AS.isEmpty()) return;
        int modelIndex = Math.floorMod(player.getUUID().hashCode(), AllPartialModels.PACKAGES_TO_HIDE_AS.size());
        var model = AllPartialModels.PACKAGES_TO_HIDE_AS.get(modelIndex);
        pose.pushPose();
        try {
            pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(yaw));
            pose.mulPose(Axis.XP.rotationDegrees(22));
            pose.scale(.8f * scale, .8f * scale, .8f * scale);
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
            return new TransitSequence.CameraFrame(position, departureYaw + 65, -30, true);
        }
        if (phase == Phase.ARRIVAL) {
            Player recipient = client.level == null || target == null ? null : client.level.getPlayerByUUID(target);
            if (demo && recipient == null) recipient = client.player;
            Vec3 end = recipient == null ? client.player.position() : recipient.getBoundingBox().getCenter();
            Vec3 path = end.subtract(client.player.position()).normalize();
            if (demo) path = Vec3.directionFromRotation(0, client.player.getYRot());
            Vec3 camera = client.player.position().subtract(path.scale(4)).add(0, 3.2, 0);
            Vec3 focus = client.player.getBoundingBox().getCenter().lerp(end, .52);
            Vec3 look = focus.subtract(camera).normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
            return new TransitSequence.CameraFrame(camera, yaw, pitch, true);
        }
        return null;
    }

    public static boolean holdsLocalPlayer(Player player) {
        return phase == Phase.CHOOSING || phase == Phase.DEPARTURE || phase == Phase.LOADING || phase == Phase.ARRIVAL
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
