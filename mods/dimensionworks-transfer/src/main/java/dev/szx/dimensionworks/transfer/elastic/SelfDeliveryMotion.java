package dev.szx.dimensionworks.transfer.elastic;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pure, shared geometry. Time is milliseconds, independent of render rate. */
public final class SelfDeliveryMotion {
    public static final int COLOR = 0x79CF59;
    public static final int DEPARTURE_MILLIS = 3_000;
    public static final int CHARGE_MILLIS = 900;
    public static final int ARRIVAL_TICKS = 30;
    public static final int IMPACT_MILLIS = 1_200;
    public static final double HEIGHT = 300;
    public static final double DEPARTURE_DISTANCE = 140;
    public static final double ARRIVAL_MAX_SPEED = 1.4;
    public static final double ARRIVAL_REACHED_DISTANCE = .18;
    private static final double PARCEL_CONTACT_PADDING = .2;
    private static final double RECOIL = .62;
    private static final double FOLLOW_END = .16;
    private static final double BRAKE_DURATION = .38;

    private SelfDeliveryMotion() {}

    public static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static Vec3 departureDirection(float yaw) {
        return Vec3.directionFromRotation(-45, yaw);
    }

    public static double chargeProgress(double millis) {
        return smooth(millis / CHARGE_MILLIS);
    }

    public static double launchProgress(double millis) {
        return Math.clamp((millis - CHARGE_MILLIS) / (DEPARTURE_MILLIS - CHARGE_MILLIS), 0, 1);
    }

    /** A heavy release has a finite initial kick, then keeps accelerating along the same 45° line. */
    public static Vec3 departure(Vec3 anchor, float yaw, double millis) {
        double t = launchProgress(millis);
        double distance = millis < CHARGE_MILLIS
            ? -RECOIL * chargeProgress(millis)
            : -RECOIL + (DEPARTURE_DISTANCE + RECOIL) * (.2 * t + .8 * t * t);
        return anchor.add(0, .4, 0).add(departureDirection(yaw).scale(distance));
    }

    /** Wide, heavy compression before launch, followed by one fast elastic overshoot. */
    public static Vec3 parcelScale(double millis) {
        if (millis < CHARGE_MILLIS) {
            double compression = chargeProgress(millis);
            return new Vec3(1 + .32 * compression, 1 - .52 * compression, 1 + .32 * compression);
        }
        double release = Math.max(0, millis - CHARGE_MILLIS);
        double squash = Math.exp(-release / 160) * Math.cos(release / 50);
        double stretch = Math.exp(-release / 300) * Math.sin(Math.min(Math.PI, release / 90));
        return new Vec3(1 + .32 * squash - .1 * stretch, 1 - .52 * squash + .4 * stretch, 1 + .32 * squash);
    }

    /** The shock wave lasts only 440 ms and cannot repeat while the player is held in place. */
    public static double shockProgress(double millis) {
        return Math.clamp((millis - CHARGE_MILLIS) / 440, 0, 1);
    }

    /** Track first, then integrate a smooth velocity decay to a full stop. Never pan after stopping. */
    public static Vec3 camera(Vec3 anchor, float yaw, double millis) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(forward.z, 0, -forward.x);
        double release = millis - CHARGE_MILLIS;
        double punch = release >= 0 && release <= 330
            ? Math.sin(release * .025) * Math.exp(-release / 95) * .18 : 0;
        double tension = millis < CHARGE_MILLIS
            ? Math.sin(millis * .062) * .015 * chargeProgress(millis) : 0;
        return departureCameraFocus(anchor, yaw, millis)
            .add(right.scale(2.6)).add(forward.scale(-.8))
            .add(0, -Math.sqrt(7.4) * Math.tan(Math.toRadians(30)), 0)
            .add(right.scale(punch + tension)).add(0, -punch * .35, 0);
    }

    public static Vec3 departureCameraFocus(Vec3 anchor, float yaw, double millis) {
        double recoil = RECOIL * chargeProgress(millis);
        return anchor.add(0, .4, 0)
            .add(departureDirection(yaw).scale(cameraFollow(millis) - recoil));
    }

    private static double cameraFollow(double millis) {
        double t = launchProgress(millis);
        if (t <= FOLLOW_END) {
            return (DEPARTURE_DISTANCE + RECOIL) * (.2 * t + .8 * t * t);
        }
        double u = Math.clamp((t - FOLLOW_END) / BRAKE_DURATION, 0, 1);
        double initial = (DEPARTURE_DISTANCE + RECOIL)
            * (.2 * FOLLOW_END + .8 * FOLLOW_END * FOLLOW_END);
        double speed = (DEPARTURE_DISTANCE + RECOIL) * (.2 + 1.6 * FOLLOW_END);
        return initial + speed * BRAKE_DURATION * (u - u * u * u + .5 * u * u * u * u);
    }

    /** Behind the recipient, 60 degrees above the horizontal; 16 blocks from the impact point. */
    public static Vec3 arrivalStart(Vec3 recipient, float yaw) {
        return recipient.subtract(Vec3.directionFromRotation(0, yaw).scale(8))
            .add(0, 8 * Math.sqrt(3), 0);
    }

    public static Vec3 arrivalGoal(Vec3 recipient, float yaw) {
        return recipient.subtract(Vec3.directionFromRotation(0, yaw).scale(.72));
    }

    /** The package shell is wider than the packed player's collision box. */
    public static boolean packageTouchesRecipient(AABB packedPlayerBounds, AABB recipientBounds) {
        return packedPlayerBounds.inflate(PARCEL_CONTACT_PADDING, 0, PARCEL_CONTACT_PADDING)
            .intersects(recipientBounds);
    }

    /** Re-aim from the current parcel, never from a launch point attached to a moving recipient. */
    public static Vec3 trackArrival(Vec3 current, Vec3 goal, double ageTicks) {
        Vec3 delta = goal.subtract(current);
        double distance = delta.length();
        if (distance <= ARRIVAL_REACHED_DISTANCE) return goal;
        double speed = .25 + (ARRIVAL_MAX_SPEED - .25) * smooth(ageTicks / (ARRIVAL_TICKS * .6));
        // Keep the last samples small enough for a clean camera hand-off on contact.
        double step = Math.min(speed, distance * .45);
        return current.add(delta.scale(step / distance));
    }

    public static Vec3 arrivalCamera(Vec3 parcel, Vec3 direction) {
        Vec3 right = new Vec3(direction.z, 0, -direction.x).normalize();
        return parcel.subtract(direction.scale(2.6)).add(right.scale(.4)).add(0, .65, 0);
    }
}
