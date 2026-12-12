package dev.szx.dimensionworks.transfer.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

final class TutorialSavedDataTest {
    @Test
    void presentationStateRoundTripsAlongsideLegacyHandAndLockFields() {
        UUID player = UUID.randomUUID();
        CompoundTag state = new CompoundTag();
        CompoundTag hand = new CompoundTag();
        hand.putString("id", "minecraft:diamond");
        hand.putInt("count", 1);
        state.put("Hand", hand);
        state.putInt("Slot", 4);
        state.putBoolean("Used", false);
        state.putBoolean("Done", false);
        state.putInt("PresentationStage", TutorialPresentationFlow.KEY_PROMPT);
        state.putLong("PresentationStartedAt", 9_321);

        TutorialSavedData savedData = new TutorialSavedData();
        savedData.put(player, state);
        CompoundTag serialized = savedData.save(new CompoundTag(), RegistryAccess.EMPTY);
        TutorialSavedData loaded = TutorialSavedData.load(serialized);
        CompoundTag restored = loaded.get(player);

        assertEquals(state, restored);
        assertEquals(hand, restored.getCompound("Hand"));
        assertEquals(4, restored.getInt("Slot"));
        assertFalse(restored.getBoolean("Used"));
        assertFalse(restored.getBoolean("Done"));
        assertTrue(restored.contains("PresentationStage"));
        assertEquals(9_321, restored.getLong("PresentationStartedAt"));
    }
}
