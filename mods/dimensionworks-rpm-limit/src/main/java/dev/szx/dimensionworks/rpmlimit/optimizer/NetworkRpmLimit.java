package dev.szx.dimensionworks.rpmlimit.optimizer;

import com.simibubi.create.content.kinetics.KineticNetwork;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.szx.dimensionworks.rpmlimit.RpmLimitConfig;
import dev.szx.dimensionworks.rpmlimit.RpmLimitManager;
import dev.szx.dimensionworks.rpmlimit.api.IRuntimeKineticMember;
import java.util.Map;
import java.util.WeakHashMap;

/** Cache topology size and owner limits, never the current speed or overload flag. */
public final class NetworkRpmLimit {
    private record CachedLimit(int ownerLimit, int physicalSize) {}
    private static final Map<KineticNetwork, CachedLimit> LIMITS = new WeakHashMap<>();
    private NetworkRpmLimit() {}
    public static int limit(KineticBlockEntity member) {
        if (member.getLevel() == null || !member.hasNetwork()) return RpmLimitManager.fallbackIndividualLimit(member);
        if (member.getLevel().isClientSide) {
            int synced = member.getPersistentData().getInt("DWNetworkRpmLimit");
            return synced > 0 ? synced : RpmLimitManager.fallbackIndividualLimit(member);
        }
        KineticNetwork network = member.getOrCreateNetwork();
        CachedLimit cached = LIMITS.get(network);
        if (cached == null) {
            int minimum = Integer.MAX_VALUE;
            // Create's size includes its persisted unloaded-member balance. Runtime adapters are
            // synthetic graph members, not physical structures, and are excluded from the count.
            int physicalSize = network.getSize();
            for (KineticBlockEntity participant : network.members.keySet()) {
                if (participant instanceof IRuntimeKineticMember) {
                    physicalSize--;
                    continue;
                }
                if (RpmLimitManager.directOwner(participant) != null
                    && participant.getLevel() != null
                    && !participant.isRemoved() && participant.getLevel().hasChunkAt(participant.getBlockPos())
                    && participant.getLevel().getBlockEntity(participant.getBlockPos()) == participant)
                    minimum = Math.min(minimum, RpmLimitManager.individualLimit(participant));
            }
            int ownerLimit = minimum == Integer.MAX_VALUE ? RpmLimitConfig.DEFAULT_RPM.get() : minimum;
            cached = new CachedLimit(ownerLimit, Math.max(0, physicalSize));
            LIMITS.put(network, cached);
        }
        int ownerLimit = RpmLimitManager.directOwner(member) == null ? cached.ownerLimit()
            : Math.min(RpmLimitManager.fallbackIndividualLimit(member), cached.ownerLimit());
        return NetworkSizePenalty.rpmLimit(ownerLimit, cached.physicalSize());
    }
    public static void invalidate(KineticNetwork network) { LIMITS.remove(network); }
}
