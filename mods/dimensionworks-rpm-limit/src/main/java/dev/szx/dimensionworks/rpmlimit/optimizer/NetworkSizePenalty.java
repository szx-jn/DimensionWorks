package dev.szx.dimensionworks.rpmlimit.optimizer;

/**
 * Applies the Create kinetic-network size policy to the effective network RPM and SU ceilings.
 *
 * <p>The size is Create's physical kinetic-member count: {@code KineticNetwork#getSize()}
 * includes both loaded members and the persisted unloaded-member balance.</p>
 */
public final class NetworkSizePenalty {
    private static final int SU_START = 750;
    private static final int HARD_DECAY_START = 1000;
    private static final int TERMINAL_SIZE = 1100;

    private static final int[] SU_SIZES = {750, 800, 850, 875, 900, 925, 950, 975, 1000};
    /** Remaining capacity ratios at the corresponding sizes. */
    private static final double[] SU_REMAINING = {1.0, 0.95, 0.80, 0.60, 0.35, 0.15, 0.05, 0.01, 0.0001};

    private NetworkSizePenalty() {
    }

    /**
     * Applies the post-1000 exponential RPM decay to the original network ceiling.
     * At 1020 members the unrounded multiplier is 0.99^200 = 13.4%; at 1100
     * even the configured maximum of 10,240 RPM falls below one and is clamped to 1.
     */
    public static int rpmLimit(int originalLimit, int networkSize) {
        int base = Math.max(1, originalLimit);
        if (networkSize <= HARD_DECAY_START) {
            return base;
        }

        double multiplier = Math.pow(0.99D, 10.0D * (networkSize - HARD_DECAY_START));
        double limited = base * multiplier;
        if (!Double.isFinite(limited)) {
            return 1;
        }
        return Math.max(1, (int) Math.round(limited));
    }

    /**
     * Applies the non-linear SU curve. From 1000 to 1100, the 1000-member
     * ceiling (0.01% of the unpenalized capacity) decays geometrically to 1 SU.
     */
    public static float capacityLimit(float currentCapacity, int networkSize) {
        if (!Float.isFinite(currentCapacity) || currentCapacity <= 0.0F || networkSize <= SU_START) {
            return currentCapacity;
        }

        if (networkSize <= HARD_DECAY_START) {
            double ceiling = currentCapacity * suRemainingFraction(networkSize);
            return (float) Math.min(currentCapacity, Math.max(1.0D, ceiling));
        }

        double capacityAt1000 = currentCapacity * SU_REMAINING[SU_REMAINING.length - 1];
        double start = Math.max(1.0D, capacityAt1000);
        double progress = Math.min(1.0D,
            (double) (networkSize - HARD_DECAY_START) / (TERMINAL_SIZE - HARD_DECAY_START));
        double ceiling = Math.pow(start, 1.0D - progress);
        if (!Double.isFinite(ceiling)) {
            ceiling = 1.0D;
        }
        return (float) Math.min(currentCapacity, Math.max(1.0D, ceiling));
    }

    static double suRemainingFraction(int networkSize) {
        if (networkSize <= SU_START) {
            return 1.0D;
        }
        for (int i = 1; i < SU_SIZES.length; i++) {
            if (networkSize <= SU_SIZES[i]) {
                double progress = (double) (networkSize - SU_SIZES[i - 1])
                    / (SU_SIZES[i] - SU_SIZES[i - 1]);
                return SU_REMAINING[i - 1]
                    + (SU_REMAINING[i] - SU_REMAINING[i - 1]) * progress;
            }
        }
        return SU_REMAINING[SU_REMAINING.length - 1];
    }
}
