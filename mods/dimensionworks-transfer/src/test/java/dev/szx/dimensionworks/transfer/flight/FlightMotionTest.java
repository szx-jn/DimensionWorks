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
            double height = FlightMotion.descentHeight(tick);
            assertTrue(height < previousDescent);
            previousDescent = height;
        }
        assertEquals(0, previousDescent);
        assertEquals(FlightMotion.HEIGHT, FlightMotion.descentHeight(0));
        assertEquals(0, FlightMotion.descentHeight(FlightMotion.DESCENT));
        assertTrue(FlightMotion.descentHeight(FlightMotion.DESCENT - 5)
            < FlightMotion.HEIGHT * 0.01, "The orb must ease into the ground during its final five ticks");
    }

    @Test
    void screenFadesToBlackDuringTheFinalAscentTicks() {
        assertEquals(0, FlightMotion.fadeToBlack(FlightMotion.ASCENT_END - 14, FlightMotion.ASCENT_END));
        assertTrue(FlightMotion.fadeToBlack(FlightMotion.ASCENT_END - 7, FlightMotion.ASCENT_END) > 0.45);
        assertEquals(1, FlightMotion.fadeToBlack(FlightMotion.ASCENT_END, FlightMotion.ASCENT_END));
        assertTrue(FlightMotion.ASCENT_END < FlightMotion.DEPARTURE);
    }

    @Test
    void cinematicAscentChargesThenAcceleratesToOneHundredBlocksPerSecond() {
        assertEquals(2_560, FlightMotion.ascentDurationMillis(64));
        assertEquals(1_333, FlightMotion.ascentDurationMillis(220));
        assertEquals(700, FlightMotion.ascentDurationMillis(200));

        assertEquals(64, FlightMotion.ascentWorldY(64, 0), 1.0e-9);
        assertEquals(64, FlightMotion.ascentWorldY(64, 500), 1.0e-9);
        assertEquals(76.5, FlightMotion.ascentWorldY(64, 1_200), 1.0e-9);
        assertEquals(114, FlightMotion.ascentWorldY(64, 1_700), 1.0e-9);
        assertEquals(200, FlightMotion.ascentWorldY(64, 2_560), 1.0e-9);
        assertEquals(200, FlightMotion.ascentWorldY(64, 3_000), 1.0e-9);
        assertEquals(220, FlightMotion.ascentWorldY(220, 700), 1.0e-9);
        assertEquals(219.5, FlightMotion.ascentWorldY(220, 800), 1.0e-9);
        assertEquals(200, FlightMotion.ascentWorldY(220, 1_333), 1.0e-9);

        assertEquals(0, FlightMotion.chargeProgress(0), 1.0e-9);
        assertTrue(FlightMotion.chargeProgress(350) > 0);
        assertEquals(1, FlightMotion.chargeProgress(FlightMotion.ORB_CHARGE_MILLIS), 1.0e-9);

        double previousHeight = 64;
        double previousStep = 0;
        for (long elapsed = 50; elapsed <= FlightMotion.ascentDurationMillis(64); elapsed += 50) {
            double height = FlightMotion.ascentWorldY(64, elapsed);
            double step = height - previousHeight;
            assertTrue(height >= previousHeight);
            assertTrue(step + 1.0e-9 >= previousStep);
            previousHeight = height;
            previousStep = step;
        }
    }

    @Test
    void portalEntryCameraDollyAndLoadingPageFadeAdvanceInOrder() {
        assertEquals(0, FlightMotion.cameraPullProgress(0), 1.0e-9);
        assertTrue(FlightMotion.cameraPullProgress(500) > 0);
        assertEquals(1, FlightMotion.cameraPullProgress(FlightMotion.CAMERA_PULL_MILLIS), 1.0e-9);

        assertEquals(0, FlightMotion.portalOpenProgress(FlightMotion.PORTAL_OPEN_DELAY_MILLIS), 1.0e-9);
        assertTrue(FlightMotion.portalOpenProgress(600) > 0);
        assertEquals(1, FlightMotion.portalOpenProgress(
            FlightMotion.PORTAL_OPEN_DELAY_MILLIS + FlightMotion.PORTAL_OPEN_MILLIS), 1.0e-9);

        assertEquals(0, FlightMotion.portalShowcaseProgress(FlightMotion.PORTAL_SHOWCASE_START_MILLIS), 1.0e-9);
        assertEquals(1, FlightMotion.portalShowcaseProgress(
            FlightMotion.PORTAL_SHOWCASE_START_MILLIS + FlightMotion.PORTAL_SHOWCASE_MILLIS), 1.0e-9);
        assertEquals(FlightMotion.PORTAL_REVEAL_MILLIS,
            FlightMotion.PORTAL_ENTRY_START_MILLIS
                - FlightMotion.PORTAL_OPEN_DELAY_MILLIS - FlightMotion.PORTAL_OPEN_MILLIS);
        assertEquals(0, FlightMotion.portalEntryProgress(FlightMotion.PORTAL_ENTRY_START_MILLIS), 1.0e-9);
        assertTrue(FlightMotion.portalEntryProgress(FlightMotion.PORTAL_ENTRY_START_MILLIS + 300) > 0);
        assertEquals(1, FlightMotion.portalEntryProgress(
            FlightMotion.PORTAL_ENTRY_START_MILLIS + FlightMotion.PORTAL_ENTRY_MILLIS), 1.0e-9);

        assertEquals(0, FlightMotion.cameraEnterProgress(FlightMotion.CAMERA_ENTER_START_MILLIS), 1.0e-9);
        assertTrue(FlightMotion.cameraEnterProgress(FlightMotion.CAMERA_ENTER_START_MILLIS + 450) > 0);
        assertEquals(1, FlightMotion.cameraEnterProgress(
            FlightMotion.CAMERA_ENTER_START_MILLIS + FlightMotion.CAMERA_ENTER_MILLIS), 1.0e-9);

        assertEquals(0, FlightMotion.loadingBackgroundProgress(
            FlightMotion.LOADING_BACKGROUND_FADE_START_MILLIS), 1.0e-9);
        assertEquals(1, FlightMotion.cameraEnterProgress(
            FlightMotion.LOADING_BACKGROUND_FADE_START_MILLIS), 1.0e-9,
            "The portal must fill the view before fading into its loading background");
        assertTrue(FlightMotion.loadingBackgroundProgress(
            FlightMotion.LOADING_BACKGROUND_FADE_START_MILLIS + 300) > 0);
        assertEquals(1, FlightMotion.loadingBackgroundProgress(
            FlightMotion.LOADING_BACKGROUND_FADE_START_MILLIS + FlightMotion.LOADING_BACKGROUND_FADE_MILLIS), 1.0e-9);

        assertEquals(0, FlightMotion.loadingContentProgress(
            FlightMotion.LOADING_CONTENT_FADE_START_MILLIS), 1.0e-9);
        assertTrue(FlightMotion.loadingContentProgress(
            FlightMotion.LOADING_CONTENT_FADE_START_MILLIS + 200) > 0);
        assertEquals(1, FlightMotion.loadingContentProgress(FlightMotion.topSequenceDurationMillis()), 1.0e-9);
        assertEquals(4_150, FlightMotion.topSequenceDurationMillis());

        double previousCamera = 0;
        double previousPortal = 0;
        double previousEntry = 0;
        double previousCameraEntry = 0;
        double previousBackground = 0;
        double previousContent = 0;
        for (long elapsed = 0; elapsed <= FlightMotion.topSequenceDurationMillis(); elapsed += 25) {
            double camera = FlightMotion.cameraPullProgress(elapsed);
            double portal = FlightMotion.portalOpenProgress(elapsed);
            double entry = FlightMotion.portalEntryProgress(elapsed);
            double cameraEntry = FlightMotion.cameraEnterProgress(elapsed);
            double background = FlightMotion.loadingBackgroundProgress(elapsed);
            double content = FlightMotion.loadingContentProgress(elapsed);
            assertTrue(camera >= previousCamera);
            assertTrue(portal >= previousPortal);
            assertTrue(entry >= previousEntry);
            assertTrue(cameraEntry >= previousCameraEntry);
            assertTrue(background >= previousBackground);
            assertTrue(content >= previousContent);
            previousCamera = camera;
            previousPortal = portal;
            previousEntry = entry;
            previousCameraEntry = cameraEntry;
            previousBackground = background;
            previousContent = content;
        }
    }
}
