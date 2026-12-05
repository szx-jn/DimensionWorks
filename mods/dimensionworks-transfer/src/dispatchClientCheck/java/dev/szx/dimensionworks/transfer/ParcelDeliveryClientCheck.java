package dev.szx.dimensionworks.transfer;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Real server release and S2C cutscene regression, including survival-mode local physics. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelDeliveryClientCheck {
    private static int stage;
    private static int ticks;
    private static long started;
    private static int heldTicks;
    private static CameraType camera;
    private static Vec3 anchor;
    private static CompletableFuture<Vec3> launch;
    private static CompletableFuture<Boolean> completed;

    private ParcelDeliveryClientCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.parcelDeliveryClientCheck")) return;
        Minecraft mc = Minecraft.getInstance();
        if (started == 0) started = System.currentTimeMillis();
        if (System.currentTimeMillis() - started > 120_000) throw new AssertionError("Parcel client check timed out");
        if (mc.getOverlay() != null || mc.player == null || mc.level == null || mc.getSingleplayerServer() == null) return;
        if (stage == 0) {
            if (++ticks < 40) return;
            camera = mc.options.getCameraType();
            UUID id = mc.player.getUUID();
            launch = mc.getSingleplayerServer().submit(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                player.setGameMode(GameType.SURVIVAL);
                player.getInventory().clearContent();
                Vec3 origin = player.position();
                ItemStack box = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND)));
                PackageItem.addAddress(box, "@" + player.getGameProfile().getName());
                player.setItemInHand(InteractionHand.MAIN_HAND, box);
                box.getItem().releaseUsing(box, player.level(), player,
                    box.getUseDuration(player) - ParcelThrowRules.OVERCHARGE);
                if (!ParcelDeliveryController.active(player)) throw new AssertionError("Real delivery did not start");
                return origin;
            });
            stage = 1;
            ticks = 0;
        } else if (stage == 1) {
            if (!launch.isDone()) return;
            launch.join();
            if (!ParcelThrowClient.holdsMovement(mc.player)) return;
            anchor = mc.player.position();
            if (anchor.y < launch.join().y + 100) throw new AssertionError("Sender was not raised for the cutscene");
            stage = 2;
        } else if (stage == 2) {
            if (ParcelThrowClient.holdsMovement(mc.player)) {
                heldTicks++;
                if (mc.player.position().distanceTo(anchor) > 1.0e-6) {
                    throw new AssertionError("Local survival player fell during delivery: " + mc.player.position() + " vs " + anchor);
                }
                if (mc.player.isNoGravity() || mc.player.getAbilities().flying || mc.player.getAbilities().mayfly) {
                    throw new AssertionError("Delivery changed gravity or flight permissions");
                }
                mc.player.setDeltaMovement(1, -2, 1);
                mc.player.move(MoverType.SELF, new Vec3(1, -2, 1));
                if (mc.player.position().distanceTo(anchor) > 1.0e-6) {
                    throw new AssertionError("Cutscene did not suppress predicted movement");
                }
                if (heldTicks == 5) saveScreenshot(mc, "parcel-delivery-camera.png");
                if (ParcelThrowClient.cameraFrame() == null || ParcelThrowClient.parcelPosition() == null) {
                    throw new AssertionError("Cinematic camera or package frame missing");
                }
                return;
            }
            if (heldTicks < ParcelThrowRules.COMPLETE - 10) throw new AssertionError("Cutscene ended before full delivery");
            UUID id = mc.player.getUUID();
            completed = mc.getSingleplayerServer().submit(() -> {
                var player = mc.getSingleplayerServer().getPlayerList().getPlayer(id);
                return !ParcelDeliveryController.active(player)
                    && player.position().distanceTo(launch.join()) < .1
                    && player.getInventory().countItem(Items.DIAMOND) == 1;
            });
            stage = 3;
        } else if (stage == 3 && completed.isDone()) {
            if (!completed.join()) throw new AssertionError("Server did not deliver and return sender");
            if (mc.options.getCameraType() != camera) throw new AssertionError("Camera was not restored");
            Vec3 position = mc.player.position();
            mc.player.move(MoverType.SELF, new Vec3(0, .5, 0));
            if (mc.player.getY() < position.y + .49) throw new AssertionError("Movement stayed locked after END");
            anchor = mc.player.position();
            ticks = 0;
            stage = 4;
        } else if (stage == 4 && ++ticks >= 8) {
            if (mc.player.getY() >= anchor.y - .1) throw new AssertionError("Natural gravity did not resume after END");
            WDTransfer.LOGGER.info("PARCEL_DELIVERY_CLIENT_CHECK_PASS: real server release, {} survival airborne ticks without gravity drift, cargo delivery, exact return, camera restore and normal movement/gravity resumed", heldTicks);
            if (Boolean.getBoolean("dimensionworks.parcelDeliveryDemoLoop")) {
                stage = 0;
                ticks = 0;
                heldTicks = 0;
            } else {
                stage = 5;
                mc.stop();
            }
        }
    }

    private static void saveScreenshot(Minecraft mc, String name) {
        try {
            var path = mc.gameDirectory.toPath().resolve("screenshots").resolve(name);
            java.nio.file.Files.createDirectories(path.getParent());
            try (var image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                image.writeToFile(path);
            }
        } catch (java.io.IOException exception) {
            throw new AssertionError(exception);
        }
    }

}
