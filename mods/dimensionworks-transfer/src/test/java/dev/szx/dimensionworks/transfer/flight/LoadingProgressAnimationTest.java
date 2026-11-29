package dev.szx.dimensionworks.transfer.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LoadingProgressAnimationTest {
    @Test
    void completedLoadWaitsForOrbDockAndThenAnimatesForAtLeastTwoHundredMilliseconds() {
        LoadingProgressAnimation animation = new LoadingProgressAnimation();

        animation.observe(1, 0);
        assertEquals(0, animation.progress(0));
        assertFalse(animation.complete(0));

        assertTrue(animation.progress(250) > 0);
        assertTrue(animation.progress(250) < 1);
        assertFalse(animation.complete(250));

        assertEquals(1, animation.progress(500));
        assertTrue(animation.complete(500));
    }

    @Test
    void observedLoadingProgressAdvancesMonotonicallyAndDoesNotRunAhead() {
        LoadingProgressAnimation animation = new LoadingProgressAnimation();

        animation.observe(0.25, 0);
        animation.observe(0.5, 120);
        double midway = animation.progress(120);

        assertTrue(midway > 0);
        assertTrue(midway < 0.5);

        animation.observe(1, 180);
        double later = animation.progress(180);
        assertTrue(later >= midway);
        assertTrue(later <= 1);

        assertEquals(1, animation.progress(1000));
        assertTrue(animation.complete(1000));
    }
}
