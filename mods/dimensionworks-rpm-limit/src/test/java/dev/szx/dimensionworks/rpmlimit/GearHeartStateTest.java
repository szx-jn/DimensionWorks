package dev.szx.dimensionworks.rpmlimit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class GearHeartStateTest {

    @Test
    void repairsMustBeStrictlySequential() {
        assertEquals(1, GearHeartState.nextRepairIndex(0));
        assertEquals(3, GearHeartState.nextRepairIndex(0b0000011));
        assertEquals(0, GearHeartState.nextRepairIndex(GearHeartState.ALL_CURSES));

        assertTrue(GearHeartState.canRepair(0, 1));
        assertFalse(GearHeartState.canRepair(0, 2));
        assertTrue(GearHeartState.canRepair(0b0000011, 3));
        assertFalse(GearHeartState.canRepair(0b0000101, 3));
        assertFalse(GearHeartState.canRepair(GearHeartState.ALL_CURSES, 7));
    }

    @Test
    void seventhRepairCompletesTheMask() {
        assertTrue(GearHeartState.isFullyReleasedMask(0b1111111));
        assertFalse(GearHeartState.isFullyReleasedMask(0b0111111));
        assertEquals(0b0101010, GearHeartState.normalizeMask(0b10101010));
    }

    @Test
    void everyRepairUsesItsSpecifiedRotationLimit() {
        int[] expected = {256, 1682, 3109, 4535, 5961, 7387, 8814, 10240};
        for (int stage = 0; stage < expected.length; stage++) {
            int mask = (1 << stage) - 1;
            assertEquals(stage, GearHeartState.repairStage(mask));
            assertEquals(expected[stage], GearHeartState.rotationLimit(mask, 256, 10240));
        }
    }

    @Test
    void missingEarlierRepairsCannotUnlockLaterRotationStages() {
        assertEquals(0, GearHeartState.repairStage(0b1111110));
        assertEquals(2, GearHeartState.repairStage(0b1111011));
        assertEquals(3109, GearHeartState.rotationLimit(0b1111011, 256, 10240));
        assertEquals(7, GearHeartState.repairStage(0b11111111));
    }

    @Test
    void rotationStagesUseLinearInterpolationWithinConfiguredBounds() {
        assertEquals(256, GearHeartState.rotationLimit(0, 256, 320));
        assertEquals(283, GearHeartState.rotationLimit(0b111, 256, 320));
        assertEquals(1353, GearHeartState.rotationLimit(0b11, 256, 4096));
        assertEquals(2999, GearHeartState.rotationLimit(0b11111, 256, 4096));
        assertEquals(320, GearHeartState.rotationLimit(GearHeartState.ALL_CURSES, 256, 320));
        assertEquals(100, GearHeartState.rotationLimit(GearHeartState.ALL_CURSES, 100, 80));
    }

    @Test
    void reconstructionBonusesReachTheSpecifiedCaps() {
        assertEquals(1.0D, GearHeartState.attackDamageMultiplier(0), 0.000001D);
        assertEquals(1.0D + 1.0D / 7.0D, GearHeartState.attackDamageMultiplier(1), 0.000001D);
        assertEquals(2.0D, GearHeartState.attackDamageMultiplier(GearHeartState.ALL_CURSES), 0.000001D);
        assertEquals(0.0D, GearHeartState.maxHealthBonus(0), 0.000001D);
        assertEquals(3.0D, GearHeartState.maxHealthBonus(1), 0.000001D);
        assertEquals(18.0D, GearHeartState.maxHealthBonus(0b0111111), 0.000001D);
        assertEquals(20.0D, GearHeartState.maxHealthBonus(GearHeartState.ALL_CURSES), 0.000001D);
    }

    @Test
    void utilityBonusesProgressAsDesigned() {
        int[] hasteLevels = {2, 2, 3, 3, 4, 4, 4, 5};
        for (int stage = 0; stage <= GearHeartState.REPAIR_STAGES; stage++) {
            assertEquals(hasteLevels[stage], GearHeartState.hasteAmplifier(stage) + 1);
            assertEquals(3.0D + stage, GearHeartState.interactionReachBonus(stage), 0.000001D);
        }
        // Negative stages are clamped to the base stage, which grants Haste II.
        assertEquals(2, GearHeartState.hasteAmplifier(-10) + 1);
        assertEquals(5, GearHeartState.hasteAmplifier(99) + 1);
        assertEquals(10.0D, GearHeartState.interactionReachBonus(99), 0.000001D);
    }

    @Test
    void configOnlyContainsTheSevenIndustrialQuotaFamilies() throws IOException {
        String source = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/RpmLimitConfig.java"));

        assertTrue(source.contains("rotationInitialRpm"));
        assertTrue(source.contains("rotationReleasedRpm"));
        assertTrue(source.contains("createCapacityCursedSu"));
        assertTrue(source.contains("mekOreOperationsCursedPerSecond"));
        assertFalse(source.contains("mekOreOperationsRepairedPerSecond"));
        assertTrue(source.contains("aeCraftingJobsCursed"));
        assertFalse(source.contains("aeCraftingJobsRepaired"));
        assertTrue(source.contains("crossProcessItemsCursedPerSecond"));
        assertTrue(source.contains("crossProcessItemsRepairedPerSecond"));
        assertTrue(source.contains("activeMachinesCursed"));
        assertTrue(source.contains("activeMachinesRepaired"));
        assertTrue(source.contains("finalProductionItemsCursedPerSecond"));
        assertTrue(source.contains("finalProductionItemsRepairedPerSecond"));

        assertFalse(source.contains("outputFailureChance"));
        assertFalse(source.contains("freezeChance"));
        assertFalse(source.contains("freezeIntervalMinSeconds"));
        assertFalse(source.contains("freezeIntervalMaxSeconds"));
        assertFalse(source.contains("freezeDurationTicks"));
    }
}
