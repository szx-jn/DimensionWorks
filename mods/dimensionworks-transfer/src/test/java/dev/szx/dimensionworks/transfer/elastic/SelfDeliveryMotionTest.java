package dev.szx.dimensionworks.transfer.elastic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class SelfDeliveryMotionTest {
    @Test
    void departureTakesThreeSecondsAndLeavesTheParcelToFlyOut() {
        Vec3 anchor = new Vec3(12, 80, -4);
        float yaw = 25;

        assertEquals(anchor.add(0, .4, 0), SelfDeliveryMotion.departure(anchor, yaw, 0));
        assertEquals(SelfDeliveryMotion.CHARGE_MILLIS, 650);
        Vec3 launched = SelfDeliveryMotion.departure(anchor, yaw, SelfDeliveryMotion.DEPARTURE_MILLIS);
        assertEquals(90, launched.distanceTo(anchor.add(0, .4, 0)), 1e-5);
        assertEquals(launched, SelfDeliveryMotion.departure(anchor, yaw, 3_500));
    }

    @Test
    void sideCameraDeceleratesToAStopAndTheApproachStartsAtSixtyDegrees() {
        Vec3 anchor = new Vec3(0, 120, 0);
        Vec3 movingCamera = SelfDeliveryMotion.camera(anchor, 0, 1_500);
        Vec3 stoppedCamera = SelfDeliveryMotion.camera(anchor, 0, 3_000);
        assertTrue(movingCamera.distanceTo(stoppedCamera) > .1);
        assertEquals(stoppedCamera, SelfDeliveryMotion.camera(anchor, 0, 4_000));

        Vec3 recipient = new Vec3(30, 64, 10);
        Vec3 start = SelfDeliveryMotion.arrivalStart(recipient, 90);
        Vec3 delta = recipient.subtract(start);
        assertEquals(16, delta.length(), 1e-8);
        assertEquals(60, -Math.toDegrees(Math.asin(delta.y / delta.length())), 1e-8);
        assertEquals(recipient, SelfDeliveryMotion.arrival(start, recipient, 1));
    }
}
