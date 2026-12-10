package dev.szx.dimensionworks.transfer.tutorial;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.access.TransferAccess;
import dev.szx.dimensionworks.transfer.handler.TransferController;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;

/** Owns the one-time Gear Heart to logistics-dimension tutorial. */
public final class TutorialManager {
    private static final String STAGE_TWO = "dimensionworks_gear_heart_stage_two";
    private static final String SAVED_HAND = "Hand";
    private static final String SAVED_SLOT = "Slot";
    private static final String USED = "Used";
    private static final String DONE = "Done";
    private static final ResourceLocation KEY_ID = ResourceLocation.fromNamespaceAndPath("kubejs", "dimension_key");

    private TutorialManager() {}

    public static boolean locked(ServerPlayer player) {
        CompoundTag state = TutorialSavedData.get(player).get(player.getUUID());
        return state != null && !state.getBoolean(DONE);
    }

    /** The only packet-level action allowed through the tutorial input lock. */
    public static boolean canUseKey(ServerPlayer player) {
        CompoundTag state = TutorialSavedData.get(player).get(player.getUUID());
        return state != null && !state.getBoolean(DONE) && !state.getBoolean(USED)
            && isKey(player.getMainHandItem());
    }

    /** Starts the tutorial exactly once after stage two has been permanently recorded. */
    public static void check(ServerPlayer player) {
        TutorialSavedData savedData = TutorialSavedData.get(player);
        CompoundTag state = savedData.get(player.getUUID());
        if (state != null || player.tickCount % 20 != 0) {
            return;
        }

        boolean milestone = player.getPersistentData()
            .getCompound(Player.PERSISTED_NBT_TAG)
            .getBoolean(STAGE_TWO);
        if (milestone || GearHeartMilestoneAdapter.hasReachedStageTwo(player)) {
            begin(player, savedData);
        }
    }

    /** Keeps all player actions frozen until the key successfully moves them into dw:transfer. */
    public static void tick(ServerPlayer player) {
        TutorialSavedData savedData = TutorialSavedData.get(player);
        CompoundTag state = savedData.get(player.getUUID());
        if (state == null || state.getBoolean(DONE)) {
            return;
        }

        if (player.level().dimension().equals(WDKeys.TRANSFER_LEVEL) && state.getBoolean(USED)) {
            finish(player, state, savedData);
            return;
        }

        if (state.getBoolean(USED) && !ParcelFlight.active(player)) {
            state.putBoolean(USED, false);
            savedData.setDirty();
            TransferNetwork.tutorial(player, true);
        }

        player.getInventory().selected = state.getInt(SAVED_SLOT);
        if (!isKey(player.getMainHandItem())) {
            player.setItemInHand(InteractionHand.MAIN_HAND, createKey());
        }
        player.setDeltaMovement(0, 0, 0);
        player.fallDistance = 0;

        if (!state.getBoolean(USED) && player.tickCount % 40 == 0) {
            TransferNetwork.tutorial(player, true);
        }

        double x = state.getDouble("X");
        double y = state.getDouble("Y");
        double z = state.getDouble("Z");
        if (player.distanceToSqr(x, y, z) > 0.01) {
            player.connection.teleport(x, y, z, player.getYRot(), player.getXRot());
        }
    }

    public static boolean isKey(ItemStack stack) {
        return KEY_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    private static ItemStack createKey() {
        var item = BuiltInRegistries.ITEM.get(KEY_ID);
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** Right-click use is the only operation allowed while locked. */
    public static boolean use(ServerPlayer player) {
        ItemStack usedKey = player.getMainHandItem();
        if (!isKey(usedKey)) {
            return false;
        }

        TutorialSavedData savedData = TutorialSavedData.get(player);
        CompoundTag state = savedData.get(player.getUUID());
        boolean inTutorial = state != null && !state.getBoolean(DONE);
        if (inTutorial && state.getBoolean(USED)) {
            return false;
        }
        boolean alreadyUnlocked = TransferAccess.hasUnlockTag(player);
        player.addTag(TransferAccess.UNLOCK_TAG);
        if (inTutorial) {
            state.putBoolean(USED, true);
            savedData.setDirty();
        }

        boolean entered = inTutorial
            ? TransferController.enterViaKeyFlight(player)
            : TransferController.useFromKey(player);
        if (!entered) {
            if (!alreadyUnlocked) {
                player.removeTag(TransferAccess.UNLOCK_TAG);
            }
            if (inTutorial) {
                state.putBoolean(USED, false);
                savedData.setDirty();
            }
            return false;
        }

        if (!inTutorial) {
            usedKey.shrink(1);
        }
        if (inTutorial) {
            TransferNetwork.tutorial(player, false);
        }
        // The right-click/respawn inventory synchronization must finish before restoring Hand.
        // tick() owns restoration on the following server tick, once the player is in the plot.
        return true;
    }

    private static void begin(ServerPlayer player, TutorialSavedData savedData) {
        ItemStack key = createKey();
        if (key.isEmpty()) {
            return;
        }

        CompoundTag state = new CompoundTag();
        state.put(SAVED_HAND, player.getMainHandItem().saveOptional(player.registryAccess()));
        state.putInt(SAVED_SLOT, player.getInventory().selected);
        state.putDouble("X", player.getX());
        state.putDouble("Y", player.getY());
        state.putDouble("Z", player.getZ());
        savedData.put(player.getUUID(), state);

        player.setItemInHand(InteractionHand.MAIN_HAND, key);
        player.closeContainer();
        TransferNetwork.tutorial(player, true);
    }
    private static void finish(ServerPlayer player, CompoundTag state, TutorialSavedData savedData) {
        if (state.getBoolean(DONE) || !player.level().dimension().equals(WDKeys.TRANSFER_LEVEL)) {
            return;
        }

        player.getInventory().selected = state.getInt(SAVED_SLOT);
        player.setItemInHand(InteractionHand.MAIN_HAND, savedHand(state, player.registryAccess()));
        player.getInventory().setChanged();
        player.inventoryMenu.sendAllDataToRemote();
        if (player.containerMenu != player.inventoryMenu) player.containerMenu.sendAllDataToRemote();
        state.remove(SAVED_HAND);
        state.putBoolean(DONE, true);
        savedData.setDirty();
        TransferNetwork.tutorial(player, false);
    }
    private static ItemStack savedHand(CompoundTag state, net.minecraft.core.HolderLookup.Provider registries) {
        if (!state.contains(SAVED_HAND, net.minecraft.nbt.Tag.TAG_COMPOUND)) throw new IllegalArgumentException("Invalid saved tutorial hand");
        var saved=state.getCompound(SAVED_HAND);
        return saved.isEmpty() ? ItemStack.EMPTY : ItemStack.parse(registries,saved).orElseThrow(()->new IllegalArgumentException("Invalid saved tutorial item"));
    }

}
