package dev.szx.dimensionworks.transfer.client;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FusionMotionTest {
    private final FusionMotion motion = new FusionMotion(Vec3.ZERO, new Vec3(0, 2, 3));

    @Test
    void pairedSparksSeparateAndKeepTheCameraOnTheirSharedPath() {
        double at = FusionMotion.HIT + .12;
        Vec3 gold = motion.spark(at, 1);
        Vec3 violet = motion.spark(at, -1);

        assertTrue(gold.distanceTo(violet) > .35);
        assertTrue(motion.axis(6.4).y > motion.axis(3).y + 40);
        Vec3 midpoint = gold.add(violet).scale(.5);
        assertTrue(midpoint.distanceTo(motion.axis(at)) < 1.0e-6);
    }

    @Test
    void stormCodaReturnsTheCameraToTheStationWithoutChangingTheFlightTrack() {
        assertEquals(motion.eye(FusionMotion.HOLD), motion.eye(8.8));
        assertTrue(motion.target(8.8).y > motion.target(FusionMotion.HOLD).y + 10);
        assertTrue(motion.eye(9.2).y < motion.eye(FusionMotion.HOLD).y - 30);
    }
}
