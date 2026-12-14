package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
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
    private static final ResourceLocation GEAR_HEART_EQUIPPED_ADVANCEMENT =
        ResourceLocation.fromNamespaceAndPath("dimensionworks_rpm_limit", "gear_heart_equipped");
    private static final String GEAR_HEART_EQUIPPED_CRITERION = "gear_heart_equipped";
    static final ResourceLocation RECONSTRUCTION =
        ResourceLocation.fromNamespaceAndPath(DimensionWorksRpmLimit.MOD_ID, "reconstruction");

    private static final String[] CURSE_KEYS = {
        "tooltip.kubejs.gear_heart.curse.rotation_speed",
        "tooltip.kubejs.gear_heart.curse.create_capacity",
        "tooltip.kubejs.gear_heart.curse.mek_ore_operations",
        "tooltip.kubejs.gear_heart.curse.ae_crafting_jobs",
        "tooltip.kubejs.gear_heart.curse.cross_process",
        "tooltip.kubejs.gear_heart.curse.active_machines",
        "tooltip.kubejs.gear_heart.curse.final_production"
    };
    private static final int[] CURSE_BITS = {
        GearHeartState.ROTATION_SPEED,
        GearHeartState.CREATE_CAPACITY,
        GearHeartState.MEK_ORE_OPERATIONS,
        GearHeartState.AE_CRAFTING_JOBS,
        GearHeartState.CROSS_PROCESS,
        GearHeartState.ACTIVE_MACHINES,
        GearHeartState.FINAL_PRODUCTION
    };
    private static final String[] REPAIRED_KEYS = {
        "tooltip.kubejs.gear_heart.repaired.rotation_speed",
        "tooltip.kubejs.gear_heart.repaired.create_capacity",
        "tooltip.kubejs.gear_heart.repaired.mek_ore_operations",
        "tooltip.kubejs.gear_heart.repaired.ae_crafting_jobs",
        "tooltip.kubejs.gear_heart.repaired.cross_process",
        "tooltip.kubejs.gear_heart.repaired.active_machines",
        "tooltip.kubejs.gear_heart.repaired.final_production"
    };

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
        server.execute(() -> {
            if (server.getPlayerList().getPlayer(player.getUUID()) != player) return;
            GearHeartEffects.ensureGearHeartSlots(player);
            if (!GearHeartEffects.hasEquippedHeart(player)) {
                return;
            }

            var advancement = server.getAdvancements().get(GEAR_HEART_EQUIPPED_ADVANCEMENT);
            if (advancement == null) {
                throw new IllegalStateException(
                    "Missing Gear Heart starter advancement " + GEAR_HEART_EQUIPPED_ADVANCEMENT
                );
            }
            player.getAdvancements().award(advancement, GEAR_HEART_EQUIPPED_CRITERION);
            recordReconstruction(player);
        });
    }

    // 仅在登录和重构成功时补记。FTB 背包扫描看不到饰品槽和已用掉的芯片。
    static void recordReconstruction(ServerPlayer player) {
        var heart = GearHeartEffects.equippedHeart(player).orElseThrow();
        int stage = GearHeartState.isFullyReleased(heart) ? GearHeartState.REPAIR_STAGES
            : GearHeartState.repairStage(GearHeartState.getRepairedMask(heart));
        if (stage == 0) return;
        var record = player.server.getAdvancements().get(RECONSTRUCTION);
        if (record == null) {
            throw new IllegalStateException("缺少齿轮之心重构进度 " + RECONSTRUCTION);
        }
        for (int i = 1; i <= stage; i++) {
            player.getAdvancements().award(record, "stage_" + i);
        }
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

        boolean fullyReleased = GearHeartState.isFullyReleased(stack);
        int repairedMask = fullyReleased ? GearHeartState.ALL_CURSES : GearHeartState.getRepairedMask(stack);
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
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.rotation_stage",
            GearHeartState.repairStage(repairedMask), RpmLimitConfig.gearHeartRotationLimit(repairedMask))
            .withStyle(ChatFormatting.AQUA));

        if (fullyReleased) {
            event.getToolTip().add(Component.empty());
            event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.blessed_header")
                .withStyle(ChatFormatting.GOLD));
            event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.blessed")
                .withStyle(ChatFormatting.GREEN));
            return;
        }

        if (!GearHeartState.isDamagedGearHeart(stack)) {
            return;
        }

        event.getToolTip().add(Component.empty());
        event.getToolTip().add(Component.translatable("tooltip.kubejs.gear_heart.curse_header")
            .withStyle(ChatFormatting.DARK_RED));

        int repaired = GearHeartState.getRepairedMask(stack);
        for (int i = 0; i < CURSE_KEYS.length; i++) {
            boolean isRepaired = (repaired & CURSE_BITS[i]) != 0;
            String key = isRepaired ? REPAIRED_KEYS[i] : CURSE_KEYS[i];
            MutableComponent line = i == 0
                ? Component.translatable(key, RpmLimitConfig.gearHeartRotationLimit(repaired))
                : Component.translatable(key);
            event.getToolTip().add(line.withStyle(isRepaired ? ChatFormatting.GREEN : ChatFormatting.RED));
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

        int repairBit = GearHeartState.repairBitForFragment(event.getItemStack());
        if (repairBit == 0) {
            return;
        }

        GearHeartEffects.RepairResult result =
            GearHeartEffects.repairEquippedCurse(player, repairBit);
        switch (result) {
            case REPAIRED -> {
                if (!player.isCreative()) {
                    event.getItemStack().shrink(1);
                }
                recordReconstruction(player);
                player.displayClientMessage(
                    Component.translatable("message.kubejs.gear_heart.repair.success"), true
                );
            }
            case ALREADY_REPAIRED -> player.displayClientMessage(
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
