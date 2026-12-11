package dev.szx.dimensionworks.airtightheart.logic;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirtightUpgradePolicyTest {
    @Test
    void pinsSixUpgradeUnlocksForEachArmorPosition() {
        assertEquals(24, AirtightUpgradePolicy.upgrades().size());
        for (AirtightUpgradePolicy.Armor armor : List.of(
            AirtightUpgradePolicy.HELMET,
            AirtightUpgradePolicy.CHESTPLATE,
            AirtightUpgradePolicy.LEGGINGS,
            AirtightUpgradePolicy.BOOTS
        )) {
            assertEquals(6, AirtightUpgradePolicy.upgradesForArmor(armor.itemId()).size(), armor.itemId());
        }
        assertEquals(2, AirtightUpgradePolicy.find("createcraftedbeginning:goggles").orElseThrow().unlockStage());
        assertEquals(7, AirtightUpgradePolicy.find("createcraftedbeginning:creative_flight").orElseThrow().unlockStage());
    }

    @Test
    void permitsOnlyUnlockedPluginsAndAtMostTwoEnabledPerArmor() {
        String helmet = AirtightUpgradePolicy.HELMET.itemId();
        String goggles = "createcraftedbeginning:goggles";
        String vision = "createcraftedbeginning:vision";
        String waterBreathing = "createcraftedbeginning:water_breathing";

        assertFalse(AirtightUpgradePolicy.canEnable(1, helmet, goggles, List.of()));
        assertTrue(AirtightUpgradePolicy.canEnable(2, helmet, goggles, List.of()));
        assertTrue(AirtightUpgradePolicy.canEnable(4, helmet, waterBreathing, List.of(goggles)));
        assertFalse(AirtightUpgradePolicy.canEnable(4, helmet, waterBreathing, List.of(goggles, vision)));
        assertTrue(AirtightUpgradePolicy.canEnable(4, helmet, vision, List.of(goggles, vision)));
    }

    @Test
    void countsOnlyTheCurrentArmorPosition() {
        assertEquals(1, AirtightUpgradePolicy.enabledCount(AirtightUpgradePolicy.HELMET.itemId(), List.of(
            "createcraftedbeginning:goggles",
            "createcraftedbeginning:elytra"
        )));
    }
}
