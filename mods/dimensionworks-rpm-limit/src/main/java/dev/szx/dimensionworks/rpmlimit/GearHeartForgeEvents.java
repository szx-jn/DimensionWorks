package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.event.CurioDropsEvent;
import top.theillusivec4.curios.api.event.DropRulesEvent;
import top.theillusivec4.curios.api.type.capability.ICurio;

/** NeoForge and Curios event bridge for Gear Heart behaviour and tooltips. */
public final class GearHeartForgeEvents {

    private GearHeartForgeEvents() {}

    @SubscribeEvent
    public static void ensureGearHeartOnLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        var server = player.getServer();
        if (server == null) {
            return;
        }
        server.execute(() -> GearHeartEffects.ensureGearHeartSlots(player));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void restoreAfterDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player)
            GearHeartEffects.synchronizeAfterDimensionChange(player);
    }

    public static void registerCuriosItems() {
        BuiltInRegistries.ITEM.stream().filter(GearHeartState::isGearHeart)
            .forEach(item -> CuriosApi.registerCurio(item, GearHeartCurioItem.INSTANCE));
    }

    @SubscribeEvent
    public static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!GearHeartState.isGearHeart(stack)) {
            return;
        }

        int repairedMask = GearHeartState.getRepairedMask(stack);
        int stage = GearHeartState.repairStage(repairedMask);
        event.getToolTip().add(Component.empty());
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.base")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.reach_dynamic",
            (int) GearHeartState.interactionReachBonus(stage)).withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.haste_dynamic",
            GearHeartState.hasteAmplifier(stage) + 1).withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.attack_multiplier",
            String.format(java.util.Locale.ROOT, "%.2f", GearHeartState.attackDamageMultiplier(repairedMask)))
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.max_health",
            String.format(java.util.Locale.ROOT, "%.1f", GearHeartState.maxHealthBonus(repairedMask) / 2.0D))
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.night_vision")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.reconstruction_stage",
            stage, GearHeartState.REPAIR_STAGES).withStyle(ChatFormatting.AQUA));
        event.getToolTip().add(Component.empty());
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.reconstruction_header")
            .withStyle(ChatFormatting.GRAY));
        for (int i = 0; i < GearHeartState.REPAIR_STAGES; i++) {
            event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.reconstruction_pending")
                .withStyle(ChatFormatting.GRAY));
        }
    }

    @SubscribeEvent
    public static void rightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        int reconstructionBit = GearHeartState.repairBitForFragment(event.getItemStack());
        if (reconstructionBit == 0) {
            return;
        }

        GearHeartEffects.ReconstructionResult result =
            GearHeartEffects.reconstructEquipped(player, reconstructionBit);
        switch (result) {
            case RECONSTRUCTED -> {
                if (!player.isCreative()) {
                    event.getItemStack().shrink(1);
                }
                player.displayClientMessage(
                    Component.translatable("message.kubejs.gear_heart.repair.success"), true
                );
            }
            case ALREADY_COMPLETE -> player.displayClientMessage(
                Component.translatable("message.kubejs.gear_heart.repair.already_repaired"), true
            );
            case NO_TARGET -> player.displayClientMessage(
                Component.translatable("message.kubejs.gear_heart.repair.no_target"), true
            );
        }

        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void applyOutgoingDamageMultiplier(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer attacker) {
            event.setAmount(event.getAmount() * GearHeartEffects.outgoingDamageMultiplier(attacker));
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void keepOnDeath(DropRulesEvent event) {
        event.addOverride(GearHeartState::isGearHeart, ICurio.DropRule.ALWAYS_KEEP);
    }

    @SubscribeEvent
    public static void removeAnyDeathDrop(CurioDropsEvent event) {
        event.getDrops().removeIf(itemEntity -> GearHeartState.isGearHeart(itemEntity.getItem()));
    }
}
