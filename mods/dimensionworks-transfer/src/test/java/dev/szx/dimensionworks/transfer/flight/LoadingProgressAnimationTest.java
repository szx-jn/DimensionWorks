package dev.szx.dimensionworks.transfer.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LoadingProgressAnimationTest {
    @Test
    void preloadedDestinationStillAnimatesTheFullRangeForFiveHundredMilliseconds() {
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
    void newChunkSamplesDoNotRestartProgressFromZeroVelocity() {
        LoadingProgressAnimation animation = new LoadingProgressAnimation();
        animation.observe(0.25, 0);
        animation.observe(0.5, 120);
        double atUpdate = animation.progress(120);
        assertTrue(animation.progress(121) - atUpdate > 0.001,
            "A new sample must continue moving immediately instead of easing in from rest");
        assertEquals(atUpdate, animation.progress(120));
        assertTrue(animation.progress(121) <= 0.5);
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

    @Test
    void resetClearsProgressBetweenTransfers() {
        LoadingProgressAnimation animation = new LoadingProgressAnimation();
        animation.observe(0.75, 100);
        assertTrue(animation.progress(200) > 0);

        animation.reset();

        assertEquals(0, animation.progress(200));
        assertFalse(animation.complete(200));
    }
}
