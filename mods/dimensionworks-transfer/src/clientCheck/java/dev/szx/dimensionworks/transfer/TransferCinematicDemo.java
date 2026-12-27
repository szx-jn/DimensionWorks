package dev.szx.dimensionworks.transfer;

import dev.szx.dimensionworks.transfer.access.TransferAccess;
import dev.szx.dimensionworks.transfer.client.TransitSequence;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/** Opt-in cinematic preview in the isolated development world; never packaged in the mod JAR. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransferCinematicDemo {
    private static boolean preparing;
    private static volatile boolean ready;
    private static int idleTicks;
    private static int screenshotStage;

    private TransferCinematicDemo() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.transferCinematicDemo")) return;
        Minecraft client = Minecraft.getInstance();
        var server = client.getSingleplayerServer();
        if (client.player == null || client.level == null || server == null) return;

        if (!preparing) {
            preparing = true;
            var id = client.player.getUUID();
            server.execute(() -> {
                if (client.getSingleplayerServer() != server) return;
                var player = server.getPlayerList().getPlayer(id);
                if (player == null) return;
                var progress = player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG);
                progress.putBoolean(TransferAccess.STAGE_TWO, true);
                player.getPersistentData().put(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG, progress);
                dev.szx.dimensionworks.transfer.tutorial.TutorialManager.setStage(player.getPersistentData(),
                    dev.szx.dimensionworks.transfer.tutorial.TutorialPresentationFlow.COMPLETE);
                player.displayClientMessage(Component.literal("转场演示：每次落地后等待 5 秒自动重播；空闲时按 Esc 暂停，按 P 手动进出。"), false);
                ready = true;
                WDTransfer.LOGGER.info("TRANSFER CINEMATIC DEMO READY: nested cubes, world-space trail and repeated native P-key travel");
            });
        }
        if (!ready) return;
        if (TransitSequence.flightActive() || TransitSequence.landingActive()) {
            idleTicks = 0;
            return;
        }
        if (client.screen != null || client.isPaused()) return;
        if (++idleTicks >= 100) {
            idleTicks = 0;
            TransferNetwork.sendToggleRequest();
        }
    }

    @SubscribeEvent
    public static void capture(RenderGuiEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.transferCinematicDemo")
            || !Boolean.getBoolean("dimensionworks.transferDemoCapture") || !TransitSequence.flightActive()) return;
        long elapsed = TransitSequence.topElapsedMillis();
        String name = null;
        if (screenshotStage == 0 && TransitSequence.portalOpenProgress() >= 0.95
            && FlightMotion.portalEntryProgress(elapsed) <= 0) {
            name = "portal-overview.png";
        } else if (screenshotStage == 1 && FlightMotion.cameraEnterProgress(elapsed) >= 1
            && FlightMotion.loadingContentProgress(elapsed) <= 0) {
            name = "portal-filled.png";
        } else if (screenshotStage == 2 && FlightMotion.loadingContentProgress(elapsed) >= 1) {
            name = "portal-loading.png";
        } else if (screenshotStage == 3 && TransitSequence.landingActive()
            && TransitSequence.landingTicks() >= FlightMotion.DESCENT / 2) {
            name = "arrival-mid-descent.png";
        } else if (screenshotStage == 4 && TransitSequence.landingActive()
            && TransitSequence.landingTicks() >= FlightMotion.DESCENT - 5) {
            name = "arrival-near-ground.png";
        }
        if (name != null) {
            screenshotStage++;
            Minecraft client = Minecraft.getInstance();
            Screenshot.grab(client.gameDirectory, name, client.getMainRenderTarget(),
                message -> WDTransfer.LOGGER.info("Cinematic preview screenshot: {}", message.getString()));
        }
    }
}
