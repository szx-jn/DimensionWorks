package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Black, text-free transition overlay that retains vanilla's terrain-ready predicate. */
public final class TransitFlightScreen extends net.minecraft.client.gui.screens.ReceivingLevelScreen {
    private final BooleanSupplier levelReady;
    private final long openedAt = System.currentTimeMillis();
    private boolean descentStarted;

    TransitFlightScreen(BooleanSupplier levelReady, net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason reason) {
        super(levelReady, reason);
        this.levelReady = levelReady;
    }

    @Override
    public void tick() {
        if (levelReady.getAsBoolean()) {
            if (!descentStarted) {
                descentStarted = true;
                TransitSequence.beginLanding(Minecraft.getInstance().player.position());
            }
            if (TransitSequence.landingActive()
                && TransitSequence.landingTicks() >= FlightMotion.DESCENT + FlightMotion.SETTLE) {
                TransitSequence.finish();
                Minecraft.getInstance().setScreen(null);
            }
        } else if (System.currentTimeMillis() - openedAt > 60_000) {
            TransitSequence.cancel();
            Minecraft.getInstance().setScreen(null);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int fade = 255;
        if (descentStarted) {
            fade = (int) (255 * (1 - dev.szx.dimensionworks.transfer.flight.FlightMotion.smooth(
                dev.szx.dimensionworks.transfer.flight.FlightMotion.progress(
                    TransitSequence.landingTicks() + partialTick, FlightMotion.DESCENT))));
        }
        graphics.fill(0, 0, width, height, fade << 24);
        TransitSequence.renderBeam(graphics, 0);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xFF000000);
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
