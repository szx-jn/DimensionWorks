package dev.szx.dimensionworks.magicegg.client;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class InjectionSequenceTest {
    @Test
    void completesAfterBothPhasesAndSignalsReleaseOnlyOnce() {
        InjectionSequence sequence = new InjectionSequence();
        assertTrue(sequence.start());
        for (int tick = 0; tick < InjectionSequence.INJECTION_TICKS; tick++) {
            assertFalse(sequence.tick());
        }
        assertEquals(InjectionSequence.Stage.BURST, sequence.stage());
        assertEquals(0, sequence.ticks());
        for (int tick = 1; tick < InjectionSequence.BURST_TICKS; tick++) {
            assertFalse(sequence.tick());
        }
        assertTrue(sequence.tick());
        assertEquals(InjectionSequence.Stage.COMPLETE, sequence.stage());
        for (int tick = 0; tick < 200; tick++) assertFalse(sequence.tick());
        assertEquals(InjectionSequence.BURST_TICKS, sequence.ticks());
        assertEquals(1.0f, sequence.progress(1000.0f));
    }

    @Test
    void duplicatePreparedMessagesCannotRestartTheAnimation() {
        InjectionSequence sequence = new InjectionSequence();
        assertFalse(sequence.tick());
        assertTrue(sequence.start());
        sequence.tick();
        assertFalse(sequence.start());
        assertEquals(1, sequence.ticks());
        for (int tick = 1; tick < InjectionSequence.INJECTION_TICKS; tick++) sequence.tick();
        assertFalse(sequence.start());
        for (int tick = 0; tick < InjectionSequence.BURST_TICKS; tick++) sequence.tick();
        assertFalse(sequence.start());
    }

    @Test
    void renderingCannotAdvanceTheSequenceAndInterpolatedProgressIsBounded() {
        InjectionSequence sequence = new InjectionSequence();
        sequence.start();
        for (int frame = 0; frame < 2000; frame++) {
            assertEquals(0.5f / InjectionSequence.INJECTION_TICKS, sequence.progress(0.5f));
        }
        assertEquals(0, sequence.ticks());
        assertEquals(0.0f, sequence.progress(-1000.0f));
        assertEquals(1.0f, sequence.progress(1000.0f));
        for (int tick = 0; tick < InjectionSequence.INJECTION_TICKS; tick++) sequence.tick();
        assertEquals(0.0f, sequence.progress(-1000.0f));
        assertEquals(1.0f, sequence.progress(1000.0f));
    }

    @Test
    void removalDuringEitherPhaseCancelsWithoutReleasingEffects() {
        for (int beforeCancel : new int[] {0, 8, InjectionSequence.INJECTION_TICKS + 2}) {
            InjectionSequence sequence = new InjectionSequence();
            sequence.start();
            for (int tick = 0; tick < beforeCancel; tick++) sequence.tick();
            sequence.cancel();
            sequence.cancel();
            assertEquals(InjectionSequence.Stage.CANCELLED, sequence.stage());
            assertFalse(sequence.start());
            for (int tick = 0; tick < 100; tick++) assertFalse(sequence.tick());
        }
    }

    @Test
    void removalAfterCompletionPreservesTheTerminalState() {
        InjectionSequence sequence = new InjectionSequence();
        sequence.start();
        for (int tick = 0; tick < InjectionSequence.INJECTION_TICKS + InjectionSequence.BURST_TICKS; tick++) {
            sequence.tick();
        }
        sequence.cancel();
        assertEquals(InjectionSequence.Stage.COMPLETE, sequence.stage());
        assertFalse(sequence.tick());
    }
}
