package dev.szx.dimensionworks.transfer.flight;

/** Shared timing for the networked cabin and the client-only camera flight. */
public final class FlightMotion {
    public static final int DOCK = 14;
    public static final int EJECT = 10;
    public static final int CHARGE = 20;
    public static final int ASCENT = 42;
    public static final int ASCENT_END = CHARGE + ASCENT;
    public static final int DEPARTURE = ASCENT_END + 4;
    public static final int DESCENT = 42;
    public static final int SETTLE = 16;
    public static final double HEIGHT = 192;

    private FlightMotion() {}

    public static double progress(double time, double duration) {
        return Math.clamp(time / duration, 0, 1);
    }

    public static double smooth(double fraction) {
        return fraction * fraction * (3 - 2 * fraction);
    }

    public static double accelerate(double fraction) {
        return fraction * fraction * fraction;
    }

    public static double fadeToBlack(double tick, int end) {
        return smooth(progress(tick - (end - 14), 14));
    }
}
