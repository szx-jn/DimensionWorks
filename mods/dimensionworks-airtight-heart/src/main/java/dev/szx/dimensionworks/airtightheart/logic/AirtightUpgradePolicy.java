package dev.szx.dimensionworks.airtightheart.logic;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Pure stage and per-armor enable rules for the pinned CCB 0.1.1 upgrade set. */
public final class AirtightUpgradePolicy {
    public static final int HEART_STAGE_FOR_GAS = 1;
    public static final int MAX_ENABLED_PER_ARMOR = 2;

    public record Armor(String itemId, String displayKey) {
    }

    public record Upgrade(String id, Armor armor, int unlockStage) {
    }

    public static final Armor HELMET = armor("airtight_helmet", "helmet");
    public static final Armor CHESTPLATE = armor("airtight_chestplate", "chestplate");
    public static final Armor LEGGINGS = armor("airtight_leggings", "leggings");
    public static final Armor BOOTS = armor("airtight_boots", "boots");

    private static final List<Upgrade> UPGRADES = List.of(
        upgrade(HELMET, "goggles", 2),
        upgrade(CHESTPLATE, "elytra", 2),
        upgrade(LEGGINGS, "swift_sneak", 2),
        upgrade(BOOTS, "movement_efficiency", 2),

        upgrade(HELMET, "vision", 3),
        upgrade(CHESTPLATE, "haste", 3),
        upgrade(LEGGINGS, "quick_swimming", 3),
        upgrade(BOOTS, "step_height", 3),

        upgrade(HELMET, "water_breathing", 4),
        upgrade(CHESTPLATE, "invisibility", 4),
        upgrade(LEGGINGS, "cramming_protection", 4),
        upgrade(BOOTS, "jump_strength", 4),

        upgrade(HELMET, "effects_protection", 5),
        upgrade(CHESTPLATE, "regeneration", 5),
        upgrade(LEGGINGS, "blast_resistance", 5),
        upgrade(BOOTS, "fall_protection", 5),

        upgrade(HELMET, "helmet_resistance", 6),
        upgrade(CHESTPLATE, "chestplate_resistance", 6),
        upgrade(LEGGINGS, "projectile_deflection", 6),
        upgrade(BOOTS, "environmental_damage_protection", 6),

        upgrade(HELMET, "spectral", 7),
        upgrade(CHESTPLATE, "creative_flight", 7),
        upgrade(LEGGINGS, "leggings_resistance", 7),
        upgrade(BOOTS, "boots_resistance", 7)
    );
    private static final Map<String, Upgrade> BY_ID = UPGRADES.stream()
        .collect(Collectors.toUnmodifiableMap(Upgrade::id, Function.identity()));
    private static final Map<String, List<Upgrade>> BY_ARMOR = UPGRADES.stream()
        .collect(Collectors.groupingBy(upgrade -> upgrade.armor().itemId(), Collectors.toUnmodifiableList()));

    private AirtightUpgradePolicy() {
    }

    public static List<Upgrade> upgrades() {
        return UPGRADES;
    }

    public static List<Upgrade> upgradesForArmor(String itemId) {
        return BY_ARMOR.getOrDefault(itemId, List.of());
    }

    public static Optional<Upgrade> find(String upgradeId) {
        return Optional.ofNullable(BY_ID.get(upgradeId));
    }

    public static boolean isAirtightArmor(String itemId) {
        return BY_ARMOR.containsKey(itemId);
    }

    public static boolean isUnlocked(int heartStage, String upgradeId) {
        Upgrade upgrade = BY_ID.get(upgradeId);
        return upgrade != null && heartStage >= upgrade.unlockStage();
    }

    public static Optional<Upgrade> upgrade(String upgradeId) {
        return Optional.ofNullable(BY_ID.get(upgradeId));
    }

    public static int enabledCount(String armorItemId, Collection<String> enabledUpgradeIds) {
        if (!isAirtightArmor(armorItemId) || enabledUpgradeIds.isEmpty()) {
            return 0;
        }
        return (int) enabledUpgradeIds.stream()
            .filter(id -> {
                Upgrade upgrade = BY_ID.get(id);
                return upgrade != null && upgrade.armor().itemId().equals(armorItemId);
            })
            .distinct()
            .count();
    }

    public static boolean canEnable(int heartStage, String armorItemId, String upgradeId,
                                    Collection<String> enabledUpgradeIds) {
        Upgrade target = BY_ID.get(upgradeId);
        if (target == null || !target.armor().itemId().equals(armorItemId)
            || heartStage < target.unlockStage()) {
            return false;
        }
        if (enabledUpgradeIds.contains(upgradeId)) {
            return true;
        }
        return enabledCount(armorItemId, enabledUpgradeIds) < MAX_ENABLED_PER_ARMOR;
    }

    private static Armor armor(String path, String displayKey) {
        return new Armor("createcraftedbeginning:" + path, displayKey);
    }

    private static Upgrade upgrade(Armor armor, String path, int stage) {
        return new Upgrade("createcraftedbeginning:" + path, armor, stage);
    }
}
