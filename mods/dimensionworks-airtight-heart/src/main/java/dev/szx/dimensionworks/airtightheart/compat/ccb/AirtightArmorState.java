package dev.szx.dimensionworks.airtightheart.compat.ccb;

import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightItemUpgrades;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgrade;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradeStatus;
import net.ty.createcraftedbeginning.registry.CCBDataComponents;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Keeps carried CCB armor state consistent with the equipped Gear Heart stage. */
public final class AirtightArmorState {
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
        String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        if (!AirtightUpgradePolicy.isAirtightArmor(itemId)) {
            return false;
        }

        List<AirtightUpgrade> upgrades = AirtightItemUpgrades.getAllUpgrades(stack);
        List<AirtightUpgradeStatus> saved = stack.getOrDefault(
            CCBDataComponents.AIRTIGHT_UPGRADE_STATUS,
            AirtightItemUpgrades.getDefaultUpgradeList(stack)
        );
        Map<String, AirtightUpgradeStatus> statusesById = new HashMap<>();
        for (AirtightUpgradeStatus status : saved) {
            statusesById.put(status.id().toString(), status);
        }

        List<AirtightUpgradeStatus> normalized = new ArrayList<>(upgrades.size());
        Set<String> acceptedEnabled = new HashSet<>();
        Set<String> knownIds = new HashSet<>();
        for (AirtightUpgradePolicy.Upgrade policy : AirtightUpgradePolicy.upgradesForArmor(itemId)) {
            knownIds.add(policy.id());
            AirtightUpgradeStatus status = statusesById.get(policy.id());
            boolean wasInstalled = status != null && status.isInstalled();
            boolean isInstalled = heartStage >= AirtightUpgradePolicy.HEART_STAGE_FOR_GAS || wasInstalled;
            boolean isUnlocked = heartStage >= policy.unlockStage();
            boolean isEnabled = status != null && status.isEnabled() && isInstalled && isUnlocked;
            if (isEnabled && acceptedEnabled.size() < AirtightUpgradePolicy.MAX_ENABLED_PER_ARMOR) {
                acceptedEnabled.add(policy.id());
            } else {
                isEnabled = false;
            }
            normalized.add(new AirtightUpgradeStatus(
                net.minecraft.resources.ResourceLocation.parse(policy.id()), isEnabled, isInstalled
            ));
        }
        saved.stream()
            .filter(status -> !knownIds.contains(status.id().toString()))
            .forEach(normalized::add);

        if (!normalized.equals(saved)) {
            stack.set(CCBDataComponents.AIRTIGHT_UPGRADE_STATUS, normalized);
            return true;
        }
        return false;
    }
}
