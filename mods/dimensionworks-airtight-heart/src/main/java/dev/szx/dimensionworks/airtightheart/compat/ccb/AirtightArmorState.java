package dev.szx.dimensionworks.airtightheart.compat.ccb;

import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightItemUpgrades;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradeStatus;
import net.ty.createcraftedbeginning.registry.CCBDataComponents;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Keeps carried CCB armor state consistent with the equipped Gear Heart stage. */
public final class AirtightArmorState {
    private record UpgradeRule(ResourceLocation id, int unlockStage) {
    }

    private static final Map<ResourceLocation, List<UpgradeRule>> RULES_BY_ARMOR =
        Map.copyOf(AirtightUpgradePolicy.upgrades().stream().collect(Collectors.groupingBy(
            upgrade -> ResourceLocation.parse(upgrade.armor().itemId()),
            Collectors.mapping(
                upgrade -> new UpgradeRule(ResourceLocation.parse(upgrade.id()), upgrade.unlockStage()),
                Collectors.toUnmodifiableList()
            )
        )));

    private AirtightArmorState() {
    }

    public static void normalizePlayerInventory(Player player) {
        int heartStage = GearHeartProgressServices.equippedStage(player);
        var inventory = player.getInventory();
        boolean changed = false;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            changed |= normalizeStack(inventory.getItem(slot), heartStage);
        }
        if (changed) {
            inventory.setChanged();
        }
    }

    public static boolean normalizeStack(ItemStack stack, int heartStage) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!RULES_BY_ARMOR.containsKey(itemId)) {
            return false;
        }

        List<AirtightUpgradeStatus> saved = stack.get(CCBDataComponents.AIRTIGHT_UPGRADE_STATUS);
        if (saved == null) {
            saved = AirtightItemUpgrades.getDefaultUpgradeList(stack);
        }
        List<AirtightUpgradeStatus> normalized = normalizeStatuses(itemId, saved, heartStage);
        if (normalized == saved) {
            return false;
        }
        stack.set(CCBDataComponents.AIRTIGHT_UPGRADE_STATUS, normalized);
        return true;
    }

    static List<AirtightUpgradeStatus> normalizeStatuses(
        ResourceLocation armorId, List<AirtightUpgradeStatus> saved, int heartStage
    ) {
        List<UpgradeRule> rules = RULES_BY_ARMOR.get(armorId);
        if (isNormalized(saved, rules, heartStage)) {
            return saved;
        }

        List<AirtightUpgradeStatus> normalized = new ArrayList<>(Math.max(saved.size(), rules.size()));
        int enabledCount = 0;
        for (UpgradeRule rule : rules) {
            AirtightUpgradeStatus status = lastStatus(saved, rule.id());
            boolean wasInstalled = status != null && status.isInstalled();
            boolean isInstalled = heartStage >= AirtightUpgradePolicy.HEART_STAGE_FOR_GAS || wasInstalled;
            boolean isUnlocked = heartStage >= rule.unlockStage();
            boolean isEnabled = status != null && status.isEnabled() && isInstalled && isUnlocked;
            if (isEnabled && enabledCount < AirtightUpgradePolicy.MAX_ENABLED_PER_ARMOR) {
                enabledCount++;
            } else {
                isEnabled = false;
            }
            normalized.add(status != null && status.isInstalled() == isInstalled && status.isEnabled() == isEnabled
                ? status : new AirtightUpgradeStatus(rule.id(), isEnabled, isInstalled));
        }
        for (AirtightUpgradeStatus status : saved) {
            if (!isKnownUpgrade(rules, status.id())) {
                normalized.add(status);
            }
        }
        return normalized;
    }

    /** The usual per-tick path reads existing components without rebuilding their values. */
    private static boolean isNormalized(
        List<AirtightUpgradeStatus> saved, List<UpgradeRule> rules, int heartStage
    ) {
        if (saved.size() < rules.size()) {
            return false;
        }
        int enabledCount = 0;
        for (int index = 0; index < rules.size(); index++) {
            UpgradeRule rule = rules.get(index);
            AirtightUpgradeStatus status = saved.get(index);
            if (!rule.id().equals(status.id())
                || (heartStage >= AirtightUpgradePolicy.HEART_STAGE_FOR_GAS && !status.isInstalled())) {
                return false;
            }
            if (status.isEnabled()
                && (!status.isInstalled() || heartStage < rule.unlockStage()
                    || ++enabledCount > AirtightUpgradePolicy.MAX_ENABLED_PER_ARMOR)) {
                return false;
            }
        }
        for (int index = rules.size(); index < saved.size(); index++) {
            if (isKnownUpgrade(rules, saved.get(index).id())) {
                return false;
            }
        }
        return true;
    }

    private static AirtightUpgradeStatus lastStatus(List<AirtightUpgradeStatus> saved, ResourceLocation id) {
        for (int index = saved.size() - 1; index >= 0; index--) {
            AirtightUpgradeStatus status = saved.get(index);
            if (id.equals(status.id())) {
                return status;
            }
        }
        return null;
    }

    private static boolean isKnownUpgrade(List<UpgradeRule> rules, ResourceLocation id) {
        for (int index = 0; index < rules.size(); index++) {
            if (rules.get(index).id().equals(id)) {
                return true;
            }
        }
        return false;
    }
}
