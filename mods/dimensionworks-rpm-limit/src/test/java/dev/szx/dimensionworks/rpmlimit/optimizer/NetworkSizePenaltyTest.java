package dev.szx.dimensionworks.rpmlimit.optimizer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkSizePenaltyTest {

    @Test
    void rpmIsUnchangedThroughOneThousandMembers() {
        assertEquals(32, NetworkSizePenalty.rpmLimit(32, 750));
        assertEquals(32, NetworkSizePenalty.rpmLimit(32, 1000));
    }

    @Test
    void rpmUsesTheSpecifiedExponentialCurveAfterOneThousandMembers() {
        double multiplierAt1020 = Math.pow(0.99D, 200.0D);
        assertEquals(0.134D, multiplierAt1020, 0.001D);
        assertEquals(4, NetworkSizePenalty.rpmLimit(32, 1020));
        assertEquals(1, NetworkSizePenalty.rpmLimit(32, 1100));
        assertEquals(1, NetworkSizePenalty.rpmLimit(10240, 1100));
    }

    @Test
    void suCurveHasTheConfiguredNonLinearBreakpoints() {
        assertEquals(1_000_000.0F, NetworkSizePenalty.capacityLimit(1_000_000.0F, 750), 0.1F);
        assertEquals(950_000.0F, NetworkSizePenalty.capacityLimit(1_000_000.0F, 800), 0.1F);
        assertEquals(800_000.0F, NetworkSizePenalty.capacityLimit(1_000_000.0F, 850), 0.1F);
        assertEquals(100.0F, NetworkSizePenalty.capacityLimit(1_000_000.0F, 1000), 0.001F);
    }

    @Test
    void suCeilingDecaysToOneByElevenHundredMembers() {
        float at1000 = NetworkSizePenalty.capacityLimit(1_000_000.0F, 1000);
        float at1020 = NetworkSizePenalty.capacityLimit(1_000_000.0F, 1020);
        float at1100 = NetworkSizePenalty.capacityLimit(1_000_000.0F, 1100);

        assertTrue(at1020 < at1000);
        assertTrue(at1020 > at1100);
        assertEquals(1.0F, at1100, 0.0001F);
        assertEquals(0.5F, NetworkSizePenalty.capacityLimit(0.5F, 1100), 0.0001F);
    }


    @Test
    void suCeilingNeverRisesAtTheOneSuFloor() {
        assertEquals(1.0F, NetworkSizePenalty.capacityLimit(1_000.0F, 1000), 0.0001F);
        assertEquals(1.0F, NetworkSizePenalty.capacityLimit(1_000.0F, 1001), 0.0001F);
        assertEquals(1.0F, NetworkSizePenalty.capacityLimit(1_000.0F, 1100), 0.0001F);
    }

    @Test
    void suCeilingNeverExceedsNaturalCapacity() {
        for (int size = 750; size <= 1200; size++) {
            assertTrue(NetworkSizePenalty.capacityLimit(0.5F, size) <= 0.5F);
            assertTrue(NetworkSizePenalty.capacityLimit(100_000.0F, size) <= 100_000.0F);
        }
    }
}
