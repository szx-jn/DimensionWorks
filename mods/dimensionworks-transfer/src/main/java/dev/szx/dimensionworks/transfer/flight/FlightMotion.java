package dev.szx.dimensionworks.transfer.flight;

/** Shared timing for the networked cabin and the client-only camera flight. */
public final class FlightMotion {
    public static int departureTicks(double sourceY) {
        return (int) Math.ceil((ascentDurationMillis(sourceY) + topSequenceDurationMillis()
            + PRELOAD_PAGE_VISIBLE_MILLIS) / 50.0);
    }

    public static final int DOCK = 14;
    public static final int EJECT = 10;
    public static final int CHARGE = 20;
    /** Legacy tick-based ascent duration; the cinematic now uses the absolute-height timeline below. */
    public static final int ASCENT = 42;
    public static final int ASCENT_END = CHARGE + ASCENT;
    public static final int DEPARTURE = ASCENT_END + 4;
    public static final int DESCENT = 60;
    public static final int SETTLE = 30;
    public static final double HEIGHT = 192;

    public static final double ASCENT_TARGET_Y = 200;
    public static final double ASCENT_SPEED_BLOCKS_PER_SECOND = 100;
    public static final long ORB_CHARGE_MILLIS = 700;
    public static final double ASCENT_ACCELERATION_BLOCKS_PER_SECOND_SQUARED = 100;
    public static final long ASCENT_ACCELERATION_MILLIS = 1_000;
    public static final long CAMERA_PULL_MILLIS = 1_250;
    public static final long PORTAL_OPEN_DELAY_MILLIS = 150;
    public static final long PORTAL_OPEN_MILLIS = 900;
    public static final long PORTAL_SHOWCASE_START_MILLIS = PORTAL_OPEN_DELAY_MILLIS + 100;
    public static final long PORTAL_SHOWCASE_MILLIS = 600;
    public static final long PORTAL_REVEAL_MILLIS = 600;
    public static final long PORTAL_ENTRY_START_MILLIS =
        PORTAL_OPEN_DELAY_MILLIS + PORTAL_OPEN_MILLIS + PORTAL_REVEAL_MILLIS;
    public static final long PORTAL_ENTRY_MILLIS = 600;
    public static final long CAMERA_ENTER_START_MILLIS = PORTAL_ENTRY_START_MILLIS + PORTAL_ENTRY_MILLIS;
    public static final long CAMERA_ENTER_MILLIS = 900;
    public static final long LOADING_BACKGROUND_FADE_START_MILLIS = CAMERA_ENTER_START_MILLIS + CAMERA_ENTER_MILLIS;
    public static final long LOADING_BACKGROUND_FADE_MILLIS = 600;
    public static final long LOADING_CONTENT_FADE_START_MILLIS =
        LOADING_BACKGROUND_FADE_START_MILLIS + LOADING_BACKGROUND_FADE_MILLIS;
    public static final long LOADING_CONTENT_FADE_MILLIS = 400;
    public static final long PRELOAD_PAGE_VISIBLE_MILLIS = 180;

    private FlightMotion() {}

    public static double progress(double time, double duration) {
        return Math.clamp(time / duration, 0, 1);
    }

    /** Total wind-up and flight time to reach world height 200. */
    public static long ascentDurationMillis(double sourceY) {
        return ORB_CHARGE_MILLIS + ascentTravelDurationMillis(sourceY);
    }

    /** Flight time after the wind-up, with constant acceleration up to 100 blocks per second. */
    public static long ascentTravelDurationMillis(double sourceY) {
        double distance = Math.abs(ASCENT_TARGET_Y - sourceY);
        double accelerationSeconds = ASCENT_ACCELERATION_MILLIS / 1_000.0;
        double distanceDuringAcceleration = 0.5 * ASCENT_ACCELERATION_BLOCKS_PER_SECOND_SQUARED
            * accelerationSeconds * accelerationSeconds;
        double seconds = distance <= distanceDuringAcceleration
            ? Math.sqrt(2 * distance / ASCENT_ACCELERATION_BLOCKS_PER_SECOND_SQUARED)
            : accelerationSeconds + (distance - distanceDuringAcceleration) / ASCENT_SPEED_BLOCKS_PER_SECOND;
        return (long) Math.ceil(seconds * 1_000);
    }

    /** Absolute world Y during charge and accelerated ascent, clamped at the portal altitude. */
    public static double ascentWorldY(double sourceY, long elapsedMillis) {
        double distance = ASCENT_TARGET_Y - sourceY;
        double seconds = Math.max(0, elapsedMillis - ORB_CHARGE_MILLIS) / 1_000.0;
        double accelerationSeconds = ASCENT_ACCELERATION_MILLIS / 1_000.0;
        double accelerationDistance = 0.5 * ASCENT_ACCELERATION_BLOCKS_PER_SECOND_SQUARED
            * accelerationSeconds * accelerationSeconds;
        double travelled = seconds <= accelerationSeconds
            ? 0.5 * ASCENT_ACCELERATION_BLOCKS_PER_SECOND_SQUARED * seconds * seconds
            : accelerationDistance + ASCENT_SPEED_BLOCKS_PER_SECOND * (seconds - accelerationSeconds);
        travelled = Math.min(Math.abs(distance), travelled);
        return sourceY + Math.copySign(travelled, distance);
    }

    public static double chargeProgress(long elapsedMillis) {
        return smooth(progress(elapsedMillis, ORB_CHARGE_MILLIS));
    }

    public static double cameraPullProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis, CAMERA_PULL_MILLIS));
    }

    public static double portalOpenProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - PORTAL_OPEN_DELAY_MILLIS, PORTAL_OPEN_MILLIS));
    }

    public static double portalShowcaseProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - PORTAL_SHOWCASE_START_MILLIS, PORTAL_SHOWCASE_MILLIS));
    }

    public static double portalEntryProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - PORTAL_ENTRY_START_MILLIS, PORTAL_ENTRY_MILLIS));
    }

    public static double cameraEnterProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - CAMERA_ENTER_START_MILLIS, CAMERA_ENTER_MILLIS));
    }

    public static double loadingBackgroundProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - LOADING_BACKGROUND_FADE_START_MILLIS,
            LOADING_BACKGROUND_FADE_MILLIS));
    }

    public static double loadingContentProgress(long topElapsedMillis) {
        return smooth(progress(topElapsedMillis - LOADING_CONTENT_FADE_START_MILLIS,
            LOADING_CONTENT_FADE_MILLIS));
    }

    /** Duration from reaching Y=200 until the camera enters the portal and the loading page is visible. */
    public static long topSequenceDurationMillis() {
        return LOADING_CONTENT_FADE_START_MILLIS + LOADING_CONTENT_FADE_MILLIS;
    }

    public static double smooth(double fraction) {
        return fraction * fraction * (3 - 2 * fraction);
    }

    public static double accelerate(double fraction) {
        return fraction * fraction * fraction;
    }

    public static double descentHeight(double landingTick) {
        double remaining = 1 - progress(landingTick, DESCENT);
        return HEIGHT * remaining * remaining * remaining;
    }

    public static double fadeToBlack(double tick, int end) {
        return smooth(progress(tick - (end - 14), 14));
    }
}
