package dev.szx.dimensionworks.transfer.delivery;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.items.mobile_packager.PackedMobSpawnEgg;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Plans against copies and returns only the package contents that were not delivered. */
public final class ParcelContentsDelivery {
    private static final int MAX_SHIPS = 3;
    private static final int MAX_MOBS = 64;

    private ParcelContentsDelivery() {}

    static boolean containsLiveCargo(ItemStack box) {
        var contents = PackageItem.getContents(box);
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack stack = contents.getStackInSlot(slot);
            if (!stack.isEmpty() && (stack.getItem() instanceof SpawnEggItem || ParcelCargoPlacement.isShipBottle(stack))) {
                return true;
            }
        }
        return false;
    }

    static boolean overloaded(ItemStack box) {
        var contents = PackageItem.getContents(box);
        int ships = 0;
        int mobs = 0;
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack stack = contents.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof SpawnEggItem) {
                var snapshot = stack.get(DataComponents.ENTITY_DATA);
                int perEgg = stack.getItem() instanceof PackedMobSpawnEgg && snapshot != null
                    ? countMobs(snapshot.copyTag(), MAX_MOBS - mobs) : 1;
                if (stack.getCount() > (MAX_MOBS - mobs) / perEgg) return true;
                mobs += perEgg * stack.getCount();
            } else if (ParcelCargoPlacement.isShipBottle(stack)) {
                if (stack.getCount() > MAX_SHIPS - ships) return true;
                ships += stack.getCount();
            }
        }
        return false;
    }

    private static int countMobs(CompoundTag snapshot, int limit) {
        int count = 1;
        var passengers = snapshot.getList("Passengers", Tag.TAG_COMPOUND);
        for (int i = 0; i < passengers.size() && count <= limit; i++) {
            count += countMobs(passengers.getCompound(i), limit - count);
        }
        return count;
    }

    public static ItemStack deliver(ServerPlayer target, ItemStack box) {
        var contents = PackageItem.getContents(box);
        var inventory = new ItemStackHandler(target.getInventory().items.size());
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            inventory.setStackInSlot(slot, target.getInventory().items.get(slot).copy());
        }
        List<ItemStack> eggs = new ArrayList<>();
        List<ItemStack> bottles = new ArrayList<>();
        for (int slot = 0; slot < contents.getSlots(); slot++) {
            ItemStack stack = contents.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof SpawnEggItem) eggs.add(stack);
            else if (ParcelCargoPlacement.isShipBottle(stack)) bottles.add(stack);
            else if (!ItemHandlerHelper.insertItemStacked(inventory, stack.copy(), false).isEmpty()) return box;
        }

        if (eggs.isEmpty() && bottles.isEmpty()) {
            commitInventory(target, inventory);
            return ItemStack.EMPTY;
        }
        var placement = new ParcelCargoPlacement(target);
        for (ItemStack egg : eggs) {
            for (int count = 0; count < egg.getCount(); count++) {
                if (!placement.spawnEgg(egg)) {
                    placement.rollbackEggs();
                    return box;
                }
            }
        }

        List<ItemStack> unreleased = new ArrayList<>();
        boolean releasedShip = false;
        for (ItemStack bottle : bottles) {
            int failed = 0;
            for (int count = 0; count < bottle.getCount(); count++) {
                if (placement.releaseBottle(withContents(box, List.of(bottle.copyWithCount(1))), bottle)) releasedShip = true;
                else failed++;
            }
            if (failed > 0) unreleased.add(bottle.copyWithCount(failed));
        }
        // A released sub-level cannot be rolled back through the bottle API. Never return it as cargo again.
        if (!unreleased.isEmpty() && !releasedShip) {
            placement.rollbackEggs();
            return box;
        }
        commitInventory(target, inventory);
        return unreleased.isEmpty() ? ItemStack.EMPTY : withContents(box, unreleased);
    }

    private static ItemStack withContents(ItemStack box, List<ItemStack> contents) {
        ItemStack copy = box.copyWithCount(1);
        copy.set(AllDataComponents.PACKAGE_CONTENTS, ItemContainerContents.fromItems(contents));
        return copy;
    }

    private static void commitInventory(ServerPlayer target, ItemStackHandler inventory) {
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            target.getInventory().items.set(slot, inventory.getStackInSlot(slot));
        }
        target.getInventory().setChanged();
        target.containerMenu.broadcastChanges();
        target.inventoryMenu.broadcastChanges();
    }
}
