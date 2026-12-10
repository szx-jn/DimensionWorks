package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

import java.util.Optional;
import java.util.UUID;

/** Runtime effects driven by the equipped Gear Heart. */
public final class GearHeartEffects {

    public enum ReconstructionResult {
        NO_TARGET,
        ALREADY_COMPLETE,
        RECONSTRUCTED
    }

    private static final String RPM_SOURCE = "gear_heart:rpm";
    private static final String BONUS_STATE_KEY = "dimensionworks_gear_heart_bonuses";
    private static final String BONUS_RELEASED_KEY = "dimensionworks_gear_heart_bonus_released";
    private static final String BONUS_HASTE_AMPLIFIER_KEY = "dimensionworks_gear_heart_haste_amplifier";

    private static final ResourceLocation BLOCK_REACH_ID =
        ResourceLocation.fromNamespaceAndPath(DimensionWorksRpmLimit.MOD_ID, "gear_heart_block_reach");
    private static final ResourceLocation ENTITY_REACH_ID =
        ResourceLocation.fromNamespaceAndPath(DimensionWorksRpmLimit.MOD_ID, "gear_heart_entity_reach");
    private static final ResourceLocation ATTACK_DAMAGE_ID =
        ResourceLocation.fromNamespaceAndPath(DimensionWorksRpmLimit.MOD_ID, "gear_heart_attack_damage");
    private static final ResourceLocation MAX_HEALTH_ID =
        ResourceLocation.fromNamespaceAndPath(DimensionWorksRpmLimit.MOD_ID, "gear_heart_max_health");

    private GearHeartEffects() {}

    public static void tickPlayer(ServerPlayer player) {
        Optional<ItemStack> maybeHeart = equippedHeart(player);
        if (maybeHeart.isEmpty()) {
            clearAll(player);
            return;
        }

        ItemStack heart = maybeHeart.get();
        GearHeartMilestones.record(player.getPersistentData(), heart);
        int stage = GearHeartState.repairStage(GearHeartState.getRepairedMask(heart));
        applyBaseBonuses(player, stage);
        applyReconstructionBonuses(player, stage);
        syncQuotaState(player);
    }

    public static void clearPlayer(ServerPlayer player) {
        clearAll(player);
    }

    public static boolean hasQuota(UUID owner) {
        return false;
    }

    public static ReconstructionResult reconstructEquipped(ServerPlayer player, int reconstructionBit) {
        if (reconstructionBit == 0 || Integer.bitCount(reconstructionBit) != 1) {
            return ReconstructionResult.NO_TARGET;
        }

        Optional<ICuriosItemHandler> maybeInventory = CuriosApi.getCuriosInventory(player);
        if (maybeInventory.isEmpty()) {
            return ReconstructionResult.NO_TARGET;
        }

        ICuriosItemHandler inventory = maybeInventory.get();
        for (SlotResult result : inventory.findCurios(GearHeartState.SLOT_ID)) {
            ItemStack stack = result.stack();
            if (GearHeartState.isFullyReconstructed(stack)) {
                return ReconstructionResult.ALREADY_COMPLETE;
            }
            if (!GearHeartState.isNormalGearHeart(stack)) {
                continue;
            }

            int fragmentIndex = Integer.numberOfTrailingZeros(reconstructionBit) + 1;
            int repairedMask = GearHeartState.getRepairedMask(stack);
            if (!GearHeartState.canRepair(repairedMask, fragmentIndex)) {
                return ReconstructionResult.ALREADY_COMPLETE;
            }

            ItemStack repaired = stack.copy();
            GearHeartState.setRepairedMask(repaired, repairedMask | reconstructionBit);
            if (GearHeartState.isFullyReconstructedMask(repairedMask | reconstructionBit)) {
                repaired = GearHeartState.finalizeReconstruction(repaired);
            }

            inventory.setEquippedCurio(
                result.slotContext().identifier(),
                result.slotContext().index(),
                repaired
            );
            tickPlayer(player);
            return ReconstructionResult.RECONSTRUCTED;
        }
        return ReconstructionResult.NO_TARGET;
    }

    public static boolean ensureGearHeartSlots(ServerPlayer player) {
        Optional<ICuriosItemHandler> maybeInventory = CuriosApi.getCuriosInventory(player);
        if (maybeInventory.isEmpty()) {
            return false;
        }

        ICuriosItemHandler inventory = maybeInventory.get();
        var handler = inventory.getStacksHandler(GearHeartState.SLOT_ID).orElse(null);
        if (handler == null) {
            return false;
        }

        boolean changed = false;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack current = handler.getStacks().getStackInSlot(slot);
            if (!GearHeartState.shouldFillEmptySlot(current)) {
                continue;
            }

            ItemStack heart = GearHeartState.createGearHeart();
            if (heart.isEmpty()) {
                continue;
            }
            inventory.setEquippedCurio(GearHeartState.SLOT_ID, slot, heart);
            syncQuotaState(player);
            changed = true;
        }
        return changed;
    }

    private static Optional<ItemStack> equippedHeart(ServerPlayer player) {
        Optional<ICuriosItemHandler> maybeInventory = CuriosApi.getCuriosInventory(player);
        if (maybeInventory.isEmpty()) {
            return Optional.empty();
        }

        ICuriosItemHandler inventory = maybeInventory.get();
        for (SlotResult result : inventory.findCurios(GearHeartState.SLOT_ID)) {
            ItemStack stack = result.stack();
            if (!GearHeartState.isGearHeart(stack)) {
                continue;
            }
            return Optional.of(stack);
        }
        return Optional.empty();
    }

    public static boolean hasEquippedHeart(ServerPlayer player) {
        return equippedHeart(player).isPresent();
    }

    /** Damage scaling is applied through the player's attack-damage attribute modifier. */
    public static float outgoingDamageMultiplier(ServerPlayer player) {
        return 1.0F;
    }

    private static void syncQuotaState(ServerPlayer player) {
        // Gear Heart no longer contributes any industrial quota or RPM restriction.
        RpmLimitApi.removeExternalLimit(player, RPM_SOURCE);
        restoreConfiguredDefaultRpm(player);
    }

    private static void clearAll(ServerPlayer player) {
        RpmLimitApi.removeExternalLimit(player, RPM_SOURCE);
        restoreConfiguredDefaultRpm(player);
        removeBaseBonuses(player);
    }

    private static void restoreConfiguredDefaultRpm(ServerPlayer player) {
        if (RpmLimitManager.hasCommandOverride(player)) return;
        int configuredDefault = RpmLimitConfig.DEFAULT_RPM.get();
        if (RpmLimitApi.getLimit(player) != configuredDefault) {
            RpmLimitManager.setGearHeartDefaultLimit(player, configuredDefault);
        }
    }

    private static void applyBaseBonuses(ServerPlayer player, int stage) {
        player.getPersistentData().putBoolean(BONUS_STATE_KEY, true);
        player.getPersistentData().putBoolean(BONUS_RELEASED_KEY, stage == GearHeartState.REPAIR_STAGES);

        // Base reach is +3 blocks; each completed reconstruction adds exactly one more.
        double reach = GearHeartState.interactionReachBonus(stage);
        addModifier(player, Attributes.BLOCK_INTERACTION_RANGE, BLOCK_REACH_ID, reach);
        addModifier(player, Attributes.ENTITY_INTERACTION_RANGE, ENTITY_REACH_ID, reach);

        // Haste progresses in three deliberate milestones: II -> III -> IV -> V.
        int hasteAmplifier = GearHeartState.hasteAmplifier(stage);
        if (player.getPersistentData().getBoolean(BONUS_STATE_KEY)
            && player.getPersistentData().contains(BONUS_HASTE_AMPLIFIER_KEY)) {
            int previousAmplifier = player.getPersistentData().getInt(BONUS_HASTE_AMPLIFIER_KEY);
            if (previousAmplifier > hasteAmplifier) {
                removeHeartEffect(player, MobEffects.DIG_SPEED, previousAmplifier);
            }
        }
        player.getPersistentData().putInt(BONUS_HASTE_AMPLIFIER_KEY, hasteAmplifier);
        ensureHeartEffect(player, MobEffects.DIG_SPEED, hasteAmplifier);
        // Night Vision remains I for every reconstruction stage.
        ensureHeartEffect(player, MobEffects.NIGHT_VISION, 0);
    }

    private static void applyReconstructionBonuses(ServerPlayer player, int stage) {
        double attackMultiplierBonus = (double) stage / GearHeartState.REPAIR_STAGES;
        int stageMask = stage == GearHeartState.REPAIR_STAGES
            ? GearHeartState.ALL_RECONSTRUCTIONS : (1 << stage) - 1;
        double maxHealthBonus = GearHeartState.maxHealthBonus(stageMask);

        if (attackMultiplierBonus <= 0.0D) {
            removeModifier(player, Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE_ID);
        } else {
            addModifier(player, Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE_ID, attackMultiplierBonus,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        if (maxHealthBonus <= 0.0D) {
            removeModifier(player, Attributes.MAX_HEALTH, MAX_HEALTH_ID);
        } else {
            addModifier(player, Attributes.MAX_HEALTH, MAX_HEALTH_ID, maxHealthBonus);
        }
    }

    private static void ensureHeartEffect(ServerPlayer player, Holder<net.minecraft.world.effect.MobEffect> effect, int amplifier) {
        MobEffectInstance current = player.getEffect(effect);
        // Stronger effects belong to another source; preserve their duration and display flags.
        if (current != null && current.getAmplifier() > amplifier) return;
        if (current != null && current.getAmplifier() == amplifier && current.isInfiniteDuration()
            && !current.isVisible() && current.showIcon()) return;
        player.addEffect(new MobEffectInstance(effect, MobEffectInstance.INFINITE_DURATION, amplifier,
            false, false, true));
    }

    /** The command teleport path rebuilds the client player without resending active effects. */
    public static void synchronizeAfterDimensionChange(ServerPlayer player) {
        tickPlayer(player);
        if (!hasEquippedHeart(player)) return;
        for (var effect : java.util.List.of(MobEffects.DIG_SPEED, MobEffects.NIGHT_VISION)) {
            MobEffectInstance instance = player.getEffect(effect);
            if (instance != null) player.connection.send(
                new net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket(player.getId(), instance, false));
        }
        var attributes = new java.util.ArrayList<AttributeInstance>();
        for (var attribute : java.util.List.of(Attributes.BLOCK_INTERACTION_RANGE, Attributes.ENTITY_INTERACTION_RANGE,
                Attributes.ATTACK_DAMAGE, Attributes.MAX_HEALTH)) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) attributes.add(instance);
        }
        if (!attributes.isEmpty()) player.connection.send(
            new net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket(player.getId(), attributes));
    }

    private static void removeBaseBonuses(ServerPlayer player) {
        AttributeInstance blockReach = player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE);
        if (blockReach != null) {
            blockReach.removeModifier(BLOCK_REACH_ID);
        }
        AttributeInstance entityReach = player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE);
        if (entityReach != null) {
            entityReach.removeModifier(ENTITY_REACH_ID);
        }
        removeModifier(player, Attributes.ATTACK_DAMAGE, ATTACK_DAMAGE_ID);
        removeModifier(player, Attributes.MAX_HEALTH, MAX_HEALTH_ID);

        if (player.getPersistentData().getBoolean(BONUS_STATE_KEY)) {
            int hasteAmplifier = player.getPersistentData().contains(BONUS_HASTE_AMPLIFIER_KEY)
                ? player.getPersistentData().getInt(BONUS_HASTE_AMPLIFIER_KEY)
                : (player.getPersistentData().getBoolean(BONUS_RELEASED_KEY) ? 2 : 1);
            removeHeartEffect(player, MobEffects.DIG_SPEED, hasteAmplifier);
            removeHeartEffect(player, MobEffects.NIGHT_VISION, 0);
            player.getPersistentData().remove(BONUS_STATE_KEY);
            player.getPersistentData().remove(BONUS_RELEASED_KEY);
            player.getPersistentData().remove(BONUS_HASTE_AMPLIFIER_KEY);
        }
    }

    private static void removeHeartEffect(ServerPlayer player, Holder<net.minecraft.world.effect.MobEffect> effect,
                                          int amplifier) {
        MobEffectInstance instance = player.getEffect(effect);
        if (instance != null && instance.getAmplifier() == amplifier
            && instance.getDuration() == MobEffectInstance.INFINITE_DURATION
            && !instance.isAmbient() && !instance.isVisible() && instance.showIcon()) {
            player.removeEffect(effect);
        }
    }

    private static void addModifier(ServerPlayer player,
                                    Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                    ResourceLocation id, double amount) {
        addModifier(player, attribute, id, amount, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void addModifier(ServerPlayer player,
                                    Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                    ResourceLocation id, double amount,
                                    AttributeModifier.Operation operation) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier previous = instance.getModifier(id);
        if (previous != null) {
            if (previous.amount() == amount && previous.operation() == operation) {
                return;
            }
            instance.removeModifier(id);
        }
        instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }

    private static void removeModifier(ServerPlayer player,
                                        Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute,
                                        ResourceLocation id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(id);
        }
    }

}
