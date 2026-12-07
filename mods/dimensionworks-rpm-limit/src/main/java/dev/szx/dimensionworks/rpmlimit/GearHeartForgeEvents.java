package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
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

        event.getToolTip().add(Component.empty());
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.base")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.reach")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.haste")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.night_vision")
            .withStyle(ChatFormatting.GREEN));
        event.getToolTip().add(Component.empty());
        for (int i = 0; i < 7; i++) {
            event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.pending_rework")
                .withStyle(ChatFormatting.GRAY));
        }
    }

    // Legacy repair fragments no longer interact with the Gear Heart.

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
