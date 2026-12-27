package dev.szx.dimensionworks.transfer.network;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import net.minecraft.world.phys.Vec3;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.client.TransferClientPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Direction-specific native payloads; dispatch authorization stays on the server. */
public final class TransferNetwork {
    private TransferNetwork() {}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("11");
        registrar.playToServer(StationReady.TYPE, StationReady.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) TransferServices.networkRouter().onStationReady(player);
        });
        registrar.playToClient(StationSignal.TYPE, StationSignal.CODEC,
            (packet, context) -> TransferClientPayloads.station(packet));
        registrar.playToClient(CloudFlash.TYPE, CloudFlash.CODEC,
            (packet, context) -> TransferClientPayloads.flash(packet));
        registrar.playToClient(StormState.TYPE, StormState.CODEC,
            (packet, context) -> TransferClientPayloads.storm(packet));
        registrar.playToServer(TransferToggleRequest.TYPE, TransferToggleRequest.CODEC, (packet,context)->{
            if(context.player() instanceof ServerPlayer player)TransferServices.networkRouter().onToggleRequested(player);
        });
        registrar.playToServer(ChooseDestination.TYPE, ChooseDestination.CODEC, (packet,context)->{
            if(context.player() instanceof ServerPlayer player)TransferServices.networkRouter().onDispatchChoice(player,packet.pos,packet.route);
        });
        registrar.playToServer(CloseDispatch.TYPE, CloseDispatch.CODEC, (packet,context)->{
            if(context.player() instanceof ServerPlayer player)TransferServices.networkRouter().onDispatchClosed(player);
        });
        registrar.playToClient(OpenDispatch.TYPE, OpenDispatch.CODEC, (packet,context)->TransferClientPayloads.open(packet));
        registrar.playToClient(TutorialPresentationState.TYPE, TutorialPresentationState.CODEC,
            (packet, context) -> TransferClientPayloads.tutorialPresentation(packet));
        registrar.playToServer(TutorialPresentationComplete.TYPE, TutorialPresentationComplete.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                TransferServices.networkRouter().onTutorialPresentationComplete(player);
            }
        });
        registrar.playToClient(ChainRide.TYPE, ChainRide.CODEC, (packet,context)->TransferClientPayloads.chainRide(packet));
        registrar.playToClient(CloseDispatchScreen.TYPE, CloseDispatchScreen.CODEC, (packet,context)->TransferClientPayloads.close());
        registrar.playToServer(FlightFinished.TYPE, FlightFinished.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) ParcelFlight.arrivedClient(player);
        });
        registrar.playToServer(FlightDepartureReady.TYPE, FlightDepartureReady.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) ParcelFlight.departureReady(player);
        });
        registrar.playToClient(FlightArrival.TYPE, FlightArrival.CODEC, (packet,context)->TransferClientPayloads.arrived(packet));
        registrar.playToClient(CabinEntry.TYPE, CabinEntry.CODEC, (packet,context)->TransferClientPayloads.cabin(packet));
        registrar.playToClient(CabinExit.TYPE, CabinExit.CODEC, (packet,context)->TransferClientPayloads.cabinExit(packet));
        registrar.playToClient(CinematicFlight.TYPE, CinematicFlight.CODEC, (packet,context)->TransferClientPayloads.flight(packet));
        registrar.playToClient(CancelCinematic.TYPE, CancelCinematic.CODEC, (packet,context)->TransferClientPayloads.cancelCinematic());
    }
    public static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID,name));
    }
    public static void sendToggleRequest(){PacketDistributor.sendToServer(new TransferToggleRequest());}
    public static void stationReady() { PacketDistributor.sendToServer(new StationReady()); }

    public record StationReady() implements CustomPacketPayload {
        public static final Type<StationReady> TYPE = TransferNetwork.type("station_ready");
        public static final StreamCodec<RegistryFriendlyByteBuf, StationReady> CODEC = StreamCodec.unit(new StationReady());
        @Override public Type<StationReady> type() { return TYPE; }
    }

    public enum StationBeat { ARRIVAL, FLIGHT, FIRST_STORM, FAILED }

    public static void station(ServerPlayer player, BlockPos belt, StationBeat beat) {
        PacketDistributor.sendToPlayer(player, new StationSignal(belt, beat));
    }

    public record StationSignal(BlockPos belt, StationBeat beat) implements CustomPacketPayload {
        public static final Type<StationSignal> TYPE = TransferNetwork.type("station_signal");
        public static final StreamCodec<RegistryFriendlyByteBuf, StationSignal> CODEC = StreamCodec.of(
            (buf, packet) -> { buf.writeBlockPos(packet.belt()); buf.writeEnum(packet.beat()); },
            buf -> new StationSignal(buf.readBlockPos(), buf.readEnum(StationBeat.class)));
        @Override public Type<StationSignal> type() { return TYPE; }
    }

    public static void flash(ServerPlayer player, BlockPos pos) {
        PacketDistributor.sendToPlayer(player, new CloudFlash(pos));
    }

    public record CloudFlash(BlockPos pos) implements CustomPacketPayload {
        public static final Type<CloudFlash> TYPE = TransferNetwork.type("cloud_flash");
        public static final StreamCodec<RegistryFriendlyByteBuf, CloudFlash> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeBlockPos(packet.pos()), buf -> new CloudFlash(buf.readBlockPos()));
        @Override public Type<CloudFlash> type() { return TYPE; }
    }

    public static void storm(ServerPlayer player, BlockPos center, long start, long end) {
        PacketDistributor.sendToPlayer(player, new StormState(center, start, end));
    }

    public record StormState(BlockPos center, long start, long end) implements CustomPacketPayload {
        public static final Type<StormState> TYPE = TransferNetwork.type("rift_storm");
        public static final StreamCodec<RegistryFriendlyByteBuf, StormState> CODEC = StreamCodec.of(
            (buf, packet) -> buf.writeBlockPos(packet.center()).writeLong(packet.start()).writeLong(packet.end()),
            buf -> new StormState(buf.readBlockPos(), buf.readLong(), buf.readLong()));
        @Override public Type<StormState> type() { return TYPE; }
    }
    public static void open(ServerPlayer player,BlockPos pos,java.util.List<ResourceLocation> dimensions){
        PacketDistributor.sendToPlayer(player,new OpenDispatch(pos,dimensions));
    }
    public static void sendChoice(BlockPos pos,String route){PacketDistributor.sendToServer(new ChooseDestination(pos,route));}
    public static void sendClose(){PacketDistributor.sendToServer(new CloseDispatch());}
    public static void cabin(ServerPlayer player,BlockPos terminal,Vec3 start) {
        PacketDistributor.sendToPlayer(player,new CabinEntry(terminal,start));
    }
    public static void cabinExit(ServerPlayer player,BlockPos terminal,Vec3 start) {
        PacketDistributor.sendToPlayer(player,new CabinExit(terminal,start));
    }
    public static void flight(ServerPlayer player,ResourceLocation destination,Vec3 emitter) {
        PacketDistributor.sendToPlayer(player,new CinematicFlight(TransitColor.forDimension(destination),emitter,
            player.level().dimension().location(),destination));
    }
    public static void arrived(ServerPlayer player,Vec3 position) {
        PacketDistributor.sendToPlayer(player,new FlightArrival(position));
    }
    public static void flightFinished(){PacketDistributor.sendToServer(new FlightFinished());}
    public static void flightDepartureReady(){PacketDistributor.sendToServer(new FlightDepartureReady());}
    public static void cancelCinematic(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player,new CancelCinematic());
    }
    public static void tutorialPresentation(ServerPlayer player,int stage) {
        PacketDistributor.sendToPlayer(player,new TutorialPresentationState(stage));
    }
    public static void completeTutorialPresentation() {
        PacketDistributor.sendToServer(new TutorialPresentationComplete());
    }
    public static void chainRide(ServerPlayer player,BlockPos pos,float position,BlockPos connection){PacketDistributor.sendToPlayer(player,new ChainRide(pos,position,connection));}
    public static void closeScreen(ServerPlayer player){PacketDistributor.sendToPlayer(player,new CloseDispatchScreen());}

    public record OpenDispatch(BlockPos pos,java.util.List<ResourceLocation> dimensions) implements CustomPacketPayload {
        public static final Type<OpenDispatch> TYPE=TransferNetwork.type("open_dispatch");
        public static final StreamCodec<RegistryFriendlyByteBuf,OpenDispatch> CODEC=StreamCodec.of((buf,p)->{
            buf.writeBlockPos(p.pos); buf.writeVarInt(p.dimensions.size());
            p.dimensions.forEach(buf::writeResourceLocation);
        },buf->{
            BlockPos pos=buf.readBlockPos(); int size=buf.readVarInt();
            if(size<0 || size>4096) throw new IllegalArgumentException("Invalid dispatch dimension count: "+size);
            var dimensions=new java.util.ArrayList<ResourceLocation>(size);
            for(int i=0;i<size;i++) dimensions.add(buf.readResourceLocation());
            return new OpenDispatch(pos,java.util.List.copyOf(dimensions));
        });
        @Override public Type<OpenDispatch> type(){return TYPE;}
    }
    public record ChooseDestination(BlockPos pos,String route) implements CustomPacketPayload {
        public static final Type<ChooseDestination> TYPE=TransferNetwork.type("choose_destination");
        public static final StreamCodec<RegistryFriendlyByteBuf,ChooseDestination> CODEC=StreamCodec.of((buf,p)->{buf.writeBlockPos(p.pos);buf.writeUtf(p.route,64);},buf->new ChooseDestination(buf.readBlockPos(),buf.readUtf(64)));
        @Override public Type<ChooseDestination> type(){return TYPE;}
    }
    public record TutorialPresentationState(int stage) implements CustomPacketPayload {
        public static final Type<TutorialPresentationState> TYPE=TransferNetwork.type("tutorial_presentation");
        public static final StreamCodec<RegistryFriendlyByteBuf,TutorialPresentationState> CODEC=StreamCodec.of(
            (buf,p)->buf.writeVarInt(p.stage),buf->new TutorialPresentationState(buf.readVarInt()));
        @Override public Type<TutorialPresentationState> type(){return TYPE;}
    }
    public record TutorialPresentationComplete() implements CustomPacketPayload {
        public static final Type<TutorialPresentationComplete> TYPE=TransferNetwork.type("tutorial_presentation_complete");
        public static final StreamCodec<RegistryFriendlyByteBuf,TutorialPresentationComplete> CODEC =
            StreamCodec.unit(new TutorialPresentationComplete());
        @Override public Type<TutorialPresentationComplete> type(){return TYPE;}
    }
    public record ChainRide(BlockPos pos,float position,BlockPos connection) implements CustomPacketPayload {
        public static final Type<ChainRide> TYPE=TransferNetwork.type("chain_ride");
        public static final StreamCodec<RegistryFriendlyByteBuf,ChainRide> CODEC=StreamCodec.of((buf,p)->{
            buf.writeBlockPos(p.pos);buf.writeFloat(p.position);buf.writeBoolean(p.connection!=null);if(p.connection!=null)buf.writeBlockPos(p.connection);
        },buf->new ChainRide(buf.readBlockPos(),buf.readFloat(),buf.readBoolean()?buf.readBlockPos():null));
        @Override public Type<ChainRide> type(){return TYPE;}
    }
    public record CloseDispatch() implements CustomPacketPayload {
        public static final Type<CloseDispatch> TYPE=TransferNetwork.type("close_dispatch");
        public static final StreamCodec<RegistryFriendlyByteBuf,CloseDispatch> CODEC=StreamCodec.unit(new CloseDispatch());
        @Override public Type<CloseDispatch> type(){return TYPE;}
    }
    public record CloseDispatchScreen() implements CustomPacketPayload {
        public static final Type<CloseDispatchScreen> TYPE=TransferNetwork.type("close_dispatch_screen");
        public static final StreamCodec<RegistryFriendlyByteBuf,CloseDispatchScreen> CODEC=StreamCodec.unit(new CloseDispatchScreen());
        @Override public Type<CloseDispatchScreen> type(){return TYPE;}
    }
    private static void writeVec(RegistryFriendlyByteBuf buf,Vec3 pos) {
        buf.writeDouble(pos.x); buf.writeDouble(pos.y); buf.writeDouble(pos.z);
    }
    private static Vec3 readVec(RegistryFriendlyByteBuf buf) {
        return new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble());
    }
    public record CabinEntry(BlockPos terminal,Vec3 start) implements CustomPacketPayload {
        public static final Type<CabinEntry> TYPE=TransferNetwork.type("cabin_entry");
        public static final StreamCodec<RegistryFriendlyByteBuf,CabinEntry> CODEC=StreamCodec.of(
            (buf,p)->{buf.writeBlockPos(p.terminal); writeVec(buf,p.start);},buf->new CabinEntry(buf.readBlockPos(),readVec(buf)));
        @Override public Type<CabinEntry> type(){return TYPE;}
    }
    public record CabinExit(BlockPos terminal,Vec3 start) implements CustomPacketPayload {
        public static final Type<CabinExit> TYPE=TransferNetwork.type("cabin_exit");
        public static final StreamCodec<RegistryFriendlyByteBuf,CabinExit> CODEC=StreamCodec.of(
            (buf,p)->{buf.writeBlockPos(p.terminal); writeVec(buf,p.start);},
            buf->new CabinExit(buf.readBlockPos(),readVec(buf)));
        @Override public Type<CabinExit> type(){return TYPE;}
    }
    public record CinematicFlight(int color,Vec3 emitter,ResourceLocation source,ResourceLocation destination) implements CustomPacketPayload {
        public static final Type<CinematicFlight> TYPE=TransferNetwork.type("cinematic_flight");
        public static final StreamCodec<RegistryFriendlyByteBuf,CinematicFlight> CODEC=StreamCodec.of(
            (buf,p)->{buf.writeVarInt(p.color); writeVec(buf,p.emitter); buf.writeResourceLocation(p.source); buf.writeResourceLocation(p.destination);},
            buf->new CinematicFlight(buf.readVarInt(),readVec(buf),buf.readResourceLocation(),buf.readResourceLocation()));
        @Override public Type<CinematicFlight> type(){return TYPE;}
    }
    public record FlightArrival(Vec3 position) implements CustomPacketPayload {
        public static final Type<FlightArrival> TYPE=TransferNetwork.type("flight_arrival");
        public static final StreamCodec<RegistryFriendlyByteBuf,FlightArrival> CODEC=StreamCodec.of(
            (buf,p)->writeVec(buf,p.position),buf->new FlightArrival(readVec(buf)));
        @Override public Type<FlightArrival> type(){return TYPE;}
    }
    public record FlightFinished() implements CustomPacketPayload {
        public static final Type<FlightFinished> TYPE=TransferNetwork.type("flight_finished");
        public static final StreamCodec<RegistryFriendlyByteBuf,FlightFinished> CODEC=StreamCodec.unit(new FlightFinished());
        @Override public Type<FlightFinished> type(){return TYPE;}
    }
    public record FlightDepartureReady() implements CustomPacketPayload {
        public static final Type<FlightDepartureReady> TYPE=TransferNetwork.type("flight_departure_ready");
        public static final StreamCodec<RegistryFriendlyByteBuf,FlightDepartureReady> CODEC=StreamCodec.unit(new FlightDepartureReady());
        @Override public Type<FlightDepartureReady> type(){return TYPE;}
    }
    public record CancelCinematic() implements CustomPacketPayload {
        public static final Type<CancelCinematic> TYPE=TransferNetwork.type("cancel_cinematic");
        public static final StreamCodec<RegistryFriendlyByteBuf,CancelCinematic> CODEC=StreamCodec.unit(new CancelCinematic());
        @Override public Type<CancelCinematic> type(){return TYPE;}
    }
}
