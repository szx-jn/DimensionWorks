package dev.szx.dimensionworks.transfer.territory;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class TransferAllowedBlockNamespacesTest {
    @Test
    void allowsVanillaCreateMekanismAndTheirTransitiveAddonsButRejectsAeAndOtherMods() {
        Map<String, Set<String>> dependencies = Map.of(
            "createaddition", Set.of("create"),
            "create_mekanism", Set.of("create", "mekanism"),
            "mekanismgenerators", Set.of("mekanism"),
            "addon_dependency", Set.of("createaddition"),
            "ae2_addon", Set.of("ae2"),
            "othermod", Set.of("minecraft"),
            "dimensionworks_transfer", Set.of("create", "mekanism")
        );
        Set<String> denied = Set.of("ae2", "ae2_addon");

        Set<String> allowed = TransferAllowedBlockNamespaces.resolve(dependencies, denied);

        assertTrue(allowed.containsAll(Set.of("minecraft", "create", "mekanism", "createaddition",
            "create_mekanism", "mekanismgenerators", "addon_dependency")));
        assertFalse(allowed.contains("ae2"));
        assertFalse(allowed.contains("ae2_addon"));
        assertFalse(allowed.contains("othermod"));
        assertFalse(allowed.contains("dimensionworks_transfer"));
    }
}
