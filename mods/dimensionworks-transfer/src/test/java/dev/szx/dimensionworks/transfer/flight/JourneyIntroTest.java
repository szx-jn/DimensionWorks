package dev.szx.dimensionworks.transfer.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class JourneyIntroTest {
    @Test
    void receivingScreenContinuesTheSourceHudClockAndTheReturnStartsFresh() {
        JourneyIntro intro = new JourneyIntro();
        assertEquals(0, intro.startOrElapsed(3_000));
        double sourceProgress = JourneyIntro.fraction(intro.startOrElapsed(3_240));
        double receivingProgress = JourneyIntro.fraction(intro.startOrElapsed(3_300));
        assertTrue(receivingProgress > sourceProgress);
        assertEquals(1, JourneyIntro.fraction(intro.startOrElapsed(4_200)));

        intro.reset();
        assertEquals(0, intro.startOrElapsed(10_000));
    }

    @Test
    void orbBeginsMovingOnTheFirstFrameAndDoesNotPauseNearItsDestination() {
        double firstFrame = JourneyIntro.fraction(16);
        double penultimateFrame = JourneyIntro.fraction(JourneyIntro.DURATION_MILLIS - 16);
        assertTrue(firstFrame > 0.01);
        assertTrue(1 - penultimateFrame > 0.009);
        assertEquals(0, JourneyIntro.fraction(0));
        assertEquals(1, JourneyIntro.fraction(JourneyIntro.DURATION_MILLIS));
    }
}
