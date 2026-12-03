package dev.szx.dimensionworks.magicegg;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.entity.player.Player;
import org.junit.jupiter.api.Test;

class SelectionHistoryTest {
    @Test
    void levelsSurviveNbtRoundTripAndPlayerReplacement() throws Exception {
        CompoundTag original = new CompoundTag();
        List<SelectionSession.Choice> expected = List.of(
                new SelectionSession.Choice("minecraft:speed", 255),
                new SelectionSession.Choice("minecraft:poison", 1));
        SelectionHistory.saveChoices(original, expected);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        NbtIo.writeCompressed(original, output);
        CompoundTag reloaded = NbtIo.readCompressed(new ByteArrayInputStream(output.toByteArray()),
                NbtAccounter.create(1_048_576));
        CompoundTag replacement = new CompoundTag();
        CompoundTag otherMod = new CompoundTag();
        otherMod.putBoolean("other_mod_state", true);
        replacement.put(Player.PERSISTED_NBT_TAG, otherMod);
        SelectionHistory.copy(reloaded, replacement);
        assertEquals(expected, SelectionHistory.readChoices(replacement));
        assertEquals(List.of("minecraft:speed", "minecraft:poison"), SelectionHistory.read(replacement));
        assertTrue(replacement.getCompound(Player.PERSISTED_NBT_TAG).getBoolean("other_mod_state"));
        assertTrue(SelectionHistory.exists(replacement));
    }

    @Test
    void oldIdOnlyHistoryIsReadAsOriginalLevelFive() {
        CompoundTag data = new CompoundTag();
        CompoundTag persisted = new CompoundTag();
        ListTag legacy = new ListTag();
        legacy.add(StringTag.valueOf("minecraft:speed"));
        persisted.put("dw_magic_century_egg_last_selection", legacy);
        data.put(Player.PERSISTED_NBT_TAG, persisted);

        assertTrue(SelectionHistory.exists(data));
        assertEquals(List.of(new SelectionSession.Choice("minecraft:speed", 5)),
                SelectionHistory.readChoices(data));
        SelectionHistory.saveChoices(data, SelectionHistory.readChoices(data));
        assertEquals(List.of(new SelectionSession.Choice("minecraft:speed", 5)),
                SelectionHistory.readChoices(data));
    }

    @Test
    void emptySelectionIsDistinguishedFromFirstUseAndReplacesPreviousChoice() {
        CompoundTag data = new CompoundTag();
        assertFalse(SelectionHistory.exists(data));
        SelectionHistory.saveChoices(data, List.of(new SelectionSession.Choice("minecraft:speed", 12)));
        SelectionHistory.saveChoices(data, List.of());
        assertTrue(SelectionHistory.exists(data));
        assertEquals(List.of(), SelectionHistory.readChoices(data));
        CompoundTag replacement = new CompoundTag();
        SelectionHistory.copy(data, replacement);
        assertTrue(SelectionHistory.exists(replacement));
        assertEquals(List.of(), SelectionHistory.readChoices(replacement));
    }
}
