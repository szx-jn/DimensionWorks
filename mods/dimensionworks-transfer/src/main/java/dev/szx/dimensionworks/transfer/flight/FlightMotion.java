package dev.szx.dimensionworks.transfer.flight;

/** Shared timing for the networked cabin and the client-only camera flight. */
public final class FlightMotion {
    public static final int DOCK = 14;
    public static final int EJECT = 10;
    public static final int CHARGE = 20;
    /** Legacy tick-based ascent duration; the cinematic now uses the absolute-height timeline below. */
    public static final int ASCENT = 42;
    public static final int ASCENT_END = CHARGE + ASCENT;
    public static final int DEPARTURE = ASCENT_END + 4;
    public static final int DESCENT = 42;
    public static final int SETTLE = 16;
    public static final double HEIGHT = 192;

    public static final double ASCENT_TARGET_Y = 200;
    public static final double ASCENT_SPEED_BLOCKS_PER_SECOND = 100;
    public static final long CAMERA_PULL_MILLIS = 1_000;
    public static final long PORTAL_OPEN_DELAY_MILLIS = 150;
    public static final long PORTAL_OPEN_MILLIS = 900;
    public static final long PORTAL_ENTRY_START_MILLIS = 1_250;
    public static final long PORTAL_ENTRY_MILLIS = 600;
    public static final long SPACE_RUPTURE_MILLIS = 650;
    public static final long SPACE_RUPTURE_START_MILLIS = PORTAL_ENTRY_START_MILLIS + PORTAL_ENTRY_MILLIS;
    public static final long PRELOAD_PAGE_VISIBLE_MILLIS = 180;

    private FlightMotion() {}

    public static double progress(double time, double duration) {
        return Math.clamp(time / duration, 0, 1);
    }

    /** Time required to travel vertically from {@code sourceY} to world height 200 at 100 blocks/s. */
    public static long ascentDurationMillis(double sourceY) {
        return (long) Math.ceil(Math.abs(ASCENT_TARGET_Y - sourceY)
            / ASCENT_SPEED_BLOCKS_PER_SECOND * 1_000);
    }

    /** Absolute world Y during the constant-speed ascent, clamped at the portal altitude. */
    public static double ascentWorldY(double sourceY, long elapsedMillis) {
        double distance = ASCENT_TARGET_Y - sourceY;
        double travelled = Math.min(Math.abs(distance), ASCENT_SPEED_BLOCKS_PER_SECOND
            * Math.max(0, elapsedMillis) / 1_000.0);
        return sourceY + Math.copySign(travelled, distance);
    }

    public static double cameraPullProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis, CAMERA_PULL_MILLIS));
    }

    public static double portalOpenProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - PORTAL_OPEN_DELAY_MILLIS, PORTAL_OPEN_MILLIS));
    }

    public static double portalEntryProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - PORTAL_ENTRY_START_MILLIS, PORTAL_ENTRY_MILLIS));
    }

    public static double spaceRuptureProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - SPACE_RUPTURE_START_MILLIS, SPACE_RUPTURE_MILLIS));
    }

    /** Duration from reaching Y=200 through the completed spatial-tear transition. */
    public static long topSequenceDurationMillis() {
        return SPACE_RUPTURE_START_MILLIS + SPACE_RUPTURE_MILLIS;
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
