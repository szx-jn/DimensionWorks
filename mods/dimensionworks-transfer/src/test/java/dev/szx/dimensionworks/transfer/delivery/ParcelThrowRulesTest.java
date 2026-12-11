package dev.szx.dimensionworks.transfer.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParcelThrowRulesTest {
    @Test
    void theCompletedSecondStageAloneUsesTheCinematic() {
        assertFalse(ParcelThrowRules.usesCinematic(0));
        assertFalse(ParcelThrowRules.usesCinematic(ParcelThrowRules.FULL));
        assertFalse(ParcelThrowRules.usesCinematic(ParcelThrowRules.OVERCHARGE - 1));
        assertTrue(ParcelThrowRules.usesCinematic(ParcelThrowRules.OVERCHARGE));
    }

    @Test
    void secondStageBoostsNativePackageThrowUpToFiveTimes() {
        assertEquals(1, ParcelThrowRules.throwMultiplier(ParcelThrowRules.FULL));
        assertTrue(ParcelThrowRules.throwMultiplier(ParcelThrowRules.FULL + 1) > 1);
        assertTrue(ParcelThrowRules.throwMultiplier(ParcelThrowRules.OVERCHARGE - 2) < 5);
        assertEquals(5, ParcelThrowRules.throwMultiplier(ParcelThrowRules.OVERCHARGE - 1));
        assertEquals(5, ParcelThrowRules.throwMultiplier(ParcelThrowRules.OVERCHARGE));
    }

    @Test
    void addressedDeliveryRequiresExactUnmodifiedName() {
        assertTrue(ParcelThrowRules.matches("@Alex", "Alex"));
        assertFalse(ParcelThrowRules.matches("Alex", "Alex"));
        assertFalse(ParcelThrowRules.matches("", "Alex"));
        assertFalse(ParcelThrowRules.matches("@alex", "Alex"));
        assertFalse(ParcelThrowRules.matches("@Alex ", "Alex"));
        assertFalse(ParcelThrowRules.matches("@", "Alex"));
    }

    @Test
    void packageTravelIsCappedAtSixtyBlocks() {
        assertEquals(0, ParcelThrowRules.distance(ParcelThrowRules.WINDUP));
        assertTrue(ParcelThrowRules.distance(ParcelThrowRules.WINDUP + 1) > .8);
        assertEquals(ParcelThrowRules.DISTANCE, ParcelThrowRules.distance(ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT));
        assertEquals(ParcelThrowRules.DISTANCE, ParcelThrowRules.distance(100));
    }
}
