package dev.szx.dimensionworks.transfer.delivery;

/** Pure timing and address rules, shared by server authority and client presentation. */
public final class ParcelThrowRules {
    // The pinned Create's native throw first reaches its 0.1 release threshold at three ticks.
    public static final int MIN_CHARGE = 3;
    public static final int FULL = 40;
    public static final int OVERCHARGE = 60;
    public static final int WINDUP = 20;
    public static final int FLIGHT = 30;
    public static final int HOVER = 20;
    public static final int ARRIVAL = WINDUP + FLIGHT;
    public static final int COMPLETE = ARRIVAL + HOVER;
    public static final double DISTANCE = 60;

    private ParcelThrowRules() {}

    public static boolean canThrow(int ticks) { return ticks >= MIN_CHARGE; }

    public static boolean matches(String address, String name) {
        return address.startsWith("@") && address.length() > 1 && address.substring(1).equals(name);
    }

    public static double distance(double age) {
        double progress = Math.clamp((age - WINDUP) / FLIGHT, 0, 1);
        return DISTANCE * progress * progress;
    }

    public static double cameraDistance(double age) {
        // The camera starts behind the windup shot and keeps a growing lag during flight.
        double progress = Math.clamp((age - WINDUP) / FLIGHT, 0, 1);
        return -4 + 48 * progress * progress;
    }
}
