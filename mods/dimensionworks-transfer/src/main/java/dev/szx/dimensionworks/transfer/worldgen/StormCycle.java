package dev.szx.dimensionworks.transfer.worldgen;

public final class StormCycle {
    public static final int FLIGHT_MS = 8_000;
    static final int OPENING_MS = 80_000;
    static final int HOUR_MS = 3_600_000;
    static final int MIN_SECONDS = 60, MAX_SECONDS = 1200;
    public static final int RADIUS = 160;

    private StormCycle() {}

    static long nextHour(long due, long now) {
        return due + ((now - due) / HOUR_MS + 1) * HOUR_MS;
    }

    public static double strength(long elapsed, long remaining, double distance) {
        return smooth(Math.min(elapsed, remaining) / 5000.0) * smooth((RADIUS - distance) / 64.0);
    }

    private static double smooth(double value) {
        double t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
