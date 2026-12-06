package dev.szx.dimensionworks.transfer.delivery;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.client.ParcelSlapClient;
import io.netty.buffer.ByteBuf;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

public final class ParcelSlapNetwork {
    private ParcelSlapNetwork() {}

    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1").optional();
        registrar.playToClient(Prompt.TYPE, Prompt.CODEC, (packet, context) -> ParcelSlapClient.prompt(packet));
        registrar.playToClient(Visual.TYPE, Visual.CODEC, (packet, context) -> ParcelSlapClient.receive(packet));
        registrar.playToServer(Choice.TYPE, Choice.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer recipient) ParcelSlapController.choose(recipient, packet);
        });
    }

    static void prompt(ServerPlayer recipient, Prompt packet) {
        send(recipient, packet);
    }

    static void scene(ServerPlayer recipient, ServerPlayer sender, Visual packet) {
        if (recipient != null) {
            send(recipient, packet);
            for (var observer : recipient.serverLevel().getChunkSource().chunkMap.getPlayers(recipient.chunkPosition(), false)) {
                if (observer != recipient && observer != sender) send(observer, packet);
            }
        }
        if (sender != null) send(sender, packet);
    }

    private static void send(ServerPlayer player, CustomPacketPayload payload) {
        if (player.connection.isAcceptingMessages() && NetworkRegistry.hasChannel(player.connection, payload.type().id())) {
            PacketDistributor.sendToPlayer(player, payload);
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> payload(String id) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, id));
    }

    public record Prompt(UUID offer, String sender) implements CustomPacketPayload {
        public static final Type<Prompt> TYPE = payload("parcel_slap_prompt");
        public static final StreamCodec<ByteBuf, Prompt> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Prompt::offer, ByteBufCodecs.stringUtf8(16), Prompt::sender, Prompt::new);
        @Override public Type<Prompt> type() { return TYPE; }
    }

    public record Choice(UUID offer, boolean slap) implements CustomPacketPayload {
        public static final Type<Choice> TYPE = payload("parcel_slap_choice");
        public static final StreamCodec<ByteBuf, Choice> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Choice::offer, ByteBufCodecs.BOOL, Choice::slap, Choice::new);
        @Override public Type<Choice> type() { return TYPE; }
    }

    public record Visual(UUID scene, UUID recipient, UUID sender, boolean active) implements CustomPacketPayload {
        public static final Type<Visual> TYPE = payload("parcel_slap_visual");
        public static final StreamCodec<ByteBuf, Visual> CODEC = StreamCodec.composite(
            UUIDUtil.STREAM_CODEC, Visual::scene, UUIDUtil.STREAM_CODEC, Visual::recipient, UUIDUtil.STREAM_CODEC,
            Visual::sender, ByteBufCodecs.BOOL, Visual::active, Visual::new);
        @Override public Type<Visual> type() { return TYPE; }
    }
}
