package dev.szx.dimensionworks.airtightheart.compat.ccb;

import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import net.minecraft.resources.ResourceLocation;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradeStatus;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AirtightArmorStateTest {
    private static final ResourceLocation HELMET = ResourceLocation.parse(AirtightUpgradePolicy.HELMET.itemId());
    private static final String GOGGLES = "createcraftedbeginning:goggles";
    private static final String VISION = "createcraftedbeginning:vision";
    private static final String WATER_BREATHING = "createcraftedbeginning:water_breathing";

    @Test
    void reusesNormalizedListsForEveryArmorAndStage() {
        for (AirtightUpgradePolicy.Armor armor : List.of(
            AirtightUpgradePolicy.HELMET, AirtightUpgradePolicy.CHESTPLATE,
            AirtightUpgradePolicy.LEGGINGS, AirtightUpgradePolicy.BOOTS
        )) {
            ResourceLocation armorId = ResourceLocation.parse(armor.itemId());
            for (int stage = 0; stage <= 7; stage++) {
                List<AirtightUpgradeStatus> saved = AirtightUpgradePolicy.upgradesForArmor(armor.itemId())
                    .stream().map(upgrade -> status(upgrade.id(), false, true)).toList();
                assertSame(saved, AirtightArmorState.normalizeStatuses(armorId, saved, stage));
            }
        }
    }

    @Test
    void installsAtFirstStageAndDisablesLockedPluginsWithoutUndoingInstallation() {
        List<AirtightUpgradeStatus> initial = helmetStatuses(false);
        List<AirtightUpgradeStatus> installed = normalize(initial, 1);
        assertNotSame(initial, installed);
        assertTrue(installed.stream().allMatch(AirtightUpgradeStatus::isInstalled));
        assertSame(installed, normalize(installed, 1));

        List<AirtightUpgradeStatus> enabled = new ArrayList<>(installed);
        enabled.set(0, status(GOGGLES, true, true));
        enabled.set(1, status(VISION, true, true));
        assertSame(enabled, normalize(enabled, 3));

        List<AirtightUpgradeStatus> stageTwo = normalize(enabled, 2);
        assertTrue(stageTwo.get(0).isEnabled());
        assertFalse(stageTwo.get(1).isEnabled());
        assertSame(enabled.get(0), stageTwo.get(0));
        assertSame(enabled.get(2), stageTwo.get(2));

        List<AirtightUpgradeStatus> unequipped = normalize(stageTwo, 0);
        assertTrue(unequipped.stream().allMatch(AirtightUpgradeStatus::isInstalled));
        assertFalse(unequipped.stream().anyMatch(AirtightUpgradeStatus::isEnabled));
        assertSame(unequipped, normalize(unequipped, 0));
    }

    @Test
    void doesNotEnableAnUninstalledPluginWithoutTheHeart() {
        List<AirtightUpgradeStatus> saved = helmetStatuses(false);
        saved.set(0, status(GOGGLES, true, false));

        List<AirtightUpgradeStatus> normalized = normalize(saved, 0);
        assertFalse(normalized.get(0).isInstalled());
        assertFalse(normalized.get(0).isEnabled());
        assertSame(normalized, normalize(normalized, 0));
    }

    @Test
    void keepsTheFirstTwoEnabledPluginsInPolicyOrder() {
        List<AirtightUpgradeStatus> saved = helmetStatuses(true);
        saved.set(0, status(GOGGLES, true, true));
        saved.set(1, status(VISION, true, true));
        saved.set(2, status(WATER_BREATHING, true, true));
        Collections.reverse(saved);

        List<AirtightUpgradeStatus> normalized = normalize(saved, 7);
        assertEquals(List.of(GOGGLES, VISION), normalized.stream()
            .filter(AirtightUpgradeStatus::isEnabled).map(status -> status.id().toString()).toList());
        assertSame(normalized, normalize(normalized, 7));
    }

    @Test
    void fillsMissingKnownUpgradesAndPreservesUnknownRecordsInOrder() {
        AirtightUpgradeStatus extraOne = status("othermod:upgrade", true, false);
        AirtightUpgradeStatus extraTwo = status("othermod:upgrade", false, true);
        AirtightUpgradeStatus goggles = status(GOGGLES, true, true);

        List<AirtightUpgradeStatus> normalized = normalize(List.of(extraOne, goggles, extraTwo), 2);
        assertEquals(8, normalized.size());
        assertSame(goggles, normalized.get(0));
        assertSame(extraOne, normalized.get(6));
        assertSame(extraTwo, normalized.get(7));
        assertTrue(normalized.subList(0, 6).stream().allMatch(AirtightUpgradeStatus::isInstalled));
        assertSame(normalized, normalize(normalized, 2));
    }

    @Test
    void usesTheLastKnownStatusAndRemovesDuplicateKnownRecords() {
        List<AirtightUpgradeStatus> saved = helmetStatuses(true);
        saved.set(0, status(GOGGLES, false, true));
        AirtightUpgradeStatus finalGoggles = status(GOGGLES, true, true);
        saved.add(finalGoggles);

        List<AirtightUpgradeStatus> normalized = normalize(saved, 7);
        assertEquals(6, normalized.size());
        assertSame(finalGoggles, normalized.get(0));
        assertSame(normalized, normalize(normalized, 7));
    }

    private static List<AirtightUpgradeStatus> normalize(List<AirtightUpgradeStatus> statuses, int stage) {
        return AirtightArmorState.normalizeStatuses(HELMET, statuses, stage);
    }

    private static List<AirtightUpgradeStatus> helmetStatuses(boolean installed) {
        List<AirtightUpgradeStatus> statuses = new ArrayList<>();
        for (AirtightUpgradePolicy.Upgrade upgrade :
            AirtightUpgradePolicy.upgradesForArmor(AirtightUpgradePolicy.HELMET.itemId())) {
            statuses.add(status(upgrade.id(), false, installed));
        }
        return statuses;
    }

    private static AirtightUpgradeStatus status(String id, boolean enabled, boolean installed) {
        return new AirtightUpgradeStatus(ResourceLocation.parse(id), enabled, installed);
    }
}
