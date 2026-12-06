package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.delivery.ParcelSlapNetwork;
import dev.szx.dimensionworks.transfer.delivery.ParcelSlapTiming;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelSlapClient {
    private static final Map<UUID, Animation> ANIMATIONS = new HashMap<>();
    private static final long TICK_NANOS = 50_000_000L;

    private ParcelSlapClient() {}

    public static void prompt(ParcelSlapNetwork.Prompt packet) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) return;
        client.setScreen(new ConfirmScreen(slap -> {
            client.setScreen(null);
            PacketDistributor.sendToServer(new ParcelSlapNetwork.Choice(packet.offer(), slap));
        }, Component.translatable("screen.dimensionworks_transfer.parcel_slap.title"),
            Component.translatable("screen.dimensionworks_transfer.parcel_slap.sender", packet.sender()),
            Component.translatable("screen.dimensionworks_transfer.parcel_slap.accept"),
            Component.translatable("screen.dimensionworks_transfer.parcel_slap.decline")) {
            @Override public boolean isPauseScreen() { return false; }
        });
    }

    public static void receive(ParcelSlapNetwork.Visual packet) {
        if (packet.active()) {
            ANIMATIONS.put(packet.scene(), new Animation(packet.recipient(), packet.sender(), System.nanoTime()));
        } else {
            ANIMATIONS.remove(packet.scene());
        }
    }

    public static boolean holdsLocalPlayer(Player player) {
        return ANIMATIONS.values().stream().anyMatch(anim ->
            anim.recipient().equals(player.getUUID()) || anim.sender().equals(player.getUUID()));
    }

    public static void pose(LivingEntity entity, PlayerModel<?> model) {
        if (!(entity instanceof Player player)) return;
        for (Animation animation : ANIMATIONS.values()) {
            if (!animation.recipient().equals(player.getUUID())) continue;
            float age = animation.age(System.nanoTime());
            if (age >= ParcelSlapTiming.DURATION) return;
            float windup = smooth(age / (ParcelSlapTiming.IMPACT - 3));
            float sweep = smooth((age - (ParcelSlapTiming.IMPACT - 3)) / 3);
            float relax = smooth((age - ParcelSlapTiming.IMPACT - 4) / (ParcelSlapTiming.DURATION - ParcelSlapTiming.IMPACT - 4));
            boolean right = player.getMainArm() == HumanoidArm.RIGHT;
            float side = right ? 1 : -1;
            var arm = right ? model.rightArm : model.leftArm;
            var sleeve = right ? model.rightSleeve : model.leftSleeve;
            arm.xRot = Mth.lerp(relax, -1.22f * windup, arm.xRot);
            arm.yRot = Mth.lerp(relax, side * (1.1f * windup - 1.85f * sweep), arm.yRot);
            arm.zRot = Mth.lerp(relax, side * (-.82f * windup + .58f * sweep), arm.zRot);
            model.body.yRot += side * (.33f * windup - .62f * sweep) * (1 - relax);
            model.jacket.copyFrom(model.body);
            sleeve.copyFrom(arm);
            return;
        }
    }

    private static float smooth(float ratio) {
        float t = Mth.clamp(ratio, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        long now = System.nanoTime();
        ANIMATIONS.values().removeIf(anim -> anim.age(now) >= ParcelSlapTiming.DURATION + 40);
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ANIMATIONS.clear();
    }

    private record Animation(UUID recipient, UUID sender, long started) {
        float age(long now) { return (float) (now - started) / TICK_NANOS; }
    }
}
