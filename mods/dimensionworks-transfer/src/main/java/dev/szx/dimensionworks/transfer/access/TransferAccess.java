package dev.szx.dimensionworks.transfer.access;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** The permanent milestone written by RPM Limit, independent of the equipped item. */
public final class TransferAccess {
    public static final String STAGE_TWO = "dimensionworks_gear_heart_stage_two";

    private TransferAccess() {
    }

    public static boolean unlocked(CompoundTag data) {
        return data.getCompound(Player.PERSISTED_NBT_TAG).getBoolean(STAGE_TWO);
    }
}
