package dev.szx.dimensionworks.transfer.flight;

/** Keeps the same blackout-to-loading clock across the source HUD and receiving screen. */
public final class JourneyIntro {
    public static final long DURATION_MILLIS = 1_200;
    private boolean started;
    private long startedAt;

    public long startOrElapsed(long now) {
        if (!started) {
            startedAt = now;
            started = true;
        }
        return now - startedAt;
    }

    public void reset() {
        started = false;
    }

    public static double fraction(long elapsed) {
        double t = FlightMotion.progress(elapsed, DURATION_MILLIS);
        return t * (1.25 - 0.25 * t);
    }
}
