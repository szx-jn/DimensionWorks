package dev.szx.dimensionworks.transfer.tutorial;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.InteractionHand;
import org.junit.jupiter.api.Test;

final class TutorialInputPolicyTest {
    @Test
    void onlyMainHandKeyUsePassesThroughTutorialLock() {
        assertTrue(TutorialInputPolicy.allowsInputPacket(true, false, InteractionHand.MAIN_HAND, true));
        assertFalse(TutorialInputPolicy.allowsInputPacket(true, false, InteractionHand.OFF_HAND, true));
        assertFalse(TutorialInputPolicy.allowsInputPacket(true, false, InteractionHand.MAIN_HAND, false));
    }

    @Test
    void otherLocksStillBlockKeyAndUnlockedPlayersKeepNormalUse() {
        assertFalse(TutorialInputPolicy.allowsInputPacket(true, true, InteractionHand.MAIN_HAND, true));
        assertFalse(TutorialInputPolicy.allowsInputPacket(false, true, InteractionHand.MAIN_HAND, true));
        assertTrue(TutorialInputPolicy.allowsInputPacket(false, false, InteractionHand.OFF_HAND, false));
    }
}
