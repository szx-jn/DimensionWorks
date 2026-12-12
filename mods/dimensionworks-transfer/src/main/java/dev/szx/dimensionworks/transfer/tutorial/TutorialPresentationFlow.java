package dev.szx.dimensionworks.transfer.tutorial;

/** Persisted stages for the one-time Dimension Key introduction. */
public final class TutorialPresentationFlow {
    public static final int STORY = 0;
    public static final int KEY_PROMPT = 1;
    public static final int COMPLETE = 2;
    public static final int SCENE_COUNT = 4;
    public static final long SCENE_DURATION_MILLIS = 3_200;
    public static final long STORY_DURATION_MILLIS = SCENE_COUNT * SCENE_DURATION_MILLIS;
    public static final long STORY_MINIMUM_TICKS = STORY_DURATION_MILLIS / 50;
    public static final long SCENE_FADE_MILLIS = 320;

    private TutorialPresentationFlow() {
    }

    public static int persistedStage(boolean done, boolean hasStage, int stage) {
        if (done) {
            return COMPLETE;
        }
        if (!hasStage) {
            return STORY;
        }
        if (stage == STORY || stage == KEY_PROMPT) {
            return stage;
        }
        throw new IllegalArgumentException("Invalid tutorial presentation stage: " + stage);
    }

    public static boolean keyUseAllowed(boolean done, int stage) {
        return done || stage == KEY_PROMPT;
    }

    public static int completeStory(int stage) {
        return switch (stage) {
            case STORY -> KEY_PROMPT;
            case KEY_PROMPT, COMPLETE -> stage;
            default -> throw new IllegalArgumentException("Invalid tutorial presentation stage: " + stage);
        };
    }

    public static boolean mayAcknowledgeStory(int stage, long startedAtTick, long currentTick) {
        return stage == STORY && currentTick - startedAtTick >= STORY_MINIMUM_TICKS;
    }

    public static int sceneAt(long elapsedMillis) {
        if (elapsedMillis < 0) {
            throw new IllegalArgumentException("Tutorial presentation elapsed time cannot be negative");
        }
        if (elapsedMillis >= STORY_DURATION_MILLIS) {
            return SCENE_COUNT;
        }
        return (int) (elapsedMillis / SCENE_DURATION_MILLIS);
    }

    public static double sceneOpacity(long elapsedMillis) {
        int scene = sceneAt(elapsedMillis);
        if (scene == SCENE_COUNT) {
            return 0;
        }
        long withinScene = elapsedMillis - scene * SCENE_DURATION_MILLIS;
        double fadeIn = Math.min(1, withinScene / (double) SCENE_FADE_MILLIS);
        double fadeOut = Math.min(1,
            (SCENE_DURATION_MILLIS - withinScene) / (double) SCENE_FADE_MILLIS);
        return Math.min(fadeIn, fadeOut);
    }
}
