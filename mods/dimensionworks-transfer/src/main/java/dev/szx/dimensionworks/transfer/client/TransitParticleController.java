package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Vector3f;

/** Emits local dust and electrical sparks along the world-space orb and its rift aperture. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransitParticleController {
    private static final DustParticleOptions ORB_SPARK = new DustParticleOptions(new Vector3f(0.24f, 0.88f, 1.0f), 0.48f);
    private static final DustParticleOptions RIFT_SPARK = new DustParticleOptions(new Vector3f(0.57f, 0.32f, 1.0f), 0.55f);

    private TransitParticleController() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (client.level == null || !TransitSequence.flightActive()) return;

        long elapsed = TransitSequence.flightElapsedMillis();
        Vec3 orb = TransitSequence.orbPosition(0);
        if (orb == null) return;
        emitChargeHalo(client, orb, elapsed);
        emitOrbWake(client, elapsed);
        emitPortalSparks(client, elapsed);
    }

    private static void emitChargeHalo(Minecraft client, Vec3 orb, long elapsed) {
        if (elapsed >= FlightMotion.ORB_CHARGE_MILLIS) return;
        double charge = FlightMotion.chargeProgress(elapsed);
        double phase = elapsed * 0.018;
        double radius = 0.25 + charge * 0.5;
        for (int i = 0; i < 4; i++) {
            double angle = phase + Math.PI * 0.5 * i;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            client.level.addParticle(ORB_SPARK, orb.x + x, orb.y + Math.sin(phase * 1.7 + i) * 0.16,
                orb.z + z, -x * 0.025, 0.015, -z * 0.025);
        }
        if ((client.level.getGameTime() & 1) == 0) {
            client.level.addParticle(ParticleTypes.ELECTRIC_SPARK, orb.x, orb.y, orb.z, 0, 0.025, 0);
        }
    }

    private static void emitOrbWake(Minecraft client, long elapsed) {
        if (elapsed < FlightMotion.ORB_CHARGE_MILLIS) return;
        for (int i = 1; i <= 4; i++) {
            long sampleTime = Math.max(FlightMotion.ORB_CHARGE_MILLIS, elapsed - i * 80L);
            Vec3 point = TransitSequence.orbPositionAtFlightElapsed(sampleTime);
            double angle = elapsed * 0.009 + i * 2.399;
            double spread = 0.12 + i * 0.045;
            client.level.addParticle(ORB_SPARK,
                point.x + Math.cos(angle) * spread, point.y, point.z + Math.sin(angle) * spread,
                -Math.cos(angle) * 0.015, -0.025, -Math.sin(angle) * 0.015);
        }
    }

    private static void emitPortalSparks(Minecraft client, long elapsed) {
        double opening = TransitSequence.portalOpenProgress();
        if (opening < 0.1) return;
        Vec3 center = TransitSequence.portalCenter();
        double phase = elapsed * 0.014;
        for (int i = 0; i < 4; i++) {
            double angle = phase + Math.PI * 0.5 * i;
            double radius = 11.8 + 0.35 * Math.sin(phase * 1.8 + i);
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            client.level.addParticle(RIFT_SPARK, center.x + x, center.y + 0.08 * Math.sin(phase + i), center.z + z,
                -Math.sin(angle) * 0.08, 0.005, Math.cos(angle) * 0.08);
            if ((i & 1) == 0) {
                client.level.addParticle(ParticleTypes.ELECTRIC_SPARK, center.x + x, center.y, center.z + z,
                    -Math.sin(angle) * 0.06, 0, Math.cos(angle) * 0.06);
            }
        }
    }
}
