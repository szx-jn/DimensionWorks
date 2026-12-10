package dev.szx.dimensionworks.rpmlimit;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;
import top.theillusivec4.curios.api.type.capability.ICuriosItemHandler;

/** KubeJS entry point for the future Gear Heart awakening event. */
public final class GearHeartApi {
    private GearHeartApi() {}

    /**
     * Awakens the equipped, non-final Gear Heart: it becomes named "Gear Heart" and gains glint.
     * Returns false if the player or an eligible equipped heart is unavailable.
     */
    public static boolean awaken(ServerPlayer player) {
        if (player == null) {
            return false;
        }
        Optional<ICuriosItemHandler> maybeInventory = CuriosApi.getCuriosInventory(player);
        if (maybeInventory.isEmpty()) {
            return false;
        }

        ICuriosItemHandler inventory = maybeInventory.get();
        for (SlotResult result : inventory.findCurios(GearHeartState.SLOT_ID)) {
            ItemStack stack = result.stack();
            if (!GearHeartState.isNormalGearHeart(stack)) {
                continue;
            }
            if (!GearHeartState.awaken(stack)) {
                return false;
            }
            inventory.setEquippedCurio(
                result.slotContext().identifier(),
                result.slotContext().index(),
                stack
            );
            return true;
        }
        return false;
    }
}
