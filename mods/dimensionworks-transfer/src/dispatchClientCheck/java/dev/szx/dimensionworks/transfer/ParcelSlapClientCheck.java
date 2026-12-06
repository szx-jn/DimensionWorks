package dev.szx.dimensionworks.transfer;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.client.ParcelSlapClient;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Integrated-server sender fixture, with a real client accepting over the registered channel. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelSlapClientCheck {
    private static final GameProfile SENDER = new GameProfile(UUID.randomUUID(), "ParcelSlapTest");
    private static int stage, ticks;
    private static long started;
    private static Vec3 origin;

    private ParcelSlapClientCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.parcelSlapClientCheck") || stage == 5) return;
        if (started == 0) started = System.nanoTime();
        require(System.nanoTime() - started < 120_000_000_000L, "Slap client check timed out at stage " + stage);
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (mc.getOverlay() != null || mc.player == null || server == null) return;
        UUID recipientId = mc.player.getUUID();
        if (stage == 0 && ++ticks >= 40) {
            stage = 1;
            server.execute(() -> {
                var recipient = server.getPlayerList().getPlayer(recipientId);
                var sender = new FakePlayer(recipient.serverLevel(), SENDER);
                sender.setPos(recipient.position().add(0, 0, -4));
                sender.setYRot(0);
                online(server.getPlayerList()).put(SENDER.getId(), sender);
                var parcel = PackageItem.containing(List.of(new ItemStack(Items.PIG_SPAWN_EGG)));
                PackageItem.addAddress(parcel, "@" + recipient.getGameProfile().getName());
                ParcelDeliveryController.release(sender, parcel);
            });
        } else if (stage == 1 && mc.screen instanceof ConfirmScreen prompt) {
            require(prompt.getNarrationMessage().getString().contains(SENDER.getName()), "Prompt must show its actual sender");
            require(mc.player.hasEffect(MobEffects.DAMAGE_RESISTANCE), "The protection packet must arrive before the prompt");
            var accept = button(prompt, "accept");
            button(prompt, "decline");
            origin = mc.player.position();
            stage = 2;
            accept.onPress();
        } else if (stage == 2 && ParcelSlapClient.holdsLocalPlayer(mc.player)) {
            require(mc.screen == null && mc.player.position().distanceToSqr(origin) > 1, "Accept must close and move");
            var model = new PlayerModel<AbstractClientPlayer>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            model.setupAnim(mc.player, 0, 0, mc.player.tickCount, 0, 0);
            if (model.rightArm.xRot < -.2) stage = 3;
        } else if (stage == 3 && !ParcelSlapClient.holdsLocalPlayer(mc.player)
            && mc.player.position().distanceToSqr(origin) < .01) {
            stage = 5;
            server.execute(() -> {
                var sender = online(server.getPlayerList()).remove(SENDER.getId());
                boolean complete = sender != null && sender.getHealth() == 18 && !ParcelDeliveryController.locksMovement(sender);
                mc.execute(() -> {
                    require(complete, "The real response must apply one server-authoritative slap and unlock the sender");
                    WDTransfer.LOGGER.info("PARCEL_SLAP_CLIENT_CHECK_PASS: real prompt, both buttons, accepted reply, animated arm, return and unlock");
                    mc.stop();
                });
            });
        }
    }

    private static Button button(ConfirmScreen prompt, String action) {
        for (var widget : prompt.children()) {
            if (widget instanceof Button button && button.getMessage().getContents() instanceof TranslatableContents text
                && text.getKey().equals("screen.dimensionworks_transfer.parcel_slap." + action)) {
                return button;
            }
        }
        throw new AssertionError("Missing slap button " + action);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayer> online(PlayerList players) {
        try {
            var field = PlayerList.class.getDeclaredField("playersByUUID");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayer>) field.get(players);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
