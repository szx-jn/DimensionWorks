package dev.szx.dimensionworks.transfer;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import java.util.List;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** A real client use/release round trip in the isolated integrated-server world. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelDeliveryClientCheck {
    private static int stage;
    private static int ticks;
    private static long started;
    private static CameraType camera;
    private static Vec3 originalPosition;
    private static Vec3 anchor;
    private static boolean chargeScreenshot;

    private ParcelDeliveryClientCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.parcelDeliveryClientCheck") || stage == 5) return;
        Minecraft mc = Minecraft.getInstance();
        if (started == 0) started = System.currentTimeMillis();
        require(System.currentTimeMillis() - started <= 120_000, "Parcel client check timed out at stage " + stage);
        var server = mc.getSingleplayerServer();
        if (mc.getOverlay() != null || mc.player == null || mc.level == null || server == null) return;
        if (stage == 0) {
            if (++ticks < 40) return;
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                player.setItemInHand(InteractionHand.MAIN_HAND,
                    PackageItem.containing(List.of(new ItemStack(Items.DIAMOND))));
                player.inventoryMenu.broadcastChanges();
            });
            stage = 1;
        } else if (stage == 1 && PackageItem.isPackage(mc.player.getMainHandItem())) {
            require(PackageItem.getAddress(mc.player.getMainHandItem()).isEmpty(),
                "The fixture must use a real unaddressed parcel");
            camera = mc.options.getCameraType();
            originalPosition = mc.player.position();
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            stage = 2;
        } else if (stage == 2 && mc.player.isUsingItem()) {
            int used = mc.player.getUseItem().getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks();
            if (!chargeScreenshot && used >= 25) {
                saveScreenshot(mc, "parcel-charge.png");
                chargeScreenshot = true;
            }
            if (used < ParcelThrowRules.OVERCHARGE + 4) return;
            saveScreenshot(mc, "parcel-overcharge.png");
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                player.setDeltaMovement(0, -1.4, 0);
                player.fallDistance = 26;
            });
            mc.player.setDeltaMovement(0, -1.4, 0);
            mc.options.keyUse.setDown(false);
            mc.gameMode.releaseUsingItem(mc.player);
            stage = 3;
        } else if (stage == 3 && ParcelThrowClient.holdsLocalPlayer(mc.player)) {
            anchor = mc.player.position();
            require(anchor.y > originalPosition.y + 100, "The local thrower must receive the airborne anchor");
            ticks = 0;
            stage = 4;
        } else if (stage == 4) {
            if (ParcelThrowClient.holdsLocalPlayer(mc.player)) {
                require(mc.player.position().distanceToSqr(anchor) < 1.0e-6
                    && ParcelThrowClient.cameraFrame() != null && ParcelThrowClient.parcelPosition() != null,
                    "The real client must stay at the airborne anchor throughout the throw");
                mc.player.setDeltaMovement(0, -1.4, 0);
                mc.player.move(MoverType.SELF, mc.player.getDeltaMovement());
                require(mc.player.position().distanceToSqr(anchor) < 1.0e-6 && mc.player.getDeltaMovement().equals(Vec3.ZERO),
                    "Client-side downward movement must be canceled");
                if (++ticks == 5) saveScreenshot(mc, "parcel-delivery-camera.png");
                return;
            }
            require(ticks >= ParcelThrowRules.WINDUP, "The unaddressed package must travel before it is lost");
            if (mc.player.position().distanceToSqr(originalPosition) >= 4) return;
            require(mc.options.getCameraType() == camera && mc.player.getMainHandItem().isEmpty(),
                "The real END must restore the camera and consume the lost parcel exactly once");
            WDTransfer.LOGGER.info("PARCEL_DELIVERY_CLIENT_CHECK_PASS: unaddressed charge HUD, {} held ticks against downward movement, consumed parcel and camera restored",
                ticks);
            stage = 5;
            mc.stop();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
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
