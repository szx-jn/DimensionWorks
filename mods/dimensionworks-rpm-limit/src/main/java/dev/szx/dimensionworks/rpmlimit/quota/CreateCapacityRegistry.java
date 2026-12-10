package dev.szx.dimensionworks.rpmlimit.quota;

import com.simibubi.create.content.kinetics.KineticNetwork;
import dev.szx.dimensionworks.rpmlimit.optimizer.NetworkSizePenalty;

/**
 * Compatibility bridge retained for the kinetic-network mixins. Gear Heart Create-capacity
 * quotas have been retired; only the independent physical network-size policy remains.
 */
public final class CreateCapacityRegistry {
    private CreateCapacityRegistry() {
    }

    public static float limitNaturalCapacity(KineticNetwork network, float naturalCapacity) {
        if (network == null || !Float.isFinite(naturalCapacity) || naturalCapacity <= 0.0F) {
            return naturalCapacity;
        }
        return NetworkSizePenalty.capacityLimit(naturalCapacity, network.getSize());
    }

    public static void register(KineticNetwork network, java.util.UUID owner, float naturalCapacity) {
        // No per-owner Gear Heart allocation remains.
    }

    public static void invalidate(KineticNetwork network) {
        // No Gear Heart capacity sample is cached.
    }

    public static void requestReallocation() {
        // No Gear Heart quota allocation needs refreshing.
    }

    public static void clearRemoved() {
        // No Gear Heart capacity samples need lifecycle cleanup.
    }
}
