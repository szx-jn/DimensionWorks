package dev.szx.dimensionworks.rpmlimit.quota;

import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.stacks.AEKey;
import appeng.me.service.CraftingService;

import java.util.UUID;

/** Compatibility bridge for AE2 mixins; Gear Heart crafting and output quotas are retired. */
public final class AeCraftingGate {
    private AeCraftingGate() {
    }

    public static boolean allowSubmission(CraftingService service, ICraftingPlan job,
                                           UUID owner, long tick) {
        return service != null && job != null && owner != null;
    }

    public static boolean allowFinalOutput(UUID owner, AEKey key, long amount, long tick) {
        return true;
    }

    static int configuredJobLimit(int repairedMask, int legacyLimit) {
        return Integer.MAX_VALUE;
    }

    static int configuredActiveLimit(int repairedMask, int legacyCursedLimit, int legacyRepairedLimit) {
        return Integer.MAX_VALUE;
    }

    static double configuredFinalRate(int repairedMask, int legacyCursedRate, int legacyRepairedRate) {
        return Double.POSITIVE_INFINITY;
    }
}
