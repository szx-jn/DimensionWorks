package dev.szx.dimensionworks.transfer.elastic;

import net.minecraft.world.phys.Vec3;

/** Pure, shared geometry. Time is milliseconds, independent of render rate. */
public final class SelfDeliveryMotion {
    public static final int COLOR = 0x79CF59;
    public static final int DEPARTURE_MILLIS = 3_000;
    public static final int CHARGE_MILLIS = 650;
    public static final int ARRIVAL_TICKS = 30;
    public static final double HEIGHT = 300;
    private static final double SQRT_HALF = Math.sqrt(.5);

    private SelfDeliveryMotion() {}

    public static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static Vec3 departureDirection(float yaw) {
        return Vec3.directionFromRotation(-45, yaw);
    }

    public static Vec3 departure(Vec3 anchor, float yaw, double millis) {
        double t = Math.clamp((millis - CHARGE_MILLIS) / (DEPARTURE_MILLIS - CHARGE_MILLIS), 0, 1);
        double recoil = millis < CHARGE_MILLIS ? -.35 * smooth(millis / CHARGE_MILLIS) : 0;
        return anchor.add(0, .4, 0).add(departureDirection(yaw).scale(recoil + 90 * t * t));
    }

    /** Track first, then integrate a smooth velocity decay to a full stop. Never pan after stopping. */
    public static Vec3 camera(Vec3 anchor, float yaw, double millis) {
        double t = Math.clamp((millis - CHARGE_MILLIS) / (DEPARTURE_MILLIS - CHARGE_MILLIS), 0, 1);
        double follow;
        if (t <= .18) {
            follow = 90 * t * t;
        } else {
            double u = Math.clamp((t - .18) / .42, 0, 1);
            follow = 90 * .18 * .18 + 180 * .18 * .42 * (u - u * u * u + .5 * u * u * u * u);
        }
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(forward.z, 0, -forward.x);
        return anchor.add(right.scale(8)).add(forward.scale(-2))
            .add(0, .4 - Math.sqrt(68) * Math.tan(Math.toRadians(30)), 0)
            .add(departureDirection(yaw).scale(follow));
    }

    /** Behind the recipient, 60 degrees above the horizontal; 16 blocks from the impact point. */
    public static Vec3 arrivalStart(Vec3 recipient, float yaw) {
        return recipient.subtract(Vec3.directionFromRotation(0, yaw).scale(8))
            .add(0, 8 * Math.sqrt(3), 0);
    }

    public static Vec3 arrival(Vec3 start, Vec3 recipient, double progress) {
        return start.lerp(recipient, smooth(progress));
    }
}
