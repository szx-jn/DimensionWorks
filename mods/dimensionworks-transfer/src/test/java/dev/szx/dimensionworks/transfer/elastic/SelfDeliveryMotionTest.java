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
        assertEquals(900, SelfDeliveryMotion.CHARGE_MILLIS);
        assertEquals(1, SelfDeliveryMotion.chargeProgress(SelfDeliveryMotion.CHARGE_MILLIS), 1e-8);
        assertEquals(0, SelfDeliveryMotion.launchProgress(SelfDeliveryMotion.CHARGE_MILLIS), 1e-8);
        assertEquals(0, SelfDeliveryMotion.shockProgress(SelfDeliveryMotion.CHARGE_MILLIS), 1e-8);
        assertTrue(SelfDeliveryMotion.parcelScale(SelfDeliveryMotion.CHARGE_MILLIS).y < 1,
            "The package should visibly compress before the shot");
        assertTrue(SelfDeliveryMotion.parcelScale(SelfDeliveryMotion.CHARGE_MILLIS + 100).y > 1,
            "The package should snap into an elongated elastic recoil");
        Vec3 launched = SelfDeliveryMotion.departure(anchor, yaw, SelfDeliveryMotion.DEPARTURE_MILLIS);
        assertEquals(SelfDeliveryMotion.DEPARTURE_DISTANCE, launched.distanceTo(anchor.add(0, .4, 0)), 1e-5);
        assertEquals(launched, SelfDeliveryMotion.departure(anchor, yaw, 3_500));
        assertEquals(1, SelfDeliveryMotion.launchProgress(3_500), 1e-8);
    }

    @Test
    void sideCameraDeceleratesToAStopAndTheApproachStartsAtSixtyDegrees() {
        Vec3 anchor = new Vec3(0, 120, 0);
        Vec3 movingCamera = SelfDeliveryMotion.camera(anchor, 0, 1_500);
        Vec3 stoppedCamera = SelfDeliveryMotion.camera(anchor, 0, 3_000);
        assertTrue(movingCamera.distanceTo(stoppedCamera) > .1);
        assertEquals(stoppedCamera, SelfDeliveryMotion.camera(anchor, 0, 4_000));
        assertEquals(3.15, SelfDeliveryMotion.camera(anchor, 0, 900)
            .distanceTo(SelfDeliveryMotion.departure(anchor, 0, 900)), .03);

        Vec3 recipient = new Vec3(30, 64, 10);
        Vec3 start = SelfDeliveryMotion.arrivalStart(recipient, 90);
        Vec3 delta = recipient.subtract(start);
        assertEquals(16, delta.length(), 1e-8);
        assertEquals(60, -Math.toDegrees(Math.asin(delta.y / delta.length())), 1e-8);
        assertTrue(SelfDeliveryMotion.arrivalCamera(start, delta.normalize()).distanceTo(start) < 3.3,
            "The third-person arrival camera must stay close behind the tracked parcel");
        assertEquals(1_200, SelfDeliveryMotion.IMPACT_MILLIS,
            "The impact burst must finish before the camera changes to first person");
        assertEquals(recipient.subtract(Vec3.directionFromRotation(0, 90).scale(.72)),
            SelfDeliveryMotion.arrivalGoal(recipient, 90));
    }

    @Test
    void packageContactStartsAtTheRenderedPackageShellRatherThanThePlayerHitbox() {
        var recipient = new net.minecraft.world.phys.AABB(-.3, 0, -.3, .3, 1.8, .3);
        var packageAtContact = new net.minecraft.world.phys.AABB(-.3, 0, .42, .3, 1.8, 1.02);
        var packageBeforeContact = new net.minecraft.world.phys.AABB(-.3, 0, .6, .3, 1.8, 1.2);

        assertTrue(SelfDeliveryMotion.packageTouchesRecipient(packageAtContact, recipient),
            "The larger package shell should unpack on first contact");
        assertTrue(!SelfDeliveryMotion.packageTouchesRecipient(packageBeforeContact, recipient),
            "The package must remain closed while a visible gap remains");
    }

    @Test
    void arrivalContinuesFromParcelAndReaimsAtTheRecipientsLatestPosition() {
        Vec3 parcel = new Vec3(0, 80, 0);
        Vec3 firstGoal = SelfDeliveryMotion.arrivalGoal(new Vec3(0, 64, 20), 0);
        Vec3 firstStep = SelfDeliveryMotion.trackArrival(parcel, firstGoal, 20);
        assertEquals(1.4, firstStep.distanceTo(parcel), 1e-8);

        Vec3 movedGoal = SelfDeliveryMotion.arrivalGoal(new Vec3(8, 64, 17), 90);
        Vec3 nextStep = SelfDeliveryMotion.trackArrival(firstStep, movedGoal, 21);
        assertTrue(nextStep.distanceTo(movedGoal) < firstStep.distanceTo(movedGoal),
            "Each step must aim at the recipient's latest position");
        assertTrue(nextStep.distanceTo(firstStep) <= SelfDeliveryMotion.ARRIVAL_MAX_SPEED,
            "The tracking step must remain bounded");
        assertEquals(movedGoal, SelfDeliveryMotion.trackArrival(movedGoal, movedGoal, 21));
    }
}
