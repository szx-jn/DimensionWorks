package dev.szx.dimensionworks.transfer.client;

import net.minecraft.world.phys.Vec3;

/** 以传送带北端为基准，向南穿过吊架下方，越过断轨后转向天空。 */
record FusionMotion(Vec3 feet, Vec3 belt) {
    static final double LEAP = 1.05, HIT = 1.88, HOLD = 6.54, CUT = 9.05, STRIKE = 10.1;

    static double ease(double t, double from, double to) {
        double n = Math.clamp((t - from) / (to - from), 0, 1);
        return n * n * (3 - 2 * n);
    }

    Vec3 chest() { return feet.add(0, 1.27, 0); }

    Vec3 box(double t) {
        Vec3 lip = belt.add(0, .7, 0);
        if (t < LEAP) {
            double run = t / LEAP;
            return lip.add(0, .04 * run * Math.abs(Math.sin(t * 24)), 3 * (1 - run * run * run));
        }
        double u = Math.clamp((t - LEAP) / (HIT - LEAP), 0, 1);
        return lip.lerp(feet.add(0, 2.07, .12), u).add(0, 4.55 * u * (1 - u), 0);
    }

    Vec3 axis(double t) {
        Vec3 launch = chest().add(0, .76, 1.18);
        if (t < 3.17) return chest().lerp(launch, ease(t, HIT, 3.17));
        Vec3 bridge = belt.add(0, 2.05, 12);
        double rise = Math.max(0, Math.min(t, HOLD) - 4.85);
        double climb = 27 * rise * rise + 9 * Math.max(0, t - HOLD);
        return launch.lerp(bridge, ease(t, 3.17, 5.08)).add(0, climb, 16 * ease(t, 4.85, 7.5));
    }

    Vec3 spark(double t, int side) {
        double angle = 1.32 + (t - HIT) * 5.6;
        double turn = Math.PI * .5 * ease(t, 4.61, 5.26);
        double radius = side * ease(t, HIT, HIT + .24) * (.43 + .22 * ease(t, 3, 4) + .54 * ease(t, 4.8, 6));
        double offset = radius * Math.sin(angle);
        return axis(t).add(radius * Math.cos(angle), offset * Math.cos(turn), -offset * Math.sin(turn));
    }

    Vec3 eye(double t) {
        if (t >= CUT) return belt.add(11, 6.8, 24 - 3 * ease(t, CUT, 12));
        Vec3 side = feet.add(3.22, 2.13, 2.61).lerp(feet.add(2.57, 1.55, .49), ease(t, .35, 2.24));
        double up = ease(t, 4.46, 5.41);
        Vec3 chase = axis(Math.min(t, HOLD)).add(1.07 * (1 - up), .12 - 4.55 * up, -3.65 + 3.02 * up);
        return side.lerp(chase, ease(t, 2.65, 4.25));
    }

    Vec3 target(double t) {
        if (t >= CUT) return belt.add(0, 4.2, 9);
        Vec3 focus = chest().lerp(box(t), .57 - .36 * ease(t, .7, HIT));
        Vec3 view = focus.add(0, -.52, -.37).lerp(focus, 1 - ease(t, HIT, 2.49))
            .lerp(axis(Math.min(t, HOLD)), ease(t, 2.48, 3.61));
        return view.lerp(axis(Math.min(t, 8.88)), ease(t, HOLD, 8.88));
    }
}
