package dev.szx.dimensionworks.transfer.delivery;

import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.items.mobile_packager.PackedMobSpawnEgg;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Plans against copies, stages summons, then commits the recipient's main inventory once. */
public final class ParcelContentsDelivery {
    private ParcelContentsDelivery() {}

    public static boolean deliver(ServerPlayer target, ItemStack box) {
        var contents = PackageItem.getContents(box);
        var inventory = new ItemStackHandler(target.getInventory().items.size());
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            inventory.setStackInSlot(slot, target.getInventory().items.get(slot).copy());
        }
        List<ItemStack> eggs = new ArrayList<>();
        List<ItemStack> packedEggs = new ArrayList<>();
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack stack = contents.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof PackedMobSpawnEgg) packedEggs.add(stack.copy());
            else if (stack.getItem() instanceof SpawnEggItem) eggs.add(stack.copy());
            else if (!ItemHandlerHelper.insertItemStacked(inventory, stack.copy(), false).isEmpty()) return false;
        }

        var level = target.serverLevel();
        BlockPos head = BlockPos.containing(target.getX(), target.getBoundingBox().maxY + .75, target.getZ());
        List<Entity> added = new ArrayList<>();
        for (ItemStack egg : packedEggs) {
            for (int count = 0; count < egg.getCount(); count++) {
                Entity restored = PackedMobSpawnEgg.restoreSnapshot(level, egg, head);
                if (restored == null) {
                    added.forEach(Entity::discard);
                    return false;
                }
                added.addAll(restored.getSelfAndPassengers().toList());
            }
        }
        for (ItemStack egg : eggs) {
            SpawnEggItem spawnEgg = (SpawnEggItem) egg.getItem();
            for (int count = 0; count < egg.getCount(); count++) {
                Entity spawned = spawnEgg.getType(egg).spawn(level, egg, target, head,
                    MobSpawnType.SPAWN_EGG, false, false);
                if (spawned == null) {
                    added.forEach(Entity::discard);
                    return false;
                }
                added.addAll(spawned.getSelfAndPassengers().toList());
            }
        }
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            target.getInventory().items.set(slot, inventory.getStackInSlot(slot));
        }
        target.getInventory().setChanged();
        target.containerMenu.broadcastChanges();
        target.inventoryMenu.broadcastChanges();
        return true;
    }
}
