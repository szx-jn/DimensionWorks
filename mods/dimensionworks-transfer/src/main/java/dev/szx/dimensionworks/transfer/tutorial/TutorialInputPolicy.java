package dev.szx.dimensionworks.transfer.tutorial;

import net.minecraft.world.InteractionHand;

/** Keeps the tutorial's main-hand Dimension Key usable without bypassing other movement locks. */
public final class TutorialInputPolicy {
    private TutorialInputPolicy() {
    }

    public static boolean allowsInputPacket(
        boolean tutorialLocked, boolean otherActionLocked, InteractionHand hand, boolean dimensionKeyInHand
    ) {
        return !otherActionLocked
            && (!tutorialLocked || hand == InteractionHand.MAIN_HAND && dimensionKeyInHand);
    }
}
