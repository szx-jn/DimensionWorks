package dev.szx.dimensionworks.transfer.delivery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ParcelThrowRulesTest {
    @Test
    void onlyFullChargeOrOverchargeUsesTheCinematic() {
        assertFalse(ParcelThrowRules.usesCinematic(0));
        assertFalse(ParcelThrowRules.usesCinematic(ParcelThrowRules.FULL - 1));
        assertTrue(ParcelThrowRules.usesCinematic(ParcelThrowRules.FULL));
        assertTrue(ParcelThrowRules.usesCinematic(ParcelThrowRules.OVERCHARGE));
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
