package dev.szx.dimensionworks.transfer.elastic;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import java.util.UUID;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public final class ElasticNetwork {
    private ElasticNetwork() {}
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("7");
        registrar.playToServer(Input.TYPE,Input.CODEC,(packet,context)->{
            if(context.player() instanceof ServerPlayer player) {
                if(packet.cancel)ElasticParcelState.resetCharge(player);
                else ElasticParcelState.input(player,packet.down,packet.pitch,packet.yaw);
            }
        });
        registrar.playToClient(State.TYPE,State.CODEC,(packet,context)->dev.szx.dimensionworks.transfer.client.ElasticParcelClient.receive(packet.id,packet.uuid,packet.elastic));
        registrar.playToClient(Launch.TYPE,Launch.CODEC,(packet,context)->dev.szx.dimensionworks.transfer.client.ElasticParcelClient.launch(packet.uuid,packet.velocity));
        registrar.playToClient(ChargeFull.TYPE, ChargeFull.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.ElasticParcelClient.chargeFull(packet.uuid));
        registrar.playToServer(ChooseSuperJump.TYPE, ChooseSuperJump.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SelfDeliveryController.chooseSuperJump(player);
        });
        registrar.playToServer(ChooseSelfTarget.TYPE, ChooseSelfTarget.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SelfDeliveryController.chooseTarget(player, packet.target);
        });
        registrar.playToServer(CancelSelfDelivery.TYPE, CancelSelfDelivery.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SelfDeliveryController.cancelSelection(player);
        });
        registrar.playToServer(SelfDeliveryArrivalReady.TYPE, SelfDeliveryArrivalReady.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) SelfDeliveryController.arrivalReady(player);
        });
        registrar.playToClient(OpenSelfChoice.TYPE, OpenSelfChoice.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.openChoice(packet));
        registrar.playToClient(SelfDeliveryDeparture.TYPE, SelfDeliveryDeparture.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.departure(packet));
        registrar.playToClient(SelfDeliveryLoading.TYPE, SelfDeliveryLoading.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.loading(packet));
        registrar.playToClient(SelfDeliveryArrival.TYPE, SelfDeliveryArrival.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.arrival(packet));
        registrar.playToClient(SelfDeliveryPosition.TYPE, SelfDeliveryPosition.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.trackingPosition(packet.position));
        registrar.playToClient(SelfDeliveryImpact.TYPE, SelfDeliveryImpact.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.impact(packet.position));
        registrar.playToClient(SelfDeliveryFinish.TYPE, SelfDeliveryFinish.CODEC,
            (packet, context) -> dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.finish(packet.firstPerson));
    }
    public static void sync(ServerPlayer player){PacketDistributor.sendToPlayersTrackingEntityAndSelf(player,snapshot(player));}
    public static void syncTo(ServerPlayer player,ServerPlayer observer){PacketDistributor.sendToPlayer(observer,snapshot(player));}
    private static State snapshot(ServerPlayer player){return new State(player.getId(),player.getUUID(),ElasticParcelState.isElastic(player));}
    public static void sendInput(boolean down,float pitch,float yaw,boolean cancel){PacketDistributor.sendToServer(new Input(down,pitch,yaw,cancel));}
    public static void launch(ServerPlayer player){PacketDistributor.sendToPlayer(player,new Launch(player.getUUID(),player.getDeltaMovement()));}
    public static void chargeFull(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new ChargeFull(player.getUUID()));
    }
    public static void openChoice(ServerPlayer player, java.util.List<SelfTarget> targets) {
        PacketDistributor.sendToPlayer(player, new OpenSelfChoice(targets));
    }
    public static void departure(ServerPlayer player, ServerPlayer target, Vec3 anchor) {
        PacketDistributor.sendToPlayer(player,
            new SelfDeliveryDeparture(target.getUUID(), target.getGameProfile().getName(), anchor, player.getYRot()));
    }
    public static void loading(ServerPlayer player, ServerPlayer target) {
        PacketDistributor.sendToPlayer(player, new SelfDeliveryLoading(target.getUUID(),
            target.getGameProfile().getName(), target.serverLevel().dimension().location()));
    }
    public static void arrival(ServerPlayer player, ServerPlayer target) {
        PacketDistributor.sendToPlayer(player,
            new SelfDeliveryArrival(target.getUUID(), target.getGameProfile().getName()));
    }
    public static void trackingPosition(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SelfDeliveryPosition(player.position()));
    }
    public static void finish(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SelfDeliveryFinish(false));
    }
    public static void finishArrival(ServerPlayer player) {
        PacketDistributor.sendToPlayer(player, new SelfDeliveryFinish(true));
    }
    public static void impact(ServerPlayer player, Vec3 position) {
        PacketDistributor.sendToPlayer(player, new SelfDeliveryImpact(position));
    }
    public static void chooseSuperJump() { PacketDistributor.sendToServer(new ChooseSuperJump()); }
    public static void chooseTarget(java.util.UUID target) {
        PacketDistributor.sendToServer(new ChooseSelfTarget(target));
    }
    public static void cancelSelfDelivery() { PacketDistributor.sendToServer(new CancelSelfDelivery()); }
    public static void arrivalReady() { PacketDistributor.sendToServer(new SelfDeliveryArrivalReady()); }

    public record State(int id, UUID uuid, boolean elastic) implements CustomPacketPayload {
        public static final Type<State> TYPE=TransferNetwork.type("elastic_state");
        public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((buf,p)->p.write(buf),State::new);
        @Override public Type<State> type(){return TYPE;}
        public State(FriendlyByteBuf buffer) { this(buffer.readVarInt(), buffer.readUUID(), buffer.readBoolean()); }
        public void write(FriendlyByteBuf buffer) { buffer.writeVarInt(id); buffer.writeUUID(uuid); buffer.writeBoolean(elastic); }
    }

    public record Input(boolean down, float pitch, float yaw, boolean cancel) implements CustomPacketPayload {
        public static final Type<Input> TYPE=TransferNetwork.type("elastic_input");
        public static final StreamCodec<RegistryFriendlyByteBuf,Input> CODEC=StreamCodec.of((buf,p)->p.write(buf),Input::new);
        @Override public Type<Input> type(){return TYPE;}
        public Input(FriendlyByteBuf buffer) { this(buffer.readBoolean(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()); }
        public void write(FriendlyByteBuf buffer) { buffer.writeBoolean(down); buffer.writeFloat(pitch); buffer.writeFloat(yaw); buffer.writeBoolean(cancel); }
    }

    /** Full launches exceed the vanilla motion packet's 3.9 blocks/tick component cap. */
    public record Launch(UUID uuid, Vec3 velocity) implements CustomPacketPayload {
        public static final Type<Launch> TYPE=TransferNetwork.type("elastic_launch");
        public static final StreamCodec<RegistryFriendlyByteBuf,Launch> CODEC=StreamCodec.of((buf,p)->p.write(buf),Launch::new);
        @Override public Type<Launch> type(){return TYPE;}
        public Launch(FriendlyByteBuf buffer) {
            this(buffer.readUUID(), new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()));
        }
        public void write(FriendlyByteBuf buffer) {
            buffer.writeUUID(uuid);
            buffer.writeDouble(velocity.x);
            buffer.writeDouble(velocity.y);
            buffer.writeDouble(velocity.z);
        }
    }

    public record ChargeFull(UUID uuid) implements CustomPacketPayload {
        public static final Type<ChargeFull> TYPE=TransferNetwork.type("elastic_charge_full");
        public static final StreamCodec<RegistryFriendlyByteBuf,ChargeFull> CODEC=StreamCodec.of(
            (buf,p)->buf.writeUUID(p.uuid),buf->new ChargeFull(buf.readUUID()));
        @Override public Type<ChargeFull> type(){return TYPE;}
    }

    public record SelfTarget(UUID uuid, String name) {
        public static SelfTarget read(FriendlyByteBuf buffer) { return new SelfTarget(buffer.readUUID(), buffer.readUtf(64)); }
        public void write(FriendlyByteBuf buffer) { buffer.writeUUID(uuid); buffer.writeUtf(name, 64); }
    }

    public record OpenSelfChoice(java.util.List<SelfTarget> targets) implements CustomPacketPayload {
        public static final Type<OpenSelfChoice> TYPE=TransferNetwork.type("open_self_delivery_choice");
        public static final StreamCodec<RegistryFriendlyByteBuf,OpenSelfChoice> CODEC=StreamCodec.of((buf,p)->p.write(buf),OpenSelfChoice::new);
        @Override public Type<OpenSelfChoice> type(){return TYPE;}
        public OpenSelfChoice(FriendlyByteBuf buffer) {
            this(readTargets(buffer));
        }
        private static java.util.List<SelfTarget> readTargets(FriendlyByteBuf buffer) {
            int count = buffer.readVarInt();
            if (count < 0 || count > 256) throw new IllegalArgumentException("Invalid self-delivery target count: " + count);
            var targets = new java.util.ArrayList<SelfTarget>(count);
            for (int i = 0; i < count; i++) targets.add(SelfTarget.read(buffer));
            return java.util.List.copyOf(targets);
        }
        public void write(FriendlyByteBuf buffer) {
            buffer.writeVarInt(targets.size());
            targets.forEach(target -> target.write(buffer));
        }
    }

    public record ChooseSuperJump() implements CustomPacketPayload {
        public static final Type<ChooseSuperJump> TYPE=TransferNetwork.type("choose_super_jump");
        public static final StreamCodec<RegistryFriendlyByteBuf,ChooseSuperJump> CODEC=StreamCodec.of((buf,p)->{},buf->new ChooseSuperJump());
        @Override public Type<ChooseSuperJump> type(){return TYPE;}
    }

    public record ChooseSelfTarget(UUID target) implements CustomPacketPayload {
        public static final Type<ChooseSelfTarget> TYPE=TransferNetwork.type("choose_self_delivery_target");
        public static final StreamCodec<RegistryFriendlyByteBuf,ChooseSelfTarget> CODEC=StreamCodec.of((buf,p)->buf.writeUUID(p.target),buf->new ChooseSelfTarget(buf.readUUID()));
        @Override public Type<ChooseSelfTarget> type(){return TYPE;}
    }

    public record CancelSelfDelivery() implements CustomPacketPayload {
        public static final Type<CancelSelfDelivery> TYPE=TransferNetwork.type("cancel_self_delivery");
        public static final StreamCodec<RegistryFriendlyByteBuf,CancelSelfDelivery> CODEC=StreamCodec.of((buf,p)->{},buf->new CancelSelfDelivery());
        @Override public Type<CancelSelfDelivery> type(){return TYPE;}
    }

    public record SelfDeliveryArrivalReady() implements CustomPacketPayload {
        public static final Type<SelfDeliveryArrivalReady> TYPE=TransferNetwork.type("self_delivery_arrival_ready");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryArrivalReady> CODEC=StreamCodec.of((buf,p)->{},buf->new SelfDeliveryArrivalReady());
        @Override public Type<SelfDeliveryArrivalReady> type(){return TYPE;}
    }

    public record SelfDeliveryDeparture(UUID target, String targetName, Vec3 anchor, float yaw)
            implements CustomPacketPayload {
        public static final Type<SelfDeliveryDeparture> TYPE=TransferNetwork.type("self_delivery_departure");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryDeparture> CODEC=StreamCodec.of((buf,p)->{
            buf.writeUUID(p.target); buf.writeUtf(p.targetName, 64);
            buf.writeDouble(p.anchor.x); buf.writeDouble(p.anchor.y); buf.writeDouble(p.anchor.z); buf.writeFloat(p.yaw);
        },buf->new SelfDeliveryDeparture(buf.readUUID(),buf.readUtf(64),
            new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble()),buf.readFloat()));
        @Override public Type<SelfDeliveryDeparture> type(){return TYPE;}
        public SelfDeliveryDeparture(FriendlyByteBuf buffer) {
            this(buffer.readUUID(), buffer.readUtf(64),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble()), buffer.readFloat());
        }
    }

    public record SelfDeliveryLoading(UUID target, String targetName, net.minecraft.resources.ResourceLocation dimension)
            implements CustomPacketPayload {
        public static final Type<SelfDeliveryLoading> TYPE=TransferNetwork.type("self_delivery_loading");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryLoading> CODEC=StreamCodec.of((buf,p)->{
            buf.writeUUID(p.target); buf.writeUtf(p.targetName, 64); buf.writeResourceLocation(p.dimension);
        },buf->new SelfDeliveryLoading(buf.readUUID(),buf.readUtf(64),buf.readResourceLocation()));
        @Override public Type<SelfDeliveryLoading> type(){return TYPE;}
        public SelfDeliveryLoading(FriendlyByteBuf buffer) {
            this(buffer.readUUID(), buffer.readUtf(64), buffer.readResourceLocation());
        }
    }

    public record SelfDeliveryArrival(UUID target, String targetName) implements CustomPacketPayload {
        public static final Type<SelfDeliveryArrival> TYPE=TransferNetwork.type("self_delivery_arrival");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryArrival> CODEC=StreamCodec.of((buf,p)->{
            buf.writeUUID(p.target); buf.writeUtf(p.targetName, 64);
        },buf->new SelfDeliveryArrival(buf.readUUID(),buf.readUtf(64)));
        @Override public Type<SelfDeliveryArrival> type(){return TYPE;}
        public SelfDeliveryArrival(FriendlyByteBuf buffer) { this(buffer.readUUID(), buffer.readUtf(64)); }
    }

    public record SelfDeliveryFinish(boolean firstPerson) implements CustomPacketPayload {
        public static final Type<SelfDeliveryFinish> TYPE=TransferNetwork.type("self_delivery_finish");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryFinish> CODEC=StreamCodec.of(
            (buf,p)->buf.writeBoolean(p.firstPerson),buf->new SelfDeliveryFinish(buf.readBoolean()));
        @Override public Type<SelfDeliveryFinish> type(){return TYPE;}
    }

    public record SelfDeliveryPosition(Vec3 position) implements CustomPacketPayload {
        public static final Type<SelfDeliveryPosition> TYPE=TransferNetwork.type("self_delivery_position");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryPosition> CODEC=StreamCodec.of((buf,p)->{
            buf.writeDouble(p.position.x); buf.writeDouble(p.position.y); buf.writeDouble(p.position.z);
        },buf->new SelfDeliveryPosition(new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble())));
        @Override public Type<SelfDeliveryPosition> type(){return TYPE;}
    }

    public record SelfDeliveryImpact(Vec3 position) implements CustomPacketPayload {
        public static final Type<SelfDeliveryImpact> TYPE=TransferNetwork.type("self_delivery_impact");
        public static final StreamCodec<RegistryFriendlyByteBuf,SelfDeliveryImpact> CODEC=StreamCodec.of((buf,p)->{
            buf.writeDouble(p.position.x); buf.writeDouble(p.position.y); buf.writeDouble(p.position.z);
        },buf->new SelfDeliveryImpact(new Vec3(buf.readDouble(),buf.readDouble(),buf.readDouble())));
        @Override public Type<SelfDeliveryImpact> type(){return TYPE;}
    }
}
