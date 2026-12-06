package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.world.phys.Vec3;

/** The actor, parcel and camera use the same release frame and throw direction. */
final class ParcelThrowMotion {
    static final float PLAYER_MODEL_SCALE = .9375f;
    private static final double RELEASE = ParcelThrowRules.WINDUP;
    private static final double SNAP = RELEASE - 4;
    private static final Pose RELEASE_POSE = new Pose(0, -135, 0);

    private ParcelThrowMotion() {}

    static Pose pose(double age) {
        if (age < SNAP) {
            return new Pose(-60 * smooth((age - 1) / 14), lerp(-162, -174, smooth(age / 6)), 0);
        }
        if (age < RELEASE) {
            double t = (age - SNAP) / (RELEASE - SNAP);
            double spring = t * t * (1.65 - .65 * t);
            return new Pose(lerp(-60, 0, spring), lerp(-174, RELEASE_POSE.arm, smooth(t)), 0);
        }
        double t = age - RELEASE;
        double settling = smooth(t / 13);
        double bounce = 24 * (1 - settling) * Math.sin(t * .84) * Math.exp(-t / 6);
        return new Pose(bounce, lerp(RELEASE_POSE.arm, 0, settling), 2 * settling);
    }

    static Vec3 parcel(double age, Vec3 origin, Vec3 forward, double playerScale) {
        Vec3 grip = (age < RELEASE ? pose(age) : RELEASE_POSE).grip();
        double scale = playerScale * PLAYER_MODEL_SCALE;
        double flight = Math.clamp((age - RELEASE) / ParcelThrowRules.FLIGHT, 0, 1);
        double arc = flight * (4.2 * (1 - flight) - .4);
        return origin.add(0, (1.501 - grip.y / 16) * scale + arc, 0)
            .add(forward.scale(ParcelThrowRules.distance(age) - grip.z * scale / 16));
    }

    static float parcelPitch(double age) {
        return age < RELEASE ? (float) (pose(age).handAngle() + 180)
            : (float) lerp(RELEASE_POSE.handAngle() + 180, 0, smooth((age - RELEASE) / 8));
    }

    static float modelYaw(Vec3 forward) {
        // Both models face north in model space.
        return 180 - (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
    }

    static Shot shot(double age, Vec3 origin, Vec3 forward) {
        double dolly = smooth((age - RELEASE) / 9);
        double distance = ParcelThrowRules.distance(age);
        Vec3 left = new Vec3(forward.z, 0, -forward.x);
        Vec3 eye = origin.add(left.scale(lerp(4.4, 7.3, dolly)))
            .add(forward.scale(lerp(2, 8.2, dolly))).add(0, lerp(1.72, 2.65, dolly), 0);
        // Lead the parcel without chasing it; it leaves the frame before the recipient cut.
        Vec3 focus = origin.add(forward.scale(lerp(.2, 1.65 + 3.2 * distance / (10 + distance), dolly)))
            .add(0, lerp(1.26, 1.53, dolly), 0);
        return new Shot(eye, focus);
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }

    record Shot(Vec3 eye, Vec3 focus) {}

    record Pose(double waist, double arm, double shoulderY) {
        double handAngle() { return waist + arm; }

        Vec3 upperBody(double y) {
            double radians = Math.toRadians(waist);
            return new Vec3(0, 12 + (y - 12) * Math.cos(radians), (y - 12) * Math.sin(radians));
        }

        Vec3 grip() {
            double radians = Math.toRadians(handAngle());
            // The hands support the lower edges of the box, rather than piercing its center.
            return upperBody(shoulderY).add(0, 12.65 * Math.cos(radians), 12.65 * Math.sin(radians));
        }
    }
}
