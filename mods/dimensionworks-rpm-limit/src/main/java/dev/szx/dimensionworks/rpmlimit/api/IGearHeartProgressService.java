package dev.szx.dimensionworks.rpmlimit.api;

import net.minecraft.world.entity.player.Player;

/** Narrow cross-module contract for reading the equipped Gear Heart's reconstruction stage. */
public interface IGearHeartProgressService {
    /** Returns 0 when the player has no Gear Heart in its dedicated Curios slot. */
    int equippedStage(Player player);
}
