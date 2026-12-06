package dev.szx.dimensionworks.transfer.delivery;

import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Server-owned sessions. Restarted flights are lost, never replayed; return points survive. */
public final class ParcelDeliveryState extends SavedData {
    final Map<UUID, Session> sessions = new HashMap<>();
    final Map<UUID, ReturnPoint> returns = new HashMap<>();
    final ParcelSlapController.State slaps = new ParcelSlapController.State();

    public static ParcelDeliveryState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
            new Factory<>(ParcelDeliveryState::new, ParcelDeliveryState::load), "dimensionworks_parcel_delivery");
    }

    public static ParcelDeliveryState load(CompoundTag tag, HolderLookup.Provider provider) {
        ParcelDeliveryState state = new ParcelDeliveryState();
        if (!tag.contains("Returns", Tag.TAG_LIST)) throw new IllegalArgumentException("Missing parcel returns");
        ListTag list = tag.getList("Returns", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            if (!entry.hasUUID("Player") || !entry.contains("Origin", Tag.TAG_COMPOUND)) {
                throw new IllegalArgumentException("Invalid parcel return");
            }
            if (state.returns.putIfAbsent(entry.getUUID("Player"), ReturnPoint.load(entry.getCompound("Origin"))) != null) {
                throw new IllegalArgumentException("Duplicate parcel return");
            }
        }
        return state;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider provider) {
        ListTag list = new ListTag();
        returns.forEach((uuid, origin) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("Player", uuid);
            entry.put("Origin", origin.save());
            list.add(entry);
        });
        tag.put("Returns", list);
        return tag;
    }

    record Session(UUID id, @Nullable UUID target, ReturnPoint origin, Vec3 anchor, Vec3 direction,
                   ItemStack box, boolean leftArm, int started, @Nullable View recipientView, @Nullable View approach) {
        Session atRecipient(View view) {
            return new Session(id, target, origin, anchor, direction, box, leftArm, started, view, approach);
        }

        Session advanceApproach(View next) {
            return new Session(id, target, origin, anchor, direction, box, leftArm, started, recipientView, next);
        }

        ResourceLocation heldDimension() {
            return recipientView == null ? origin.dimension() : recipientView.dimension();
        }

        Vec3 heldPosition() {
            return recipientView == null ? anchor : recipientView.position();
        }
    }

    record View(ResourceLocation dimension, Vec3 position) {}
}
