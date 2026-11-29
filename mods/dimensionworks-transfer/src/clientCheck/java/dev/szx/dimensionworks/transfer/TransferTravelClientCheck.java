package dev.szx.dimensionworks.transfer;

import dev.szx.dimensionworks.transfer.access.TransferAccess;
import dev.szx.dimensionworks.transfer.client.TransitSequence;
import dev.szx.dimensionworks.transfer.client.TransitFlightScreen;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.dispatch.AlexCavesDestination;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPointSavedData;
import dev.szx.dimensionworks.transfer.territory.Territory;
import dev.szx.dimensionworks.transfer.territory.TerritorySavedData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.CameraType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TransferTravelClientCheck {
    private static int stage, ticks;
    private static final long DEADLINE = System.nanoTime() + java.util.concurrent.TimeUnit.MINUTES.toNanos(2);
    private static volatile ItemStack original;
    private static volatile ReturnPoint source;
    private static volatile Territory plot;
    private static volatile boolean ready;
    private static volatile boolean packedStateCheckStarted;
    private static volatile boolean packedStateChecked;
    private static volatile boolean packedAtTransfer;
    private static volatile boolean unpackedAtReturn;
    private static volatile boolean returnPointCleared;
    private static boolean entryCinematicSeen;
    private static boolean returnCinematicSeen;
    private static boolean entryProgressCompleteSeen;
    private static boolean returnProgressCompleteSeen;
    private static boolean entryCinematicFinished;
    private static boolean returnCinematicFinished;
    private static boolean alexTransitionFactoriesChecked;
    private static int entryCompletionBaseline;
    private static int returnCompletionBaseline;

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.transferTravelClientCheck") || stage == 8) return;
        var client = Minecraft.getInstance();
        require(System.nanoTime() < DEADLINE, "Travel client timed out at stage " + stage);
        if (client.player == null || client.level == null || client.getSingleplayerServer() == null) return;
        if (client.screen instanceof TransitFlightScreen) {
            require(client.getOverlay() == null, "Cinematic travel must not display the vanilla loading overlay");
            require(client.options.getCameraType() == CameraType.THIRD_PERSON_BACK,
                "The cinematic must keep an external third-person camera");
            var cameraFrame = TransitSequence.cameraFrame(0);
            var orbPosition = TransitSequence.orbPosition(0);
            require(cameraFrame != null && cameraFrame.absolute() && cameraFrame.absolutePosition() != null
                && orbPosition != null && cameraFrame.absolutePosition().distanceTo(orbPosition) >= 2.5,
                "The flight camera must remain outside the player orb");
            if (stage == 4) {
                if (!alexTransitionFactoriesChecked) {
                    requireAlexTransitionFactories();
                    alexTransitionFactoriesChecked = true;
                }
                entryCinematicSeen = true;
                if (ticks % 10 == 0) WDTransfer.LOGGER.info("Entry progress sample: {}",
                    dev.szx.dimensionworks.transfer.client.TransitSequence.loadingProgress());
                if (dev.szx.dimensionworks.transfer.client.TransitSequence.loadingProgress() >= 1)
                    entryProgressCompleteSeen = true;
            }
            if (stage == 6) {
                returnCinematicSeen = true;
                if (ticks % 10 == 0) WDTransfer.LOGGER.info("Return progress sample: {}",
                    dev.szx.dimensionworks.transfer.client.TransitSequence.loadingProgress());
                if (dev.szx.dimensionworks.transfer.client.TransitSequence.loadingProgress() >= 1)
                    returnProgressCompleteSeen = true;
            }
        }
        if (stage == 4 && entryCinematicSeen
            && TransitSequence.successfulFlights() > entryCompletionBaseline) {
            entryCinematicFinished = true;
            require(client.options.getCameraType() == CameraType.FIRST_PERSON,
                "Successful arrival must restore first-person view");
        }
        if (stage == 6 && returnCinematicSeen
            && TransitSequence.successfulFlights() > returnCompletionBaseline) {
            returnCinematicFinished = true;
            require(client.options.getCameraType() == CameraType.FIRST_PERSON,
                "Successful return must restore first-person view");
        }
        ticks++;
        if (stage == 0) {
            stage = 1; ticks = 0;
            var id = client.player.getUUID();
            client.getSingleplayerServer().execute(() -> {
                var player = client.getSingleplayerServer().getPlayerList().getPlayer(id);
                var stack = new ItemStack(Items.DIAMOND, 7);
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("unchanged transfer inventory"));
                net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putLong("snapshot", 987654321234L));
                original = stack.copy(); player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                player.inventoryMenu.broadcastChanges();
            });
        } else if (stage == 1 && original != null && ItemStack.matches(client.player.getMainHandItem(), original)) {
            TransferNetwork.sendToggleRequest(); stage = 2; ticks = 0;
        } else if (stage == 2 && ticks >= 20) {
            require(client.level.dimension().equals(Level.OVERWORLD), "Locked native key payload bypassed access");
            stage = 3; ready = false;
            var id = client.player.getUUID();
            client.getSingleplayerServer().execute(() -> {
                var player = client.getSingleplayerServer().getPlayerList().getPlayer(id);
                player.addTag(TransferAccess.UNLOCK_TAG);
                source = new ReturnPoint(player.level().dimension().location(), player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
                ready = true;
            });
        } else if (stage == 3 && ready) {
            entryCompletionBaseline = TransitSequence.successfulFlights();
            TransferNetwork.sendToggleRequest(); stage = 4; ticks = 0; ready = false;
        } else if (stage == 4 && client.level.dimension().equals(WDKeys.TRANSFER_LEVEL)) {
            var id = client.player.getUUID();
            if (plot == null) client.getSingleplayerServer().execute(() -> {
                var server = client.getSingleplayerServer();
                plot = TerritorySavedData.get(server.overworld()).get(id);
                if (plot != null && TerritorySavedData.get(server.overworld()).isComplete(id)) ready = true;
            });
            else if (!ready) client.getSingleplayerServer().execute(() -> ready = TerritorySavedData.get(client.getSingleplayerServer().overworld()).isComplete(id));
            if (plot == null || !ready || !allPlotChunks(client)) return;
            if (!entryCinematicFinished) return;
            if (!packedStateCheckStarted) {
                packedStateCheckStarted = true;
                client.getSingleplayerServer().execute(() -> {
                    var player = client.getSingleplayerServer().getPlayerList().getPlayer(id);
                    packedAtTransfer = PlayerParcel.isPacked(player);
                    packedStateChecked = true;
                });
                return;
            }
            if (!packedStateChecked) return;
            require(entryCinematicSeen, "P-key entry must use the custom cinematic transition screen");
            if (!entryProgressCompleteSeen) return;
            require(ItemStack.matches(client.player.getMainHandItem(), original), "Entry changed item count or components");
            require(!packedAtTransfer, "P-key entry must not pack the player");
            WDTransfer.LOGGER.info("TRANSFER CLIENT COVERAGE CHECK PASSED: native key access, unchanged item components and all 25 plot/border chunks");
            stage = 5; ticks = 0;
            client.getSingleplayerServer().execute(() -> {
                var player = client.getSingleplayerServer().getPlayerList().getPlayer(id);
                player.teleportTo(plot.chunkX() * 16 + 1.5, player.getY(), plot.chunkZ() * 16 + 1.5);
            });
        } else if (stage == 5 && ticks >= 20 && !(client.screen instanceof TransitFlightScreen)) {
            require(allPlotChunks(client), "Moving to the plot edge unloaded its fixed coverage");
            require(!client.level.getChunkSource().hasChunk(plot.chunkX() + 4, plot.chunkZ() + 1), "A chunk outside the render border reached the client");
            returnCompletionBaseline = TransitSequence.successfulFlights();
            TransferNetwork.sendToggleRequest(); stage = 6; ticks = 0;
        } else if (stage == 6 && client.level.dimension().equals(Level.OVERWORLD) && ticks > 10) {
            require(entryCinematicFinished, "Entry cinematic did not finish before returning");
            require(ItemStack.matches(client.player.getMainHandItem(), original), "Return changed original inventory");
            require(returnCinematicSeen, "P-key return must use the custom cinematic transition screen");
            if (!returnProgressCompleteSeen) return;
            if (!returnCinematicFinished) return;
            require(client.player.position().distanceTo(new net.minecraft.world.phys.Vec3(source.x(), source.y(), source.z())) < .1,
                "Return did not restore the saved source location");
            stage = 7; ready = false; var id = client.player.getUUID();
            client.getSingleplayerServer().execute(() -> {
                var server = client.getSingleplayerServer();
                var player = server.getPlayerList().getPlayer(id);
                unpackedAtReturn = !PlayerParcel.isPacked(player);
                returnPointCleared = ReturnPointSavedData.get(server.overworld()).get(id).isEmpty();
                ready = true;
            });
        } else if (stage == 7 && ready) {
            require(unpackedAtReturn, "P-key return must unpack the player after arrival");
            require(returnPointCleared, "Successful return retained a stale return point");
            WDTransfer.LOGGER.info("TRANSFER TRAVEL CLIENT CHECK PASSED: actual locked/unlocked payloads, fixed plot coverage at edges, source return and inventory preservation");
            stage = 8; client.stop();
        }
    }
    private static boolean allPlotChunks(Minecraft client) {
        for (int x = plot.chunkX() - 1; x <= plot.chunkX() + 3; x++)
            for (int z = plot.chunkZ() - 1; z <= plot.chunkZ() + 3; z++)
                if (!client.level.getChunkSource().hasChunk(x, z)) return false;
        return true;
    }

    private static void requireAlexTransitionFactories() {
        for (AlexCavesDestination destination : AlexCavesDestination.values()) {
            var factory = net.neoforged.neoforge.client.DimensionTransitionScreenManager.getScreen(
                destination.key(), WDKeys.TRANSFER_LEVEL);
            var screen = factory.create(() -> false,
                net.minecraft.client.gui.screens.ReceivingLevelScreen.Reason.OTHER);
            require(screen instanceof TransitFlightScreen,
                "Dispatch to " + destination.key().location() + " must use the custom transition screen");
        }
    }

    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
