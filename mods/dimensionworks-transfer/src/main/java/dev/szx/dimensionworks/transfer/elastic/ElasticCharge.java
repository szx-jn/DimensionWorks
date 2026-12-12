package dev.szx.dimensionworks.transfer.elastic;

/** A charge belongs to one continuous grounded key hold; airborne ticks never accumulate. */
public final class ElasticCharge {
    public static final int POWER_TICKS = 40;
    public static final int FULL_TICKS = 60;
    public static final double BASE_SPEED = 3.7125;
    private boolean pressed;
    private int ticks;

    public int input(boolean down) {
        if (pressed == down) return 0;
        pressed = down;
        if (down) return 0;
        int released = ticks;
        ticks = 0;
        return released;
    }

    public boolean tick(boolean grounded) {
        int previous = ticks;
        ticks = pressed && grounded ? Math.min(FULL_TICKS, ticks + 1) : 0;
        return previous < FULL_TICKS && ticks == FULL_TICKS;
    }

    public int ticks() { return ticks; }

    public static double speed(int ticks) {
        if (ticks <= 0) return 0;
        if (ticks >= FULL_TICKS) return BASE_SPEED * 5;
        if (ticks >= POWER_TICKS) return BASE_SPEED * boostMultiplier(ticks);
        return 0.35 + (BASE_SPEED - 0.35) * ticks / POWER_TICKS;
    }

    /** The last ordinary release reaches 3x; the full action is explicitly chosen at 60 ticks. */
    public static double boostMultiplier(int ticks) {
        double progress = Math.clamp((ticks - POWER_TICKS) / (double) (FULL_TICKS - POWER_TICKS - 1), 0, 1);
        return 1 + 2 * progress * progress * (3 - 2 * progress);
    }
}
