package dev.szx.dimensionworks.transfer.flight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class FlightMotionTest {
    @Test
    void acceleratedFlightStartsAndEndsAtTheEmitterBounds() {
        assertEquals(0, FlightMotion.accelerate(FlightMotion.progress(-1, FlightMotion.ASCENT)));
        assertEquals(FlightMotion.HEIGHT,
            FlightMotion.HEIGHT * FlightMotion.accelerate(FlightMotion.progress(FlightMotion.ASCENT, FlightMotion.ASCENT)));
        assertEquals(1, FlightMotion.progress(FlightMotion.ASCENT + 5, FlightMotion.ASCENT));
    }

    @Test
    void ascentGainsSpeedAndDescentLosesHeightMonotonically() {
        double previousHeight = 0;
        double previousStep = 0;
        for (int tick = 1; tick <= FlightMotion.ASCENT; tick++) {
            double height = FlightMotion.HEIGHT * FlightMotion.accelerate(
                FlightMotion.progress(tick, FlightMotion.ASCENT));
            double step = height - previousHeight;
            assertTrue(height > previousHeight);
            assertTrue(step >= previousStep);
            previousHeight = height;
            previousStep = step;
        }

        double previousDescent = FlightMotion.HEIGHT;
        for (int tick = 1; tick <= FlightMotion.DESCENT; tick++) {
            double height = FlightMotion.HEIGHT * (1 - FlightMotion.accelerate(
                FlightMotion.progress(tick, FlightMotion.DESCENT)));
            assertTrue(height < previousDescent);
            previousDescent = height;
        }
        assertEquals(0, previousDescent);
    }

    @Test
    void screenFadesToBlackDuringTheFinalAscentTicks() {
        assertEquals(0, FlightMotion.fadeToBlack(FlightMotion.ASCENT_END - 14, FlightMotion.ASCENT_END));
        assertTrue(FlightMotion.fadeToBlack(FlightMotion.ASCENT_END - 7, FlightMotion.ASCENT_END) > 0.45);
        assertEquals(1, FlightMotion.fadeToBlack(FlightMotion.ASCENT_END, FlightMotion.ASCENT_END));
        assertTrue(FlightMotion.ASCENT_END < FlightMotion.DEPARTURE);
    }
}
