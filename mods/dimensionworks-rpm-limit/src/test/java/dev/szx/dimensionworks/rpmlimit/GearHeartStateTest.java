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
    void reconstructionStagesMustBeStrictlySequential() {
        assertEquals(1, GearHeartState.nextRepairIndex(0));
        assertEquals(3, GearHeartState.nextRepairIndex(0b0000011));
        assertEquals(0, GearHeartState.nextRepairIndex(GearHeartState.ALL_RECONSTRUCTIONS));
        assertTrue(GearHeartState.canRepair(0, 1));
        assertFalse(GearHeartState.canRepair(0, 2));
        assertTrue(GearHeartState.canRepair(0b0000011, 3));
        assertFalse(GearHeartState.canRepair(0b0000101, 3));
        assertFalse(GearHeartState.canRepair(GearHeartState.ALL_RECONSTRUCTIONS, 7));
    }

    @Test
    void reconstructionMaskAndStageRemainPersistable() {
        assertTrue(GearHeartState.isFullyReconstructedMask(0b1111111));
        assertFalse(GearHeartState.isFullyReconstructedMask(0b0111111));
        assertEquals(0b0101010, GearHeartState.normalizeMask(0b10101010));
        assertEquals(2, GearHeartState.repairStage(0b1111011));
        assertEquals(7, GearHeartState.repairStage(0b11111111));
    }

    @Test
    void reconstructionBonusesReachTheirCaps() {
        assertEquals(1.0D, GearHeartState.attackDamageMultiplier(0), 0.000001D);
        assertEquals(1.0D + 1.0D / 7.0D, GearHeartState.attackDamageMultiplier(1), 0.000001D);
        assertEquals(2.0D, GearHeartState.attackDamageMultiplier(GearHeartState.ALL_RECONSTRUCTIONS), 0.000001D);
        assertEquals(0.0D, GearHeartState.maxHealthBonus(0), 0.000001D);
        assertEquals(3.0D, GearHeartState.maxHealthBonus(1), 0.000001D);
        assertEquals(18.0D, GearHeartState.maxHealthBonus(0b0111111), 0.000001D);
        assertEquals(20.0D, GearHeartState.maxHealthBonus(GearHeartState.ALL_RECONSTRUCTIONS), 0.000001D);
    }

    @Test
    void utilityBonusesProgressAsDesigned() {
        int[] hasteLevels = {2, 2, 3, 3, 4, 4, 4, 5};
        for (int stage = 0; stage <= GearHeartState.REPAIR_STAGES; stage++) {
            assertEquals(hasteLevels[stage], GearHeartState.hasteAmplifier(stage) + 1);
            assertEquals(3.0D + stage, GearHeartState.interactionReachBonus(stage), 0.000001D);
        }
        assertEquals(2, GearHeartState.hasteAmplifier(-10) + 1);
        assertEquals(5, GearHeartState.hasteAmplifier(99) + 1);
        assertEquals(10.0D, GearHeartState.interactionReachBonus(99), 0.000001D);
    }

    @Test
    void everyHeartTooltipShowsSevenGrayPendingStructureLines() throws IOException {
        String source = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/GearHeartForgeEvents.java"));
        String chinese = Files.readString(Path.of("../../kubejs/assets/kubejs/lang/zh_cn.json"));

        assertTrue(source.contains("for (int i = 0; i < GearHeartState.REPAIR_STAGES; i++)"));
        assertTrue(source.contains("tooltip.kubejs.gear_heart.reconstruction_pending"));
        assertTrue(source.contains("withStyle(ChatFormatting.GRAY)"));
        assertFalse(source.contains("tooltip.kubejs.gear_heart.curse."));
        assertTrue(chinese.contains("\"tooltip.kubejs.gear_heart.reconstruction_pending\": \"待重构……\""));
    }

    @Test
    void rpmConfigNoLongerContainsGearHeartQuotaSettings() throws IOException {
        String source = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/RpmLimitConfig.java"));
        assertTrue(source.contains("DEFAULT_RPM"));
        assertTrue(source.contains("MAX_RPM"));
        assertFalse(source.contains("rotationInitialRpm"));
        assertFalse(source.contains("createCapacityCursedSu"));
        assertFalse(source.contains("mekOreOperationsCursedPerSecond"));
        assertFalse(source.contains("aeCraftingJobsCursed"));
        assertFalse(source.contains("crossProcessItemsCursedPerSecond"));
        assertFalse(source.contains("activeMachinesCursed"));
        assertFalse(source.contains("finalProductionItemsCursedPerSecond"));
    }
}
