package dev.szx.dimensionworks.rpmlimit;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Tracks independent external RPM limit modifiers per player. */
final class ExternalRpmRegistry {
    private final Map<UUID, Map<String, Integer>> externalLimits = new ConcurrentHashMap<>();

    void clear() {
        externalLimits.clear();
    }

    boolean put(UUID owner, String source, int sanitizedRpm) {
        Integer previous = limitsFor(owner).put(source, sanitizedRpm);
        return previous == null || previous != sanitizedRpm;
    }

    boolean remove(UUID owner, String source) {
        return limitsFor(owner).remove(source) != null;
    }

    int applyModifiers(UUID owner, int baseEffective, boolean commandOverride) {
        int effective = baseEffective;
        for (Map.Entry<String, Integer> entry : limitsFor(owner).entrySet()) {
            effective = Math.min(effective, PlayerRpmStore.sanitize(entry.getValue()));
        }
        return effective;
    }

    private Map<String, Integer> limitsFor(UUID owner) {
        return externalLimits.computeIfAbsent(owner, ignored -> new ConcurrentHashMap<>());
    }
}
