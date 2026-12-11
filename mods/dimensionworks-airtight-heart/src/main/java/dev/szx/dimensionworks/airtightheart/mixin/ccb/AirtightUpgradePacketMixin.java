package dev.szx.dimensionworks.airtightheart.mixin.ccb;

import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import dev.szx.dimensionworks.airtightheart.compat.ccb.AirtightArmorState;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradableMenu;
import net.ty.createcraftedbeginning.content.airtights.airtightarmors.AirtightArmorMenu;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradePacket;
import net.ty.createcraftedbeginning.content.airtights.airtightupgrades.AirtightUpgradeStatus;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = AirtightUpgradePacket.class, remap = false)
abstract class AirtightUpgradePacketMixin {
    @Shadow(remap = false) public abstract boolean install();

    @Shadow(remap = false) public abstract ResourceLocation id();

    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private void dimensionworks$enforceGearHeartRules(ServerPlayer player, CallbackInfo callback) {
        AirtightUpgradePolicy.Upgrade upgrade = AirtightUpgradePolicy.upgrade(id().toString()).orElse(null);
        if (upgrade == null) {
            return;
        }

        AbstractContainerMenu container = player.containerMenu;
        if (!(container instanceof AirtightUpgradableMenu menu)) {
            return;
        }
        AirtightUpgradePacket packet = (AirtightUpgradePacket) (Object) this;
        if (menu.containerId != packet.containerId() || !menu.stillValid(player)) {
            return;
        }

        if (!(menu instanceof AirtightArmorMenu armorMenu)
            || !upgrade.armor().itemId().equals(BuiltInRegistries.ITEM.getKey(
                ((MenuBaseAccessor) menu).dimensionworks$contentHolder().getItem()).toString())) {
            return;
        }
        int stage = GearHeartProgressServices.equippedStage(player);
        net.minecraft.world.item.ItemStack contentHolder =
            ((MenuBaseAccessor) menu).dimensionworks$contentHolder();
        if (AirtightArmorState.normalizeStack(contentHolder, stage)) {
            player.getInventory().setChanged();
        }
        armorMenu.updateStatus(contentHolder);

        if (install()) {
            if (stage < AirtightUpgradePolicy.HEART_STAGE_FOR_GAS) {
                return;
            }
            player.displayClientMessage(Component.literal("这些插件已由齿轮之心自动安装，无需消耗材料。"), true);
            sync(menu, player, id());
            callback.cancel();
            return;
        }

        List<AirtightUpgradeStatus> statuses = menu.getCurrentStatusList();
        AirtightUpgradeStatus target = statuses.stream()
            .filter(status -> status.id().equals(id()))
            .findFirst()
            .orElse(null);
        if (target == null || !target.isInstalled()) {
            player.displayClientMessage(Component.literal("当前插件尚未同步为已安装，请重新打开气密装备界面。"), true);
            sync(menu, player, id());
            callback.cancel();
            return;
        }

        if (target.isEnabled()) {
            return;
        }

        List<String> enabledIds = new ArrayList<>();
        for (AirtightUpgradeStatus status : statuses) {
            if (status.isInstalled() && status.isEnabled()) {
                enabledIds.add(status.id().toString());
            }
        }
        if (!AirtightUpgradePolicy.canEnable(stage, upgrade.armor().itemId(), upgrade.id(), enabledIds)) {
            if (stage < upgrade.unlockStage()) {
                player.displayClientMessage(Component.literal("该插件需要齿轮之心达到第 " + upgrade.unlockStage() + " 阶段后才能启用。"), true);
            } else {
                player.displayClientMessage(Component.literal("当前装备可使用插件已达上限，每件装备最多同时启用两个插件。"), true);
            }
            sync(menu, player, id());
            callback.cancel();
        }
    }

    private static void sync(AirtightUpgradableMenu menu, ServerPlayer player, ResourceLocation upgradeId) {
        ((AirtightUpgradableMenuAccessor) menu).dimensionworks$syncToClient(player, upgradeId);
    }
}
