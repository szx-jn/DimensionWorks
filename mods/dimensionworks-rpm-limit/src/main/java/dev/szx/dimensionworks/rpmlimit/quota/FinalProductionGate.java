package dev.szx.dimensionworks.rpmlimit.quota;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;

import java.util.UUID;

/** Compatibility bridge for former output-gate call sites; Gear Heart output caps are retired. */
public final class FinalProductionGate {
    private FinalProductionGate() {
    }

    public static boolean tryConsume(UUID owner, ItemStack output, long amount, long tick) {
        return true;
    }

    public static boolean tryConsumeItem(UUID owner, ItemStack output, long amount, long tick) {
        return true;
    }

    public static boolean tryConsume(UUID owner, FluidStack output, long amount, long tick) {
        return true;
    }

    public static boolean tryConsumeTagged(UUID owner, boolean taggedAsFinalProduction, long amount, long tick) {
        return true;
    }

    public static boolean tryConsumeOutputs(UUID owner, Iterable<ItemStack> outputs, long tick) {
        return true;
    }

    static double configuredRate(int repairedMask, int cursedRate, int repairedRate) {
        return Double.POSITIVE_INFINITY;
    }
}
