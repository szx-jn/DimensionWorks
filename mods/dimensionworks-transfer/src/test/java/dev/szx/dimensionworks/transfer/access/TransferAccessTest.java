package dev.szx.dimensionworks.transfer.access;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

class TransferAccessTest {
    @Test
    void onlyThePermanentStageTwoMilestoneUnlocksTransfer() {
        CompoundTag data = new CompoundTag();
        data.putBoolean(TransferAccess.STAGE_TWO, true);
        assertFalse(TransferAccess.unlocked(data));
        CompoundTag progress = new CompoundTag();
        progress.putBoolean(TransferAccess.STAGE_TWO, true);
        data.put(Player.PERSISTED_NBT_TAG, progress);
        assertTrue(TransferAccess.unlocked(data));
    }
}
