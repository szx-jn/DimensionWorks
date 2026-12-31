package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RelayWorldDataTest {
    @Test
    void firstArrivalClaimIsSingleUseAndSaved() {
        var data = new RelayWorldData();

        assertTrue(data.claimFirstArrival());
        assertFalse(data.claimFirstArrival());

        CompoundTag tag = data.save(new CompoundTag(), null);
        assertTrue(RelayWorldData.load(tag).firstArrivalClaimed());
    }
}
