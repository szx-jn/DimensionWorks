package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Shared item/state rules for the KubeJS Gear Heart items. */
public final class GearHeartState {

    public static final String SLOT_ID = "gear_heart";
    public static final String REPAIRED_MASK_KEY = "DimensionWorksGearHeartRepaired";
    public static final int REPAIR_STAGES = 7;

    public static final int RECONSTRUCTION_1 = 1;
    public static final int RECONSTRUCTION_2 = 1 << 1;
    public static final int RECONSTRUCTION_3 = 1 << 2;
    public static final int RECONSTRUCTION_4 = 1 << 3;
    public static final int RECONSTRUCTION_5 = 1 << 4;
    public static final int RECONSTRUCTION_6 = 1 << 5;
    public static final int RECONSTRUCTION_7 = 1 << 6;
    public static final int ALL_RECONSTRUCTIONS = RECONSTRUCTION_1 | RECONSTRUCTION_2 | RECONSTRUCTION_3
        | RECONSTRUCTION_4 | RECONSTRUCTION_5 | RECONSTRUCTION_6 | RECONSTRUCTION_7;

    private static final ResourceLocation NORMAL_ID =
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart");
    private static final ResourceLocation ENCHANTED_ID =
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_enchanted");
    private static final ResourceLocation[] REPAIR_FRAGMENT_IDS = {
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_1"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_2"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_3"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_4"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_5"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_6"),
        ResourceLocation.fromNamespaceAndPath("kubejs", "gear_heart_repair_fragment_7")
    };
    private static final int[] REPAIR_FRAGMENT_BITS = {
        RECONSTRUCTION_1,
        RECONSTRUCTION_2,
        RECONSTRUCTION_3,
        RECONSTRUCTION_4,
        RECONSTRUCTION_5,
        RECONSTRUCTION_6,
        RECONSTRUCTION_7
    };

    private GearHeartState() {}

    public static boolean isGearHeart(ItemStack stack) {
        return stack != null && !stack.isEmpty() && isGearHeart(stack.getItem());
    }

    public static boolean isGearHeart(Item item) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
        return NORMAL_ID.equals(id) || ENCHANTED_ID.equals(id);
    }

    public static boolean isEnchantedGearHeart(ItemStack stack) {
        return isItem(stack, ENCHANTED_ID);
    }

    public static boolean isNormalGearHeart(ItemStack stack) {
        return isItem(stack, NORMAL_ID);
    }

    public static boolean isFinalGearHeart(ItemStack stack) {
        return isEnchantedGearHeart(stack);
    }

    public static ItemStack createGearHeart() {
        Item item = BuiltInRegistries.ITEM.getOptional(NORMAL_ID).orElse(null);
        return item == null ? ItemStack.EMPTY : createGearHeart(item);
    }

    static ItemStack createGearHeart(Item item) {
        ItemStack heart = new ItemStack(item);
        heart.set(DataComponents.CUSTOM_DATA, CustomData.of(initialReconstructionTag()));
        heart.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        return heart;
    }

    static boolean awaken(ItemStack stack) {
        if (!isGearHeart(stack)) {
            return false;
        }
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable("item.kubejs.gear_heart.awakened"));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return true;
    }

    static boolean shouldFillEmptySlot(ItemStack current) {
        return current == null || shouldFillEmptySlot(current.isEmpty());
    }

    static boolean shouldFillEmptySlot(boolean empty) {
        return empty;
    }

    static CompoundTag initialReconstructionTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt(REPAIRED_MASK_KEY, 0);
        return tag;
    }

    public static int fragmentIndexFor(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        for (int i = 0; i < REPAIR_FRAGMENT_IDS.length; i++) {
            if (REPAIR_FRAGMENT_IDS[i].equals(itemId)) {
                return i + 1;
            }
        }
        return 0;
    }

    public static int repairBitForFragment(ItemStack stack) {
        int index = fragmentIndexFor(stack);
        return index == 0 ? 0 : REPAIR_FRAGMENT_BITS[index - 1];
    }

    public static int nextRepairIndex(int repairedMask) {
        int normalized = normalizeMask(repairedMask);
        for (int index = 1; index <= REPAIR_FRAGMENT_BITS.length; index++) {
            if ((normalized & REPAIR_FRAGMENT_BITS[index - 1]) == 0) {
                return index;
            }
        }
        return 0;
    }

    public static boolean canRepair(int repairedMask, int fragmentIndex) {
        return fragmentIndex >= 1
            && fragmentIndex <= REPAIR_FRAGMENT_BITS.length
            && nextRepairIndex(repairedMask) == fragmentIndex;
    }

    public static int repairStage(int repairedMask) {
        int normalized = normalizeMask(repairedMask);
        int stage = 0;
        for (int bit : REPAIR_FRAGMENT_BITS) {
            if ((normalized & bit) == 0) break;
            stage++;
        }
        return stage;
    }

    /** Attack damage grows linearly from 1x to 2x across the seven reconstruction stages. */
    public static double attackDamageMultiplier(int repairedMask) {
        return 1.0D + (double) repairStage(repairedMask) / REPAIR_STAGES;
    }

    /** Haste II at the base stage, then III, IV and V at two-stage intervals. */
    public static int hasteAmplifier(int stage) {
        int boundedStage = Math.max(0, Math.min(REPAIR_STAGES, stage));
        return boundedStage < 2 ? 1 : boundedStage < 4 ? 2 : boundedStage < 7 ? 3 : 4;
    }

    /** Gear Heart interaction reach starts at +3 blocks and gains one per reconstruction. */
    public static double interactionReachBonus(int stage) {
        return 3.0D + Math.max(0, Math.min(REPAIR_STAGES, stage));
    }

    /**
     * Max-health bonus in health points. The first six chips add 3 HP (1.5 hearts)
     * each; the seventh adds 2 HP (one heart), reaching exactly 40 HP / 20 hearts.
     */
    public static double maxHealthBonus(int repairedMask) {
        int stage = repairStage(repairedMask);
        return stage == REPAIR_STAGES ? 20.0D : stage * 3.0D;
    }

    public static boolean isFullyReconstructedMask(int repairedMask) {
        return normalizeMask(repairedMask) == ALL_RECONSTRUCTIONS;
    }

    public static boolean isFullyReconstructed(ItemStack stack) {
        return isFinalGearHeart(stack)
            || isFullyReconstructedMask(getRepairedMask(stack));
    }

    public static int normalizeMask(int repairedMask) {
        return repairedMask & ALL_RECONSTRUCTIONS;
    }

    public static ItemStack reopenReconstruction(ItemStack current, int reconstructionIndex) {
        if (current == null || current.isEmpty() || reconstructionIndex < 1 || reconstructionIndex > 7
            || !isGearHeart(current)) {
            return ItemStack.EMPTY;
        }

        Item normalItem = BuiltInRegistries.ITEM.getOptional(NORMAL_ID).orElse(null);
        if (normalItem == null) {
            return ItemStack.EMPTY;
        }

        int bit = REPAIR_FRAGMENT_BITS[reconstructionIndex - 1];
        ItemStack reopened = current.transmuteCopy(normalItem, 1);
        setRepairedMask(reopened, getRepairedMask(current) & ~bit);
        return reopened;
    }

    public static ItemStack finalizeReconstruction(ItemStack reconstructed) {
        Item item = BuiltInRegistries.ITEM.getOptional(ENCHANTED_ID).orElse(null);
        if (item == null) {
            return reconstructed;
        }

        ItemStack finalStack = reconstructed.transmuteCopy(item, 1);
        finalStack.remove(DataComponents.CUSTOM_MODEL_DATA);
        setRepairedMask(finalStack, ALL_RECONSTRUCTIONS);
        return finalStack;
    }

    public static int getRepairedMask(ItemStack stack) {
        CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag == null || !tag.contains(REPAIRED_MASK_KEY)) {
            return 0;
        }
        return normalizeMask(tag.getInt(REPAIRED_MASK_KEY));
    }

    public static void setRepairedMask(ItemStack stack, int mask) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putInt(REPAIRED_MASK_KEY, normalizeMask(mask)));
    }

    private static boolean isItem(ItemStack stack, ResourceLocation expected) {
        return stack != null && !stack.isEmpty()
            && expected.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }
}
