package dev.szx.dimensionworks.transfer.delivery;

/** Pure timing and address rules, shared by server authority and client presentation. */
public final class ParcelThrowRules {
    public static final int FULL = 40;
    public static final int OVERCHARGE = 60;
    public static final int WINDUP = 20;
    public static final int FLIGHT = 30;
    public static final int HOVER = 20;
    public static final int ARRIVAL = WINDUP + FLIGHT;
    public static final int COMPLETE = ARRIVAL + HOVER;
    public static final double DISTANCE = 60;

    private ParcelThrowRules() {}

    public static boolean addressed(String address) { return address.startsWith("@"); }

    public static boolean matches(String address, String name) {
        return addressed(address) && address.length() > 1 && address.substring(1).equals(name);
    }

    public static float strength(int ticks) {
        float progress = Math.clamp(ticks / (float) FULL, 0, 1);
        return (progress * progress + progress * 2) / 3;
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
