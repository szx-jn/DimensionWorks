package dev.szx.dimensionworks.transfer.client;

import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorRidingHandler;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

@OnlyIn(Dist.CLIENT)
public final class TransferClientPayloads {
    private TransferClientPayloads() {}

    public static void open(TransferNetwork.OpenDispatch packet) {
        TransitSequence.selecting();
        DispatchScreen.open(packet.pos(), packet.dimensions());
    }
    public static void tutorialPresentation(TransferNetwork.TutorialPresentationState packet) {
        TutorialOverlay.setPresentation(packet.stage());
    }
    public static void storm(TransferNetwork.StormState packet) {
        StormSky.update(packet.center(), packet.start(), packet.end());
    }
    public static void station(TransferNetwork.StationSignal packet) {
        StationOpening.signal(packet.belt(), packet.beat());
    }
    public static void flash(TransferNetwork.CloudFlash packet) {
        StormSky.flash(packet.pos());
    }
    public static void chainRide(TransferNetwork.ChainRide packet) {
        ChainConveyorRidingHandler.embark(packet.pos(), packet.position(), packet.connection());
    }
    public static void close() {
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof DispatchScreen) client.setScreen(null);
        TransitSequence.cancel();
    }
    public static void cabin(TransferNetwork.CabinEntry packet) {
        TransitSequence.cabin(packet.terminal(), packet.start());
    }
    public static void flight(TransferNetwork.CinematicFlight packet) {
        TransitSequence.flight(packet.color(), packet.emitter(), packet.source(), packet.destination());
    }
    public static void cabinExit(TransferNetwork.CabinExit packet) {
        TransitSequence.cabinExit();
    }
    public static void arrived(TransferNetwork.FlightArrival packet) {
        TransitSequence.markArrival(packet.position());
    }
    public static void cancelCinematic() {
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof TransitFlightScreen || client.screen instanceof TransitDepartureScreen) {
            client.setScreen(null);
        }
        TransitSequence.cancel();
    }
}
