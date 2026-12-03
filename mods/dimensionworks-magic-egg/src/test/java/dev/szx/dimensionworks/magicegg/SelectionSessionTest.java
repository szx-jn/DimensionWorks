package dev.szx.dimensionworks.magicegg;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SelectionSessionTest {
    private static final List<String> CATALOGUE = List.of("minecraft:speed", "minecraft:levitation", "minecraft:poison");

    @Test
    void prepareValidatesTokenIdsLevelsAndDuplicateEntries() {
        SelectionSession session = new SelectionSession(CATALOGUE, List.of(), false, new CompoundTag());
        assertNull(session.prepare(UUID.randomUUID(), List.of(new SelectionSession.Choice("minecraft:speed", 5))));
        assertNull(session.prepare(session.token(), List.of(new SelectionSession.Choice("missing:effect", 5))));
        assertNull(session.prepare(session.token(), List.of(new SelectionSession.Choice("minecraft:speed", 0))));
        assertNull(session.prepare(session.token(), List.of(new SelectionSession.Choice("minecraft:speed", 256))));
        assertNull(session.prepare(session.token(), List.of(
                new SelectionSession.Choice("minecraft:speed", 1),
                new SelectionSession.Choice("minecraft:speed", 255))));

        assertEquals(List.of(
                new SelectionSession.Choice("minecraft:speed", 255),
                new SelectionSession.Choice("minecraft:poison", 1)),
                session.prepare(session.token(), List.of(
                        new SelectionSession.Choice("minecraft:poison", 1),
                        new SelectionSession.Choice("minecraft:speed", 255))));
    }

    @Test
    void effectsAreNotReleasedUntilPreparedSessionCompletes() {
        SelectionSession session = new SelectionSession(CATALOGUE, List.of(), false, new CompoundTag());
        var choices = List.of(new SelectionSession.Choice("minecraft:speed", 255));
        assertNull(session.complete(session.token()));
        assertEquals(choices, session.prepare(session.token(), choices));
        assertNull(session.prepare(session.token(), choices));
        assertNull(session.complete(UUID.randomUUID()));
        assertEquals(choices, session.complete(session.token()));
        assertNull(session.complete(session.token()));
        assertNull(session.prepare(session.token(), choices));
    }

    @Test
    void reuseUsesServerHistoryIncludingEachLevel() {
        SelectionSession session = new SelectionSession(CATALOGUE, List.of(
                new SelectionSession.Choice("minecraft:poison", 255),
                new SelectionSession.Choice("removed:effect", 3),
                new SelectionSession.Choice("minecraft:speed", 1)), true, new CompoundTag());
        assertEquals(List.of(
                new SelectionSession.Choice("minecraft:speed", 1),
                new SelectionSession.Choice("minecraft:poison", 255)), session.previous());
        assertTrue(session.hasPrevious());
    }

    @Test
    void emptyConfirmationIsValidAndCanBeCompleted() {
        SelectionSession session = new SelectionSession(CATALOGUE, List.of(), false, new CompoundTag());
        assertEquals(List.of(), session.prepare(session.token(), List.of()));
        assertEquals(List.of(), session.complete(session.token()));
    }

    @Test
    void sessionsDoNotShareAuthorization() {
        SelectionSession first = new SelectionSession(CATALOGUE, List.of(), false, new CompoundTag());
        SelectionSession second = new SelectionSession(CATALOGUE, List.of(), false, new CompoundTag());
        var choice = List.of(new SelectionSession.Choice("minecraft:levitation", 42));
        assertNull(second.prepare(first.token(), choice));
        assertEquals(choice, second.prepare(second.token(), choice));
        assertNull(first.complete(second.token()));
        assertEquals(choice, second.complete(second.token()));
    }
}
