package dev.szx.dimensionworks.transfer.elastic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ElasticChargeTest {
    @Test void continuousHoldFillsBothStagesAndReleasesOnce() {
        var charge = new ElasticCharge();
        charge.input(true);
        for (int i = 0; i < 39; i++) charge.tick(true);
        assertEquals(39, charge.ticks());
        charge.tick(true);
        assertEquals(40, charge.ticks());
        for (int i = 0; i < 200; i++) charge.tick(true);
        assertEquals(60, charge.input(false));
        assertEquals(0, charge.input(false));
        assertEquals(0, charge.ticks());
    }

    @Test void leavingGroundCancelsAccumulationAndRelease() {
        var charge = new ElasticCharge();
        charge.input(true);
        for (int i = 0; i < 40; i++) charge.tick(true);
        charge.tick(false);
        assertEquals(0, charge.input(false));
    }

    @Test void holdingInAirBeginsFreshWhenLanding() {
        var charge = new ElasticCharge();
        charge.input(true);
        for (int i = 0; i < 80; i++) charge.tick(false);
        for (int i = 0; i < 12; i++) charge.tick(true);
        assertEquals(12, charge.input(false));
    }

    @Test void repeatedPressPacketsDoNotResetOrDuplicateCharge() {
        var charge = new ElasticCharge();
        charge.input(true);
        for (int i = 0; i < 15; i++) { charge.input(true); charge.tick(true); }
        assertEquals(15, charge.input(false));
        for (int i = 0; i < 60; i++) charge.tick(true);
        assertEquals(0, charge.ticks());
    }

    @Test void baseChargeReachesNormalStrengthBeforeTheBoostStage() {
        assertEquals(0, ElasticCharge.speed(0));
        for (int ticks = 1; ticks <= ElasticCharge.POWER_TICKS; ticks++) {
            assertEquals(0.35 + 3.3625 * ticks / 40, ElasticCharge.speed(ticks), 1e-9);
        }
    }

    @Test void secondStageIncreasesContinuouslyAndCapsOrdinaryReleaseAtThreeTimes() {
        double previous = ElasticCharge.speed(ElasticCharge.POWER_TICKS);
        for (int ticks = ElasticCharge.POWER_TICKS + 1; ticks < ElasticCharge.FULL_TICKS; ticks++) {
            double speed = ElasticCharge.speed(ticks);
            assertTrue(speed > previous);
            assertTrue(speed <= 3 * ElasticCharge.BASE_SPEED);
            previous = speed;
        }
        assertEquals(3 * ElasticCharge.BASE_SPEED, previous, 1e-9);
    }

    @Test void onlyTheCompletedSecondStageGetsTheFiveTimesAction() {
        assertEquals(3.7125, ElasticCharge.speed(40), 1e-9);
        assertEquals(11.1375, ElasticCharge.speed(59), 1e-9);
        assertEquals(18.5625, ElasticCharge.speed(60), 1e-9);
        assertEquals(ElasticCharge.speed(60), ElasticCharge.speed(200));
    }

    @Test void fullChargeAcknowledgementOccursOnlyOnceAtSixtyGroundedTicks() {
        var charge = new ElasticCharge();
        charge.input(true);
        for (int tick = 1; tick < ElasticCharge.FULL_TICKS; tick++) {
            assertFalse(charge.tick(true), "The server must not confirm full charge before tick 60");
        }
        assertTrue(charge.tick(true), "The exact sixtieth grounded tick must confirm full charge");
        assertFalse(charge.tick(true), "A held full charge must not resend the confirmation");
    }
}
