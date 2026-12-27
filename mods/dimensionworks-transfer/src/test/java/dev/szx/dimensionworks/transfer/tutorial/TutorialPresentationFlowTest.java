package dev.szx.dimensionworks.transfer.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import dev.szx.dimensionworks.transfer.access.TransferAccess;

final class TutorialPresentationFlowTest {
    @Test
    void lockedStateResumesAtStoryAndPersistedPromptSurvivesReconnect() {
        CompoundTag data = new CompoundTag();
        CompoundTag progress = new CompoundTag();
        progress.putBoolean(TransferAccess.STAGE_TWO, true);
        data.put(Player.PERSISTED_NBT_TAG, progress);
        assertEquals(TutorialPresentationFlow.NOT_STARTED, TutorialManager.stage(data));
        for (int stage : new int[]{TutorialPresentationFlow.STORY, TutorialPresentationFlow.ENTRY_PROMPT, TutorialPresentationFlow.COMPLETE}) {
            TutorialManager.setStage(data, stage);
            var replacement = new CompoundTag();
            replacement.put(Player.PERSISTED_NBT_TAG, data.getCompound(Player.PERSISTED_NBT_TAG).copy());
            assertEquals(stage, TutorialManager.stage(replacement));
            assertTrue(TransferAccess.unlocked(replacement));
        }
    }

    @Test
    void keyPressWaitsForArchiveAcknowledgement() {
        assertFalse(TutorialPresentationFlow.mayRequestTransfer(TutorialPresentationFlow.NOT_STARTED));
        assertFalse(TutorialPresentationFlow.mayRequestTransfer(TutorialPresentationFlow.STORY));
        assertTrue(TutorialPresentationFlow.mayRequestTransfer(TutorialPresentationFlow.ENTRY_PROMPT));
        assertTrue(TutorialPresentationFlow.mayRequestTransfer(TutorialPresentationFlow.COMPLETE));
    }

    @Test
    void serverRejectsEarlyAcknowledgementAndAcceptsItAfterTheFullTimeline() {
        long startedAt = 4_000;
        long duration = TutorialPresentationFlow.STORY_MINIMUM_TICKS;
        assertFalse(TutorialPresentationFlow.mayAcknowledgeStory(
            TutorialPresentationFlow.STORY, startedAt, startedAt + duration - 1));
        assertTrue(TutorialPresentationFlow.mayAcknowledgeStory(
            TutorialPresentationFlow.STORY, startedAt, startedAt + duration));
        assertFalse(TutorialPresentationFlow.mayAcknowledgeStory(
            TutorialPresentationFlow.ENTRY_PROMPT, startedAt, startedAt + duration));
    }

    @Test
    void archiveTimelineHasFourFadingScenesAndAnExplicitEnd() {
        long sceneDuration = TutorialPresentationFlow.SCENE_DURATION_MILLIS;
        assertEquals(0, TutorialPresentationFlow.sceneAt(0));
        assertEquals(0, TutorialPresentationFlow.sceneAt(sceneDuration - 1));
        assertEquals(1, TutorialPresentationFlow.sceneAt(sceneDuration));
        assertEquals(TutorialPresentationFlow.SCENE_COUNT - 1,
            TutorialPresentationFlow.sceneAt(TutorialPresentationFlow.STORY_DURATION_MILLIS - 1));
        assertEquals(TutorialPresentationFlow.SCENE_COUNT,
            TutorialPresentationFlow.sceneAt(TutorialPresentationFlow.STORY_DURATION_MILLIS));
        assertEquals(0, TutorialPresentationFlow.sceneOpacity(0));
        assertEquals(1, TutorialPresentationFlow.sceneOpacity(TutorialPresentationFlow.SCENE_FADE_MILLIS));
        assertEquals(0, TutorialPresentationFlow.sceneOpacity(TutorialPresentationFlow.STORY_DURATION_MILLIS));
    }

    @Test
    void invalidPersistedStagesFailInsteadOfSilentlySkippingTheTutorial() {
        var data = new CompoundTag();
        TutorialManager.setStage(data, 7);
        assertThrows(IllegalArgumentException.class, () -> TutorialManager.stage(data));
        assertThrows(IllegalArgumentException.class,
            () -> TutorialPresentationFlow.sceneAt(-1));
    }
}
