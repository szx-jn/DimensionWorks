package dev.szx.dimensionworks.rpmlimit.api;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;

/** 齿轮之心的装备与重构进度。 */
public interface IGearHeartProgressService {
    /** Returns 0 when the player has no Gear Heart in its dedicated Curios slot. */
    int equippedStage(Player player);

    enum Fusion { EQUIPPED, ALREADY_FUSED, UNAVAILABLE }

    Fusion fuse(ServerPlayer player);
}
