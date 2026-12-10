package dev.szx.dimensionworks.rpmlimit.quota;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

class FinalProductionGateTest {
    @Test
    void formerOutputCapsNeverRejectProduction() {
        assertTrue(FinalProductionGate.tryConsume(
            java.util.UUID.randomUUID(), (ItemStack) null, 64L, 10L));
        assertTrue(FinalProductionGate.tryConsume(
            java.util.UUID.randomUUID(), (ItemStack) null, 0L, 10L));
        assertTrue(FinalProductionGate.tryConsumeTagged(
            java.util.UUID.randomUUID(), true, 1L, 10L));
    }

    @Test
    void formerFinalOutputRateIsAlwaysUnlimited() {
        assertEquals(Double.POSITIVE_INFINITY, FinalProductionGate.configuredRate(0, 16, 128));
        assertEquals(Double.POSITIVE_INFINITY, FinalProductionGate.configuredRate(0b1111111, 16, 128));
    }

    @Test
    void unownedProductionUsesTheSharedOwnerInsteadOfDereferencingNull() {
        assertEquals(GearHeartOwnerResolver.SHARED_OWNER, GearHeartOwnerResolver.normalize(null));
    }
}
