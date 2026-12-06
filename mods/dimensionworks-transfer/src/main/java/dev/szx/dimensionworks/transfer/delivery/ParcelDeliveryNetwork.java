package dev.szx.dimensionworks.transfer.delivery;

import com.simibubi.create.AllDataComponents;
import dev.szx.dimensionworks.transfer.WDTransfer;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ParcelDeliveryNetwork {
    public static final int START = 0;
    public static final int APPROACH = 1;
    public static final int END = 2;

    private ParcelDeliveryNetwork() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(Visual.TYPE, Visual.CODEC,
            (packet, context) -> context.enqueueWork(() ->
                dev.szx.dimensionworks.transfer.client.ParcelThrowClient.receive(packet)));
        ParcelSlapNetwork.register(event);
    }

    static void send(ServerPlayer subject, UUID sender, ParcelDeliveryState.Session session, int phase) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(subject, visual(subject, sender, session, phase));
    }

    static void sendTo(ServerPlayer recipient, ServerPlayer subject, UUID sender,
                       ParcelDeliveryState.Session session, int phase) {
        PacketDistributor.sendToPlayer(recipient, visual(subject, sender, session, phase));
    }

    private static Visual visual(ServerPlayer subject, UUID sender, ParcelDeliveryState.Session session, int phase) {
        ItemStack visual = session.box().copyWithCount(1);
        visual.remove(AllDataComponents.PACKAGE_CONTENTS);
        visual.remove(AllDataComponents.PACKAGE_ORDER_DATA);
        visual.remove(AllDataComponents.PACKAGE_ORDER_CONTEXT);
        Vec3 anchor = phase == START ? session.anchor()
            : phase == APPROACH ? session.approach().position() : subject.position();
        return new Visual(session.id(), sender,
            subject.getUUID(), subject.level().dimension().location(), phase,
            anchor, session.direction(), visual, session.leftArm());
    }

    public record Visual(UUID session, UUID sender, UUID subject, ResourceLocation dimension, int phase,
                         Vec3 anchor, Vec3 direction, ItemStack box, boolean leftArm) implements CustomPacketPayload {
        public static final Type<Visual> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "parcel_delivery_visual"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Visual> CODEC = StreamCodec.of(
            (buf, packet) -> {
                buf.writeUUID(packet.session); buf.writeUUID(packet.sender); buf.writeUUID(packet.subject);
                buf.writeResourceLocation(packet.dimension); buf.writeVarInt(packet.phase);
                writeVec(buf, packet.anchor); writeVec(buf, packet.direction);
                ItemStack.STREAM_CODEC.encode(buf, packet.box); buf.writeBoolean(packet.leftArm);
            }, buf -> new Visual(buf.readUUID(), buf.readUUID(), buf.readUUID(), buf.readResourceLocation(),
                buf.readVarInt(), readVec(buf), readVec(buf), ItemStack.STREAM_CODEC.decode(buf), buf.readBoolean()));
        @Override public Type<Visual> type() { return TYPE; }
        private static void writeVec(RegistryFriendlyByteBuf buf, Vec3 vec) {
            buf.writeDouble(vec.x); buf.writeDouble(vec.y); buf.writeDouble(vec.z);
        }
        private static Vec3 readVec(RegistryFriendlyByteBuf buf) {
            return new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble());
        }
    }
}
