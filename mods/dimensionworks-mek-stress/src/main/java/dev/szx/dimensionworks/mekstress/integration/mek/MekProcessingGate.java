package dev.szx.dimensionworks.mekstress.integration.mek;

import mekanism.api.recipes.MekanismRecipe;

import java.util.UUID;

/** Compatibility bridge for CachedRecipeMixin; Gear Heart processing quotas are retired. */
public final class MekProcessingGate {
    private MekProcessingGate() {
    }

    public static int allowOperations(int requested, MekanismRecipe recipe,
                                      MekProcessingContext.Context context) {
        return Math.max(0, requested);
    }

    static boolean reserveActive(Object machine, UUID owner, int repairedMask,
                                 long tick, int legacyLimit) {
        return machine != null && owner != null;
    }

    static boolean canReserveActive(Object machine, UUID owner, int repairedMask,
                                    long tick, int legacyLimit) {
        return machine != null && owner != null;
    }

    static void markActive(Object machine, UUID owner, int repairedMask, long tick) {
        // Active-machine accounting belonged only to the retired Gear Heart quota.
    }

    static int activeCount(UUID owner, long tick) {
        return 0;
    }

    static void clearActives() {
        // No active-machine state remains.
    }
}
