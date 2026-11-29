package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.resources.ResourceLocation;

/** Opens the real route overlay with a fixed preview route for screenshot checks. */
public final class TransitFlightPreview {
    private TransitFlightPreview() {}

    public static void open(Minecraft client) {
        TransitSequence.flight(0x6CC7FF, client.player.position(),
            ResourceLocation.withDefaultNamespace("overworld"),
            ResourceLocation.withDefaultNamespace("the_nether"));
        client.setScreen(new TransitFlightScreen(() -> false, ReceivingLevelScreen.Reason.OTHER));
    }
}
