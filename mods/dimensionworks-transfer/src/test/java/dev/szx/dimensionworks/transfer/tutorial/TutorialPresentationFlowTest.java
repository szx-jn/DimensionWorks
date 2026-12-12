package dev.szx.dimensionworks.transfer.tutorial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class TutorialPresentationFlowTest {
    @Test
    void legacyLockedStateResumesAtStoryAndPersistedPromptSurvivesReconnect() {
        assertEquals(TutorialPresentationFlow.STORY,
            TutorialPresentationFlow.persistedStage(false, false, 0));
        assertEquals(TutorialPresentationFlow.KEY_PROMPT,
            TutorialPresentationFlow.persistedStage(false, true, TutorialPresentationFlow.KEY_PROMPT));
        assertEquals(TutorialPresentationFlow.COMPLETE,
            TutorialPresentationFlow.persistedStage(true, true, TutorialPresentationFlow.STORY));
    }

    @Test
    void keyUseWaitsForArchiveAcknowledgementAndRepeatedAcknowledgementsAreStable() {
        assertFalse(TutorialPresentationFlow.keyUseAllowed(false, TutorialPresentationFlow.STORY));
        int prompt = TutorialPresentationFlow.completeStory(TutorialPresentationFlow.STORY);
        assertEquals(TutorialPresentationFlow.KEY_PROMPT, prompt);
        assertEquals(prompt, TutorialPresentationFlow.completeStory(prompt));
        assertTrue(TutorialPresentationFlow.keyUseAllowed(false, prompt));
        assertTrue(TutorialPresentationFlow.keyUseAllowed(true, TutorialPresentationFlow.STORY));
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
            TutorialPresentationFlow.KEY_PROMPT, startedAt, startedAt + duration));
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
        assertThrows(IllegalArgumentException.class,
            () -> TutorialPresentationFlow.persistedStage(false, true, 7));
        assertThrows(IllegalArgumentException.class,
            () -> TutorialPresentationFlow.sceneAt(-1));
    }
}
