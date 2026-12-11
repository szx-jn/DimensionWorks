package dev.szx.dimensionworks.transfer.flight;

/** Smooths the displayed loading percentage without allowing it to lead observed progress. */
public final class LoadingProgressAnimation {
    private static final long MINIMUM_SEGMENT_MILLIS = 240;
    private static final long FULL_RANGE_MILLIS = 500;

    private double segmentStart;
    private double target;
    private long segmentStartedAt;

    public void observe(double loadedProgress, long nowMillis) {
        double observed = Math.clamp(loadedProgress, 0, 1);
        double current = valueAt(nowMillis);
        if (observed > target) {
            segmentStart = current;
            target = observed;
            segmentStartedAt = nowMillis;
        }
    }

    public void reset() {
        segmentStart = 0;
        target = 0;
        segmentStartedAt = 0;
    }

    public double progress(long nowMillis) {
        return valueAt(nowMillis);
    }

    public boolean complete(long nowMillis) {
        return target >= 1 && valueAt(nowMillis) >= 1;
    }

    private double valueAt(long nowMillis) {
        if (target <= segmentStart) return target;
        long duration = Math.max(MINIMUM_SEGMENT_MILLIS,
            Math.round(FULL_RANGE_MILLIS * (target - segmentStart)));
        double fraction = Math.clamp((nowMillis - segmentStartedAt) / (double) duration, 0, 1);
        return segmentStart + (target - segmentStart) * fraction;
    }
}
