package dev.szx.dimensionworks.rpmlimit.quota;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AeCraftingGateTest {
    @Test
    void formerJobAndMachineCapsAreUnlimitedAtAllStages() {
        assertEquals(Integer.MAX_VALUE, AeCraftingGate.configuredJobLimit(0, 1));
        assertEquals(Integer.MAX_VALUE, AeCraftingGate.configuredActiveLimit(0, 8, 64));
        assertEquals(Integer.MAX_VALUE, AeCraftingGate.configuredActiveLimit(0b1111111, 8, 64));
    }

    @Test
    void formerFinalOutputCapIsUnlimitedAtAllStages() {
        assertTrue(Double.isInfinite(AeCraftingGate.configuredFinalRate(0, 16, 128)));
        assertTrue(Double.isInfinite(AeCraftingGate.configuredFinalRate(0b1111111, 16, 128)));
    }
}
