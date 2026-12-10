package dev.szx.dimensionworks.mekstress.integration.mek;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.szx.dimensionworks.rpmlimit.RpmLimitServiceBindings;
import dev.szx.dimensionworks.rpmlimit.api.IQuotaGateService.QuotaFamily;
import dev.szx.dimensionworks.rpmlimit.api.RpmLimitServices;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MekProcessingGateTest {
    private final UUID owner = UUID.fromString("1159fa7d-13d4-4f74-a711-48a44c8c5252");

    @BeforeAll
    static void installRpmLimitServices() {
        RpmLimitServiceBindings.install();
    }

    @Test
    void activeMachineLegacyQuotaNeverBlocksMachines() {
        for (int i = 0; i < 100; i++) {
            assertTrue(MekProcessingGate.reserveActive(new Object(), owner, 0, 200L, 1));
        }
        assertTrue(MekProcessingGate.reserveActive(new Object(), owner, 0, 200L, 1));
        assertTrue(MekProcessingGate.canReserveActive(new Object(), owner, 0, 200L, 1));
        assertTrue(MekProcessingGate.activeCount(owner, 200L) == 0);
    }

    @Test
    void quotaApiRetainsCompatibilityButReportsNoActiveGearHeartQuota() {
        assertFalse(RpmLimitServices.quota().hasQuota(owner));
        assertTrue(RpmLimitServices.quota().isRepairApplied(0, QuotaFamily.ACTIVE_MACHINES));
        assertTrue(RpmLimitServices.quota().isRepairApplied(0, QuotaFamily.MEK_ORE_OPERATIONS));
        assertTrue(Double.isInfinite(RpmLimitServices.quota()
            .configuredRateLimit(0, QuotaFamily.MEK_ORE_OPERATIONS)));
    }
}
