package dev.szx.dimensionworks.transfer.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParcelThrowRulesTest {
    @Test
    void chargeHasNormalAndExtraStages() {
        assertEquals(0, ParcelThrowRules.strength(0));
        assertTrue(ParcelThrowRules.strength(20) > 0 && ParcelThrowRules.strength(20) < 1);
        assertEquals(1, ParcelThrowRules.strength(ParcelThrowRules.FULL));
        assertEquals(1, ParcelThrowRules.strength(ParcelThrowRules.OVERCHARGE));
        assertEquals(1, ParcelThrowRules.strength(ParcelThrowRules.OVERCHARGE + 20));
    }

    @Test
    void addressedDeliveryRequiresExactUnmodifiedName() {
        assertTrue(ParcelThrowRules.addressed("@Alex"));
        assertFalse(ParcelThrowRules.addressed("Alex"));
        assertTrue(ParcelThrowRules.matches("@Alex", "Alex"));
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
