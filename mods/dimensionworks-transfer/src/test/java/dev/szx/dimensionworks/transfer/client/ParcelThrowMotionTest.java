package dev.szx.dimensionworks.transfer.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class ParcelThrowMotionTest {
    private static final double RELEASE = ParcelThrowRules.WINDUP;
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    @Test
    void carriesOverheadThroughTheBackbendAndSettlesAfterTheSnap() {
        var draw = ParcelThrowMotion.pose(RELEASE - 4);
        assertEquals(-60, draw.waist());
        assertEquals(-60, draw.handAngle() - draw.arm());
        assertTrue(ParcelThrowMotion.pose(6).grip().y < -8, "The supported package is above the head");
        assertTrue(draw.grip().z > 0, "The hands carry the package back with the upper body");
        assertEquals(0, ParcelThrowMotion.pose(RELEASE).waist());
        assertTrue(ParcelThrowMotion.pose(RELEASE + 2).waist() > 8);
        assertTrue(ParcelThrowMotion.pose(RELEASE + 6).waist() < -3);
        assertEquals(0, ParcelThrowMotion.pose(RELEASE + 13).waist(), 1.0e-6);
    }

    @Test
    void flightStartsAtTheHandPositionWithoutJumpingOrChangingOrientation() {
        double before = RELEASE - 1.0e-5;
        Vec3 held = ParcelThrowMotion.parcel(before, Vec3.ZERO, FORWARD, 1);
        Vec3 launched = ParcelThrowMotion.parcel(RELEASE, Vec3.ZERO, FORWARD, 1);
        assertTrue(held.distanceTo(launched) < 1.0e-4);
        assertEquals(ParcelThrowMotion.parcelPitch(before), ParcelThrowMotion.parcelPitch(RELEASE), .001);
        assertTrue(ParcelThrowMotion.parcel(RELEASE + 1, Vec3.ZERO, FORWARD, 1).z - launched.z > .8);
    }

    @Test
    void parcelFrontTracksTheThrowerRatherThanTheCameraOrFlightPitch() {
        Vec3 modelNorth = new Vec3(0, 0, -1);
        for (float yaw : new float[] {0, 90, 180, 270, 42}) {
            Vec3 forward = Vec3.directionFromRotation(0, yaw);
            float modelYaw = (float) Math.toRadians(ParcelThrowMotion.modelYaw(forward));
            for (int tick = 0; tick <= ParcelThrowRules.ARRIVAL; tick++) {
                float pitch = (float) Math.toRadians(ParcelThrowMotion.parcelPitch(tick));
                Vec3 front = modelNorth.xRot(pitch).yRot(modelYaw);
                assertTrue(front.multiply(1, 0, 1).normalize().dot(forward) > .9999);
            }
        }
    }

    @Test
    void cameraPullsOutLeftForwardAndTurnsWithoutShowingTheFlightEndpoint() {
        var windup = ParcelThrowMotion.shot(RELEASE, Vec3.ZERO, FORWARD);
        var earlyFlight = ParcelThrowMotion.shot(RELEASE + 6, Vec3.ZERO, FORWARD);
        assertTrue(earlyFlight.eye().length() > windup.eye().length());
        assertTrue(earlyFlight.eye().x > windup.eye().x && earlyFlight.eye().z > windup.eye().z);
        Vec3 earlyLook = earlyFlight.focus().subtract(earlyFlight.eye()).normalize();
        Vec3 earlyParcel = ParcelThrowMotion.parcel(RELEASE + 6, Vec3.ZERO, FORWARD, 1);
        assertTrue(new Vec3(0, 1, 0).subtract(earlyFlight.eye()).normalize().dot(earlyLook) > .7);
        assertTrue(earlyParcel.subtract(earlyFlight.eye()).normalize().dot(earlyLook) > .7);

        for (int tick = ParcelThrowRules.ARRIVAL - 5; tick <= ParcelThrowRules.ARRIVAL; tick++) {
            var shot = ParcelThrowMotion.shot(tick, Vec3.ZERO, FORWARD);
            Vec3 look = shot.focus().subtract(shot.eye()).normalize();
            Vec3 parcel = ParcelThrowMotion.parcel(tick, Vec3.ZERO, FORWARD, 1);
            assertTrue(parcel.subtract(shot.eye()).dot(look) < -4,
                "The parcel must be behind the camera plane well before removal, regardless of FOV");
        }
    }
}
