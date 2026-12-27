package dev.szx.dimensionworks.magicegg;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

public final class SelectionHistory {
    private static final String LEVELS_KEY = "dw_magic_century_egg_last_selection_levels";

    private SelectionHistory() {}

    public static boolean exists(CompoundTag data) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(LEVELS_KEY, Tag.TAG_LIST);
    }

    public static List<SelectionSession.Choice> readChoices(CompoundTag data) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        ListTag list = persisted.getList(LEVELS_KEY, Tag.TAG_COMPOUND);
        List<SelectionSession.Choice> choices = new ArrayList<>(list.size());
        for (Tag tag : list) {
            CompoundTag entry = (CompoundTag) tag;
            choices.add(new SelectionSession.Choice(entry.getString("id"), entry.getInt("level")));
        }
        return List.copyOf(choices);
    }

    public static void saveChoices(CompoundTag data, List<SelectionSession.Choice> choices) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        ListTag levels = new ListTag();
        for (SelectionSession.Choice choice : choices) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", choice.id());
            entry.putInt("level", choice.level());
            levels.add(entry);
        }
        persisted.put(LEVELS_KEY, levels);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static void copy(CompoundTag original, CompoundTag replacement) {
        if (exists(original)) saveChoices(replacement, readChoices(original));
    }
}
