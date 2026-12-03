package dev.szx.dimensionworks.magicegg;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

public final class SelectionHistory {
    private static final String LEGACY_KEY = "dw_magic_century_egg_last_selection";
    private static final String LEVELS_KEY = "dw_magic_century_egg_last_selection_levels";

    private SelectionHistory() {}

    public static boolean exists(CompoundTag data) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        return persisted.contains(LEVELS_KEY, Tag.TAG_LIST) || persisted.contains(LEGACY_KEY, Tag.TAG_LIST);
    }

    /** 新记录读取等级；旧版本只有 ID 时按原有 V 级（5级）迁移。 */
    public static List<SelectionSession.Choice> readChoices(CompoundTag data) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        if (persisted.contains(LEVELS_KEY, Tag.TAG_LIST)) {
            ListTag list = persisted.getList(LEVELS_KEY, Tag.TAG_COMPOUND);
            List<SelectionSession.Choice> choices = new ArrayList<>(list.size());
            for (Tag tag : list) {
                CompoundTag entry = (CompoundTag) tag;
                choices.add(new SelectionSession.Choice(entry.getString("id"), entry.getInt("level")));
            }
            return List.copyOf(choices);
        }
        return persisted.getList(LEGACY_KEY, Tag.TAG_STRING).stream()
                .map(Tag::getAsString)
                .map(id -> new SelectionSession.Choice(id, 5))
                .toList();
    }

    public static List<String> read(CompoundTag data) {
        return readChoices(data).stream().map(SelectionSession.Choice::id).toList();
    }

    public static void saveChoices(CompoundTag data, List<SelectionSession.Choice> choices) {
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        ListTag legacy = new ListTag();
        ListTag levels = new ListTag();
        for (SelectionSession.Choice choice : choices) {
            legacy.add(StringTag.valueOf(choice.id()));
            CompoundTag entry = new CompoundTag();
            entry.putString("id", choice.id());
            entry.putInt("level", choice.level());
            levels.add(entry);
        }
        persisted.put(LEGACY_KEY, legacy);
        persisted.put(LEVELS_KEY, levels);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    /** 保留旧调用方式；仅含 ID 的历史按原有 V 级保存。 */
    public static void save(CompoundTag data, List<String> effects) {
        saveChoices(data, effects.stream().map(id -> new SelectionSession.Choice(id, 5)).toList());
    }

    public static void copy(CompoundTag original, CompoundTag replacement) {
        if (exists(original)) saveChoices(replacement, readChoices(original));
    }
}
