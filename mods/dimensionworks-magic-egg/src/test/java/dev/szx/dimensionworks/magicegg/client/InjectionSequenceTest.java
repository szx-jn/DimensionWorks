package dev.szx.dimensionworks.magicegg.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class InjectionSequenceTest {
    @Test
    void completesWithinOneAndAHalfSecondsAndSignalsReleaseOnlyOnce() {
        AtomicLong clock = new AtomicLong(50_000_000_000L);
        InjectionSequence sequence = new InjectionSequence(clock::get);
        assertTrue(sequence.start());
        clock.addAndGet(InjectionSequence.INJECTION_MILLIS * 1_000_000L);
        assertFalse(sequence.tick());
        assertEquals(InjectionSequence.Stage.BURST, sequence.stage());
        assertEquals(0.0f, sequence.progress());
        clock.addAndGet(InjectionSequence.BURST_MILLIS * 1_000_000L - 1);
        assertFalse(sequence.tick());
        clock.incrementAndGet();
        assertTrue(sequence.tick());
        assertEquals(InjectionSequence.Stage.COMPLETE, sequence.stage());
        assertTrue(InjectionSequence.TOTAL_MILLIS <= 1450);
        for (int tick = 0; tick < 200; tick++) assertFalse(sequence.tick());
        assertEquals(1.0f, sequence.progress());
    }

    @Test
    void duplicatePreparedMessagesCannotRestartTheAnimation() {
        AtomicLong clock = new AtomicLong();
        InjectionSequence sequence = new InjectionSequence(clock::get);
        assertFalse(sequence.tick());
        assertTrue(sequence.start());
        clock.set(300_000_000L);
        assertFalse(sequence.start());
        assertEquals(0.25f, sequence.progress());
        clock.set(InjectionSequence.TOTAL_MILLIS * 1_000_000L);
        assertTrue(sequence.tick());
        assertFalse(sequence.start());
    }

    @Test
    void renderingAdvancesBetweenGameTicksWithoutCompletingOrReleasing() {
        AtomicLong clock = new AtomicLong();
        InjectionSequence sequence = new InjectionSequence(clock::get);
        sequence.start();
        for (int millis = 0; millis < InjectionSequence.INJECTION_MILLIS; millis++) {
            clock.set(millis * 1_000_000L);
            assertEquals((float) millis / InjectionSequence.INJECTION_MILLIS, sequence.progress(), 0.00001f);
            assertEquals(InjectionSequence.Stage.INJECTION, sequence.stage());
        }
        clock.set(1_325_000_000L);
        assertEquals(InjectionSequence.Stage.BURST, sequence.stage());
        assertEquals(0.5f, sequence.progress(), 0.00001f);
        clock.set(10_000_000_000L);
        for (int frame = 0; frame < 200; frame++) {
            assertEquals(InjectionSequence.Stage.BURST, sequence.stage());
            assertEquals(1.0f, sequence.progress());
        }
        assertTrue(sequence.tick());
        assertFalse(sequence.tick());
    }

    @Test
    void delayedTickSkipsExpiredPhasesAndCompletesImmediately() {
        AtomicLong clock = new AtomicLong();
        InjectionSequence sequence = new InjectionSequence(clock::get);
        sequence.start();
        clock.set(2_000_000_000L);
        assertTrue(sequence.tick());
        assertEquals(InjectionSequence.Stage.COMPLETE, sequence.stage());
        assertFalse(sequence.tick());
    }

    @Test
    void removalDuringEitherPhaseCancelsWithoutReleasingEffects() {
        for (int millis : new int[] {0, 400, InjectionSequence.INJECTION_MILLIS + 100}) {
            AtomicLong clock = new AtomicLong();
            InjectionSequence sequence = new InjectionSequence(clock::get);
            sequence.start();
            clock.set(millis * 1_000_000L);
            sequence.tick();
            sequence.cancel();
            sequence.cancel();
            assertEquals(InjectionSequence.Stage.CANCELLED, sequence.stage());
            assertFalse(sequence.start());
            clock.set(10_000_000_000L);
            for (int tick = 0; tick < 100; tick++) assertFalse(sequence.tick());
        }
    }

    @Test
    void removalAfterCompletionPreservesTheTerminalState() {
        AtomicLong clock = new AtomicLong();
        InjectionSequence sequence = new InjectionSequence(clock::get);
        sequence.start();
        clock.set(InjectionSequence.TOTAL_MILLIS * 1_000_000L);
        assertTrue(sequence.tick());
        sequence.cancel();
        assertEquals(InjectionSequence.Stage.COMPLETE, sequence.stage());
        assertFalse(sequence.tick());
    }

    @Test
    void everyCardArrivesAndProducesABoundedPulseRegardlessOfSelectionCount() {
        assertEquals(0.0f, InjectionSequence.absorptionPulse(0.5f, 0));
        for (int count : new int[] {1, 2, 7, 64, 256, 1024}) {
            float previousArrival = -1.0f;
            for (int index = 0; index < count; index++) {
                assertEquals(0.0f, InjectionSequence.cardProgress(0.0f, index, count));
                assertEquals(1.0f, InjectionSequence.cardProgress(1.0f, index, count));
                float arrival = count == 1 ? 0.62f : 0.38f + 0.44f * index / (count - 1);
                assertTrue(arrival > previousArrival);
                previousArrival = arrival;
                assertTrue(InjectionSequence.absorptionPulse(arrival + 0.045f, count) > 0.0f);
            }
            for (int frame = 0; frame <= 200; frame++) {
                float pulse = InjectionSequence.absorptionPulse(frame / 200.0f, count);
                assertTrue(pulse >= 0.0f && pulse <= 1.0f);
            }
            assertEquals(0.0f, InjectionSequence.absorptionPulse(0.0f, count));
            assertEquals(0.0f, InjectionSequence.absorptionPulse(1.0f, count));
        }
    }
}
