package dev.szx.dimensionworks.transfer.delivery;

/** Pure timing and address rules, shared by server authority and client presentation. */
public final class ParcelThrowRules {
    public static final int FULL = 40;
    public static final int OVERCHARGE = 60;
    public static final int WINDUP = 20;
    public static final int FLIGHT = 30;
    public static final int ARRIVAL = WINDUP + FLIGHT;
    static final int PURSUIT_TIMEOUT = 200;
    public static final double DISTANCE = 60;
    public static final float ARRIVAL_MODEL_SCALE = .8f;

    private ParcelThrowRules() {}

    public static boolean usesCinematic(int ticks) { return ticks >= OVERCHARGE; }

    /** The last ordinary throw reaches 5x; a completed second stage uses the existing delivery. */
    public static double throwMultiplier(int ticks) {
        double progress = Math.clamp((ticks - FULL) / (double) (OVERCHARGE - FULL - 1), 0, 1);
        return 1 + 4 * progress * progress * (3 - 2 * progress);
    }

    public static boolean matches(String address, String name) {
        return address.startsWith("@") && address.length() > 1 && address.substring(1).equals(name);
    }

    public static double distance(double age) {
        double progress = Math.clamp((age - WINDUP) / FLIGHT, 0, 1);
        return DISTANCE * progress * (.42 + .58 * progress);
    }
}
