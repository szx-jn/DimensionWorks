package dev.szx.dimensionworks.transfer.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParcelThrowRulesTest {
    @Test
    void tapDoesNotThrowButReleaseBeforeOverchargeDoes() {
        assertFalse(ParcelThrowRules.canThrow(ParcelThrowRules.MIN_CHARGE - 1));
        assertTrue(ParcelThrowRules.canThrow(ParcelThrowRules.MIN_CHARGE));
        assertTrue(ParcelThrowRules.canThrow(ParcelThrowRules.FULL));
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
        assertEquals(ParcelThrowRules.DISTANCE, ParcelThrowRules.distance(ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT));
        assertEquals(ParcelThrowRules.DISTANCE, ParcelThrowRules.distance(100));
        assertTrue(ParcelThrowRules.cameraDistance(35) < ParcelThrowRules.distance(35));
    }
}
