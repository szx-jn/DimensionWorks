package dev.szx.dimensionworks.magicegg;

import dev.szx.dimensionworks.magicegg.client.MagicEggScreen;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadHandler;

public final class MagicEggNetwork {
    private static final int MAX_EFFECTS = 4096;

    record Open(UUID token, List<String> catalogue, boolean hasPrevious,
                List<SelectionSession.Choice> previous) implements CustomPacketPayload {
        static final Type<Open> TYPE = new Type<>(id("open"));
        static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of((buffer, message) -> {
            buffer.writeUUID(message.token());
            writeIds(buffer, message.catalogue());
            buffer.writeBoolean(message.hasPrevious());
            writeChoices(buffer, message.previous());
        }, buffer -> new Open(buffer.readUUID(), readIds(buffer), buffer.readBoolean(), readChoices(buffer)));
        @Override public Type<Open> type() { return TYPE; }
    }

    record Prepare(UUID token, List<SelectionSession.Choice> choices) implements CustomPacketPayload {
        static final Type<Prepare> TYPE = new Type<>(id("prepare"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prepare> CODEC = StreamCodec.of((buffer, message) -> {
            buffer.writeUUID(message.token());
            writeChoices(buffer, message.choices());
        }, buffer -> new Prepare(buffer.readUUID(), readChoices(buffer)));
        @Override public Type<Prepare> type() { return TYPE; }
    }

    record Prepared(UUID token, List<SelectionSession.Choice> choices) implements CustomPacketPayload {
        static final Type<Prepared> TYPE = new Type<>(id("prepared"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prepared> CODEC = StreamCodec.of((buffer, message) -> {
            buffer.writeUUID(message.token());
            writeChoices(buffer, message.choices());
        }, buffer -> new Prepared(buffer.readUUID(), readChoices(buffer)));
        @Override public Type<Prepared> type() { return TYPE; }
    }

    record Release(UUID token) implements CustomPacketPayload {
        static final Type<Release> TYPE = new Type<>(id("release"));
        static final StreamCodec<RegistryFriendlyByteBuf, Release> CODEC = StreamCodec.of(
                (buffer, message) -> buffer.writeUUID(message.token()), buffer -> new Release(buffer.readUUID()));
        @Override public Type<Release> type() { return TYPE; }
    }

    record Cancel(UUID token) implements CustomPacketPayload {
        static final Type<Cancel> TYPE = new Type<>(id("cancel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Cancel> CODEC = StreamCodec.of(
                (buffer, message) -> buffer.writeUUID(message.token()), buffer -> new Cancel(buffer.readUUID()));
        @Override public Type<Cancel> type() { return TYPE; }
    }

    private MagicEggNetwork() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(DimensionWorksMagicEgg.MOD_ID, path);
    }

    public static void register(IEventBus modBus, Dist dist) {
        IPayloadHandler<Open> openHandler = dist == Dist.CLIENT
                ? (message, context) -> Minecraft.getInstance().execute(() ->
                        MagicEggScreen.open(message.token(), message.catalogue(), message.hasPrevious(), message.previous()))
                : (message, context) -> { throw new IllegalStateException("Client payload received on a dedicated server"); };
        IPayloadHandler<Prepared> preparedHandler = dist == Dist.CLIENT
                ? (message, context) -> Minecraft.getInstance().execute(() ->
                        MagicEggScreen.prepared(message.token(), message.choices()))
                : (message, context) -> { throw new IllegalStateException("Client payload received on a dedicated server"); };

        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) -> {
            var registrar = event.registrar("3");
            registrar.playToClient(Open.TYPE, Open.CODEC, openHandler);
            registrar.playToClient(Prepared.TYPE, Prepared.CODEC, preparedHandler);
            registrar.playToServer(Prepare.TYPE, Prepare.CODEC, (message, context) ->
                    MagicEggSelection.prepare((ServerPlayer) context.player(), message.token(), message.choices()));
            registrar.playToServer(Release.TYPE, Release.CODEC, (message, context) ->
                    MagicEggSelection.complete((ServerPlayer) context.player(), message.token()));
            registrar.playToServer(Cancel.TYPE, Cancel.CODEC, (message, context) ->
                    MagicEggSelection.cancel((ServerPlayer) context.player(), message.token()));
        });
    }

    private static void writeIds(FriendlyByteBuf buffer, List<String> ids) {
        if (ids.size() > MAX_EFFECTS) throw new IllegalArgumentException("Too many magic egg effects");
        buffer.writeVarInt(ids.size());
        ids.forEach(id -> buffer.writeResourceLocation(ResourceLocation.parse(id)));
    }

    private static List<String> readIds(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_EFFECTS) throw new DecoderException("Invalid magic egg effect count");
        List<String> ids = new ArrayList<>(count);
        for (int index = 0; index < count; index++) ids.add(buffer.readResourceLocation().toString());
        return List.copyOf(ids);
    }

    private static void writeChoices(FriendlyByteBuf buffer, List<SelectionSession.Choice> choices) {
        if (choices.size() > MAX_EFFECTS) throw new IllegalArgumentException("Too many magic egg effects");
        buffer.writeVarInt(choices.size());
        for (SelectionSession.Choice choice : choices) {
            buffer.writeResourceLocation(ResourceLocation.parse(choice.id()));
            buffer.writeVarInt(choice.level());
        }
    }

    private static List<SelectionSession.Choice> readChoices(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        if (count < 0 || count > MAX_EFFECTS) throw new DecoderException("Invalid magic egg effect count");
        List<SelectionSession.Choice> choices = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            choices.add(new SelectionSession.Choice(buffer.readResourceLocation().toString(), buffer.readVarInt()));
        }
        return List.copyOf(choices);
    }

    public static void open(ServerPlayer player, SelectionSession session) {
        PacketDistributor.sendToPlayer(player, new Open(session.token(),
                session.catalogue(), session.hasPrevious(), session.previous()));
    }

    public static void prepare(UUID token, List<SelectionSession.Choice> choices) {
        PacketDistributor.sendToServer(new Prepare(token, choices));
    }

    public static void prepared(ServerPlayer player, UUID token, List<SelectionSession.Choice> choices) {
        PacketDistributor.sendToPlayer(player, new Prepared(token, choices));
    }

    public static void release(UUID token) {
        PacketDistributor.sendToServer(new Release(token));
    }

    public static void cancel(UUID token) {
        PacketDistributor.sendToServer(new Cancel(token));
    }
}
