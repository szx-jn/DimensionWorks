package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.elastic.SelfDeliveryMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Converging charge particles and bounded, emissive mesh effects for the elastic launch. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class SelfDeliveryLaunchRenderer {
    private static final ResourceLocation TRAIL = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/self_delivery_trail.png");
    private static final RenderType TRAIL_TYPE = RenderType.entityTranslucentEmissive(TRAIL, false);
    private static final int TRAIL_SEGMENTS = 20;
    private static final int TRAIL_STRANDS = 5;
    private static final int RING_SEGMENTS = 40;
    private static final long TRAIL_WINDOW_MS = 520;
    private static final DustParticleOptions CHARGE_GREEN =
        new DustParticleOptions(new Vector3f(.24f, .65f, .54f), .9f);
    private static final DustParticleOptions CHARGE_MINT =
        new DustParticleOptions(new Vector3f(.55f, .76f, .65f), .72f);
    private static final DustParticleOptions CHARGE_GOLD =
        new DustParticleOptions(new Vector3f(.76f, .58f, .31f), .78f);
    private static final DustParticleOptions BURST_GREEN =
        new DustParticleOptions(new Vector3f(.28f, .71f, .58f), 1.05f);
    private static final DustParticleOptions BURST_GOLD =
        new DustParticleOptions(new Vector3f(.82f, .61f, .33f), 1.15f);
    private static final DustParticleOptions BURST_MINT =
        new DustParticleOptions(new Vector3f(.59f, .76f, .71f), .95f);
    private static final long[] IMPACT_WAVE_TIMES = {0, 180, 420};
    private static final ArrayDeque<TrailSample> ARRIVAL_TRAIL = new ArrayDeque<>();
    private static long impactEffectStartedAt = Long.MIN_VALUE;
    private static int emittedImpactWaves;
    private static SelfDeliveryClient.Phase lastTrailPhase = SelfDeliveryClient.Phase.IDLE;

    private SelfDeliveryLaunchRenderer() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ARRIVAL_TRAIL.clear();
            lastTrailPhase = SelfDeliveryClient.Phase.IDLE;
            return;
        }

        SelfDeliveryClient.Phase phase = SelfDeliveryClient.phase();
        if (phase == SelfDeliveryClient.Phase.DEPARTURE
            && SelfDeliveryClient.phaseAge() < SelfDeliveryMotion.CHARGE_MILLIS) {
            emitConvergingCharge(mc);
        }

        recordArrivalTrail(phase);

        if (phase != SelfDeliveryClient.Phase.IMPACT) {
            impactEffectStartedAt = Long.MIN_VALUE;
            emittedImpactWaves = 0;
            return;
        }

        long startedAt = net.minecraft.Util.getMillis() - SelfDeliveryClient.phaseAge();
        if (impactEffectStartedAt != startedAt) {
            impactEffectStartedAt = startedAt;
            emittedImpactWaves = 0;
        }
        long age = SelfDeliveryClient.phaseAge();
        while (emittedImpactWaves < IMPACT_WAVE_TIMES.length
            && age >= IMPACT_WAVE_TIMES[emittedImpactWaves]) {
            emitImpactBurst(mc);
            emittedImpactWaves++;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        SelfDeliveryClient.Phase phase = SelfDeliveryClient.phase();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
            || phase != SelfDeliveryClient.Phase.DEPARTURE
                && phase != SelfDeliveryClient.Phase.ARRIVAL
                && phase != SelfDeliveryClient.Phase.IMPACT) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        if (phase == SelfDeliveryClient.Phase.DEPARTURE) {
            long age = SelfDeliveryClient.phaseAge();
            if (age >= SelfDeliveryMotion.CHARGE_MILLIS
                && age <= SelfDeliveryMotion.CHARGE_MILLIS + 440) {
                renderShockRings(buffers, pose, camera, age - SelfDeliveryMotion.CHARGE_MILLIS);
            }
            if (age >= SelfDeliveryMotion.CHARGE_MILLIS
                && age <= SelfDeliveryMotion.DEPARTURE_MILLIS) {
                renderTrail(buffers, pose.last().pose(), camera, age);
            }
        } else {
            renderArrivalTrail(buffers, pose.last().pose(), camera);
        }
        buffers.endBatch(TRAIL_TYPE);
        buffers.endBatch(RenderType.lines());
    }

    private static void recordArrivalTrail(SelfDeliveryClient.Phase phase) {
        long now = net.minecraft.Util.getMillis();
        if (phase == SelfDeliveryClient.Phase.ARRIVAL) {
            if (lastTrailPhase != SelfDeliveryClient.Phase.ARRIVAL
                && lastTrailPhase != SelfDeliveryClient.Phase.IMPACT) {
                ARRIVAL_TRAIL.clear();
            }
            ARRIVAL_TRAIL.addLast(new TrailSample(now, SelfDeliveryClient.currentArrivalPosition()));
            trimArrivalTrail(now);
        } else if (phase == SelfDeliveryClient.Phase.IMPACT) {
            if (lastTrailPhase != SelfDeliveryClient.Phase.ARRIVAL
                && lastTrailPhase != SelfDeliveryClient.Phase.IMPACT) {
                ARRIVAL_TRAIL.clear();
            }
            trimArrivalTrail(now);
        } else {
            ARRIVAL_TRAIL.clear();
        }
        lastTrailPhase = phase;
    }

    private static void trimArrivalTrail(long now) {
        while (!ARRIVAL_TRAIL.isEmpty() && now - ARRIVAL_TRAIL.peekFirst().time() > TRAIL_WINDOW_MS) {
            ARRIVAL_TRAIL.removeFirst();
        }
    }

    private static void emitConvergingCharge(Minecraft mc) {
        long age = SelfDeliveryClient.phaseAge();
        double charge = SelfDeliveryMotion.chargeProgress(age);
        Vec3 center = SelfDeliveryClient.parcelPosition(age).add(0, .05, 0);
        var random = mc.level.random;
        int count = 18 + (int) (10 * charge);
        for (int i = 0; i < count; i++) {
            double vertical = random.nextDouble() * 2 - 1;
            double angle = random.nextDouble() * Math.PI * 2;
            double planar = Math.sqrt(1 - vertical * vertical);
            Vec3 radial = new Vec3(planar * Math.cos(angle), vertical, planar * Math.sin(angle));
            double radius = 1.65 + random.nextDouble() * 1.35;
            Vec3 point = center.add(radial.scale(radius));
            Vec3 inward = center.subtract(point).normalize();
            Vec3 tangent = new Vec3(-radial.z, .18, radial.x).normalize();
            Vec3 velocity = inward.scale(.31 + random.nextDouble() * .16)
                .add(tangent.scale(.035 + random.nextDouble() * .045));

            if (i % 11 == 0) {
                mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, point.x, point.y, point.z,
                    velocity.x, velocity.y, velocity.z);
            } else {
                DustParticleOptions dust = i % 3 == 0 ? CHARGE_MINT : i % 3 == 1 ? CHARGE_GREEN : CHARGE_GOLD;
                mc.level.addParticle(dust, point.x, point.y, point.z,
                    velocity.x, velocity.y, velocity.z);
            }
        }
    }

    private static void renderArrivalTrail(MultiBufferSource.BufferSource buffers, Matrix4f pose,
                                           Vec3 camera) {
        if (ARRIVAL_TRAIL.size() < 2) return;
        List<TrailSample> samples = new ArrayList<>(ARRIVAL_TRAIL);
        long now = net.minecraft.Util.getMillis();
        long start = Math.max(samples.getFirst().time(), now - TRAIL_WINDOW_MS);
        double duration = now - start;
        if (duration < 40) return;
        VertexConsumer ribbon = buffers.getBuffer(TRAIL_TYPE);

        for (int strand = 0; strand < TRAIL_STRANDS; strand++) {
            Vec3 previous = arrivalRibbonPoint(samples, start, strand);
            double previousT = 0;
            for (int segment = 1; segment <= TRAIL_SEGMENTS; segment++) {
                double t = segment / (double) TRAIL_SEGMENTS;
                Vec3 current = arrivalRibbonPoint(samples, start + duration * t, strand);
                Vec3 tangent = arrivalAt(samples, Math.min(now, start + duration * t + 20))
                    .subtract(arrivalAt(samples, Math.max(start, start + duration * t - 20))).normalize();
                if (tangent.lengthSqr() < 1.0e-8) tangent = new Vec3(0, 0, 1);
                Vec3 right = new Vec3(tangent.z, 0, -tangent.x).normalize();
                if (right.lengthSqr() < 1.0e-8) right = new Vec3(1, 0, 0);
                double oldWidth = trailWidth(previousT, strand);
                double width = trailWidth(t, strand);
                int alpha = (int) (245 * Math.pow(t, .92));
                int color = trailColor(strand);
                vertex(ribbon, pose, previous.subtract(camera).add(right.scale(-oldWidth)),
                    (float) previousT, 0, color, alpha);
                vertex(ribbon, pose, previous.subtract(camera).add(right.scale(oldWidth)),
                    (float) previousT, 1, color, alpha);
                vertex(ribbon, pose, current.subtract(camera).add(right.scale(width)),
                    (float) t, 1, color, alpha);
                vertex(ribbon, pose, current.subtract(camera).add(right.scale(-width)),
                    (float) t, 0, color, alpha);
                previous = current;
                previousT = t;
            }
        }
    }

    private static Vec3 arrivalRibbonPoint(List<TrailSample> samples, double time, int strand) {
        Vec3 center = arrivalAt(samples, time);
        Vec3 tangent = arrivalAt(samples, Math.min(samples.getLast().time(), time + 20))
            .subtract(arrivalAt(samples, Math.max(samples.getFirst().time(), time - 20))).normalize();
        if (tangent.lengthSqr() < 1.0e-8) tangent = new Vec3(0, 0, 1);
        Vec3 right = new Vec3(tangent.z, 0, -tangent.x).normalize();
        if (right.lengthSqr() < 1.0e-8) right = new Vec3(1, 0, 0);
        Vec3 up = tangent.cross(right).normalize();
        double angle = strand * Math.PI * 2 / TRAIL_STRANDS;
        double spread = .12 + .18 * (strand % 2);
        return center.add(right.scale(Math.cos(angle) * spread)).add(up.scale(Math.sin(angle) * spread));
    }

    private static Vec3 arrivalAt(List<TrailSample> samples, double time) {
        TrailSample first = samples.getFirst();
        if (time <= first.time()) return first.position();
        for (int index = 1; index < samples.size(); index++) {
            TrailSample after = samples.get(index);
            if (time > after.time()) continue;
            TrailSample before = samples.get(index - 1);
            double span = Math.max(1, after.time() - before.time());
            return before.position().lerp(after.position(), Mth.clamp((time - before.time()) / span, 0, 1));
        }
        return samples.getLast().position();
    }

    private static double trailWidth(double progress, int strand) {
        return (.12 + .86 * progress) * (strand == 0 ? .84 : .72);
    }

    private static int trailColor(int strand) {
        return switch (strand % TRAIL_STRANDS) {
            case 0 -> 0xFFC4A36C;
            case 1, 4 -> 0xFF718F7D;
            case 2 -> 0xFF486459;
            default -> 0xFF9B7848;
        };
    }

    private static void emitImpactBurst(Minecraft mc) {
        Vec3 center = SelfDeliveryClient.arrivalPositionForEffects().add(0, .85, 0);
        var random = mc.level.random;
        int wave = emittedImpactWaves;
        int fireworks = wave == 0 ? 92 : wave == 1 ? 68 : 54;
        int smoke = wave == 0 ? 84 : wave == 1 ? 66 : 46;
        int sparks = wave == 0 ? 58 : wave == 1 ? 48 : 36;

        for (int i = 0; i < fireworks; i++) {
            Vec3 direction = randomDirection(random);
            double radius = .12 + random.nextDouble() * .42;
            Vec3 point = center.add(direction.scale(radius));
            double speed = .18 + random.nextDouble() * .64;
            mc.level.addParticle(ParticleTypes.FIREWORK, point.x, point.y, point.z,
                direction.x * speed, direction.y * speed, direction.z * speed);
        }
        for (int i = 0; i < smoke; i++) {
            Vec3 direction = randomDirection(random);
            double radius = random.nextDouble() * .34;
            Vec3 point = center.add(direction.scale(radius));
            double speed = .04 + random.nextDouble() * .2;
            mc.level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z,
                direction.x * speed, .035 + Math.abs(direction.y) * speed, direction.z * speed);
        }
        for (int i = 0; i < sparks; i++) {
            Vec3 direction = randomDirection(random);
            double radius = random.nextDouble() * .3;
            Vec3 point = center.add(direction.scale(radius));
            double speed = .2 + random.nextDouble() * .72;
            DustParticleOptions dust = switch (i % 3) {
                case 0 -> BURST_GREEN;
                case 1 -> BURST_GOLD;
                default -> BURST_MINT;
            };
            mc.level.addParticle(dust, point.x, point.y, point.z,
                direction.x * speed, direction.y * speed, direction.z * speed);
            if ((i & 1) == 0) {
                mc.level.addParticle(ParticleTypes.END_ROD, point.x, point.y, point.z,
                    direction.x * speed * .75, direction.y * speed * .75, direction.z * speed * .75);
            }
        }
    }

    private static Vec3 randomDirection(net.minecraft.util.RandomSource random) {
        double vertical = random.nextDouble() * 2 - 1;
        double angle = random.nextDouble() * Math.PI * 2;
        double planar = Math.sqrt(1 - vertical * vertical);
        return new Vec3(planar * Math.cos(angle), vertical, planar * Math.sin(angle));
    }

    private static void renderShockRings(MultiBufferSource buffers, PoseStack pose, Vec3 camera, long elapsed) {
        double progress = SelfDeliveryMotion.shockProgress(SelfDeliveryMotion.CHARGE_MILLIS + elapsed);
        Vec3 origin = SelfDeliveryClient.parcelPosition(SelfDeliveryMotion.CHARGE_MILLIS);
        pose.pushPose();
        pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(SelfDeliveryClient.departureYaw()));
        pose.mulPose(Axis.XP.rotationDegrees(45));
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        Matrix4f matrix = pose.last().pose();
        for (int layer = 0; layer < 3; layer++) {
            double radius = .3 + progress * (2.4 + layer * .34);
            double spin = layer * .14 + elapsed * .0008;
            int color = layer == 1 ? 0x91C5B1 : layer == 2 ? 0x477F70 : 0xD0B276;
            float alpha = (float) ((1 - progress) * (layer == 1 ? .92 : .56));
            for (int step = 0; step < RING_SEGMENTS; step++) {
                double a = spin + Math.PI * 2 * step / RING_SEGMENTS;
                double b = spin + Math.PI * 2 * (step + .76) / RING_SEGMENTS;
                line(lines, matrix, (float) (Math.cos(a) * radius), (float) (Math.sin(a) * radius),
                    0, (float) (Math.cos(b) * radius), (float) (Math.sin(b) * radius), 0, color, alpha);
            }
        }
        pose.popPose();
    }

    private static void renderTrail(MultiBufferSource.BufferSource buffers, Matrix4f pose, Vec3 camera, long age) {
        double end = Math.max(SelfDeliveryMotion.CHARGE_MILLIS, age);
        double start = Math.max(SelfDeliveryMotion.CHARGE_MILLIS, end - TRAIL_WINDOW_MS);
        double length = Math.max(1, end - start);
        Vec3 forward = SelfDeliveryMotion.departureDirection(SelfDeliveryClient.departureYaw());
        Vec3 right = new Vec3(forward.z, 0, -forward.x).normalize();
        Vec3 up = forward.cross(right).normalize();
        VertexConsumer ribbon = buffers.getBuffer(TRAIL_TYPE);

        for (int strand = 0; strand < TRAIL_STRANDS; strand++) {
            Vec3 previous = trailPosition(start, strand, right, up);
            double previousT = 0;
            for (int segment = 1; segment <= TRAIL_SEGMENTS; segment++) {
                double t = segment / (double) TRAIL_SEGMENTS;
                Vec3 current = trailPosition(start + length * t, strand, right, up);
                double oldWidth = trailWidth(previousT, strand);
                double width = trailWidth(t, strand);
                int alpha = (int) (245 * Math.pow(t, 1.15));
                int color = trailColor(strand);
                vertex(ribbon, pose, previous.subtract(camera).add(right.scale(-oldWidth)),
                    (float) previousT, 0, color, alpha);
                vertex(ribbon, pose, previous.subtract(camera).add(right.scale(oldWidth)),
                    (float) previousT, 1, color, alpha);
                vertex(ribbon, pose, current.subtract(camera).add(right.scale(width)),
                    (float) t, 1, color, alpha);
                vertex(ribbon, pose, current.subtract(camera).add(right.scale(-width)),
                    (float) t, 0, color, alpha);
                previous = current;
                previousT = t;
            }
        }
    }

    private static Vec3 trailPosition(double millis, int strand, Vec3 right, Vec3 up) {
        Vec3 parcel = SelfDeliveryClient.parcelPosition(millis);
        double distance = .42 + strand * .15;
        double angle = strand * Math.PI * 2 / TRAIL_STRANDS + millis * .003;
        double sway = Math.sin(millis * .027 + strand * 2.1) * .09;
        return parcel.subtract(SelfDeliveryMotion.departureDirection(SelfDeliveryClient.departureYaw())
                .scale(distance))
            .add(right.scale(Math.cos(angle) * sway))
            .add(up.scale(Math.sin(angle) * sway));
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 point, float u, int v,
                               int rgb, int alpha) {
        out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
            .setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, alpha)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(LightTexture.FULL_BRIGHT)
            .setNormal(0, 1, 0);
    }

    private static void line(VertexConsumer out, Matrix4f pose, float x1, float y1, float z1,
                             float x2, float y2, float z2, int rgb, float alpha) {
        int a = Mth.clamp((int) (255 * alpha), 0, 255);
        out.addVertex(pose, x1, y1, z1).setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a)
            .setNormal(x2 - x1, y2 - y1, z2 - z1);
        out.addVertex(pose, x2, y2, z2).setColor((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, a)
            .setNormal(x2 - x1, y2 - y1, z2 - z1);
    }

    private record TrailSample(long time, Vec3 position) {}
}
