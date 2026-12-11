package dev.szx.dimensionworks.transfer.territory;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Resolves placed block namespaces for the transfer dimension's Create/Mekanism whitelist. */
public final class TransferAllowedBlockNamespaces {
    private static final Set<String> ROOTS = Set.of("create", "mekanism");

    private TransferAllowedBlockNamespaces() {}

    public static Set<String> resolve(Map<String, Set<String>> dependencies, Set<String> deniedNamespaces) {
        Set<String> allowed = new HashSet<>(ROOTS);
        boolean changed;
        do {
            changed = false;
            for (var entry : dependencies.entrySet()) {
                String modId = entry.getKey();
                if (modId.startsWith("dimensionworks") || modId.equals("kubejs")
                    || deniedNamespaces.contains(modId)) continue;
                if (entry.getValue().stream().anyMatch(allowed::contains)) changed |= allowed.add(modId);
            }
        } while (changed);
        allowed.add("minecraft");
        allowed.removeAll(deniedNamespaces);
        return Set.copyOf(allowed);
    }
}
