package dev.szx.dimensionworks.transfer.tutorial;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.access.TransferAccess;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.handler.TransferController;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import static dev.szx.dimensionworks.transfer.tutorial.TutorialPresentationFlow.*;

/** The tutorial shares the Gear Heart's per-player persistence and never holds an item. */
public final class TutorialManager {
    private static final String STAGE = "dw_transfer_tutorial";
    private static final String STARTED = "dw_transfer_story_started";

    private TutorialManager() {}

    public static int stage(CompoundTag data) {
        CompoundTag progress = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (!progress.contains(STAGE)) return NOT_STARTED;
        int value = progress.getInt(STAGE);
        if (value < STORY || value > COMPLETE) throw new IllegalArgumentException("Invalid tutorial stage: " + value);
        return value;
    }

    public static void setStage(CompoundTag data, int stage) {
        CompoundTag progress = data.getCompound(Player.PERSISTED_NBT_TAG);
        progress.putInt(STAGE, stage);
        data.put(Player.PERSISTED_NBT_TAG, progress);
    }

    public static boolean locked(ServerPlayer player) {
        return stage(player.getPersistentData()) == STORY;
    }

    static void sync(ServerPlayer player) {
        var data = player.getPersistentData();
        int current = stage(data);
        if (!TransferAccess.unlocked(data) || current == COMPLETE) {
            TransferNetwork.tutorialPresentation(player, COMPLETE);
            return;
        }
        if (current == ENTRY_PROMPT && player.level().dimension().equals(WDKeys.TRANSFER_LEVEL)) {
            arrived(player);
            return;
        }
        if (current != ENTRY_PROMPT) {
            if (!player.isAlive() || player.isSpectator() || ParcelFlight.active(player)
                || DispatchController.docked(player) || ParcelDeliveryController.locksMovement(player)) return;
            player.closeContainer();
            player.stopUsingItem();
            setStage(data, STORY);
            data.putInt(STARTED, player.tickCount);
            TransferNetwork.tutorialPresentation(player, STORY);
        } else {
            TransferNetwork.tutorialPresentation(player, ENTRY_PROMPT);
        }
    }

    static void tick(ServerPlayer player) {
        var data = player.getPersistentData();
        int current = stage(data);
        if (current == NOT_STARTED && TransferAccess.unlocked(data)) sync(player);
        if (current == STORY) {
            player.setDeltaMovement(0, 0, 0);
            player.fallDistance = 0;
        }
    }

    public static void completePresentation(ServerPlayer player) {
        var data = player.getPersistentData();
        if (!mayAcknowledgeStory(stage(data), data.getInt(STARTED), player.tickCount)) return;
        data.remove(STARTED);
        setStage(data, ENTRY_PROMPT);
        sync(player);
    }

    public static void requestTransfer(ServerPlayer player) {
        var data = player.getPersistentData();
        if (TransferAccess.unlocked(data) && !mayRequestTransfer(stage(data))) {
            if (stage(data) == NOT_STARTED) sync(player);
            return;
        }
        TransferController.useFromKey(player);
    }

    static void arrived(ServerPlayer player) {
        if (stage(player.getPersistentData()) != ENTRY_PROMPT) return;
        setStage(player.getPersistentData(), COMPLETE);
        TransferNetwork.tutorialPresentation(player, COMPLETE);
    }
}
