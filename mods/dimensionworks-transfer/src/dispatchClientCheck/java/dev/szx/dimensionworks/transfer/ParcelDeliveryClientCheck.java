package dev.szx.dimensionworks.transfer;

import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryNetwork;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client startup smoke check for the addressed-package charge HUD and cutscene state. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelDeliveryClientCheck {
    private static int stage;
    private static int ticks;
    private static long started;
    private static UUID session;
    private static CameraTypeSnapshot camera;
    private static Vec3 originalPosition;

    private ParcelDeliveryClientCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.parcelDeliveryClientCheck")) return;
        Minecraft mc = Minecraft.getInstance();
        if (started == 0) started = System.currentTimeMillis();
        if (System.currentTimeMillis() - started > 120_000) throw new AssertionError("Parcel client check timed out");
        if (mc.getOverlay() != null || mc.player == null || mc.level == null) return;
        if (stage == 0) {
            if (++ticks < 40) return;
            ItemStack box = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND)));
            PackageItem.addAddress(box, "@ParcelTarget");
            session = UUID.randomUUID();
            camera = new CameraTypeSnapshot(mc.options.getCameraType().isFirstPerson());
            originalPosition = mc.player.position();
            Vec3 anchor = originalPosition.add(0, 250, 0);
            mc.player.setPos(anchor);
            ParcelThrowClient.receive(new ParcelDeliveryNetwork.Visual(session, mc.player.getUUID(), mc.player.getUUID(),
                mc.level.dimension().location(), ParcelDeliveryNetwork.START, anchor,
                mc.player.getLookAngle(), box, mc.player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT));
            stage = 1;
            ticks = 0;
        } else if (stage == 1 && ++ticks >= 5) {
            if (ParcelThrowClient.cameraFrame() == null || ParcelThrowClient.parcelPosition() == null) {
                throw new AssertionError("Parcel cinematic did not expose its camera and package frame");
            }
            saveScreenshot(mc, "parcel-delivery-camera.png");
            ParcelThrowClient.receive(new ParcelDeliveryNetwork.Visual(session, mc.player.getUUID(), mc.player.getUUID(),
                mc.level.dimension().location(), ParcelDeliveryNetwork.END, mc.player.position(), Vec3.ZERO,
                ItemStack.EMPTY, false));
            mc.player.setPos(originalPosition);
            mc.player.stopUsingItem();
            if (mc.options.getCameraType().isFirstPerson() != camera.firstPerson()) {
                throw new AssertionError("Parcel cinematic did not restore the previous camera mode");
            }
            WDTransfer.LOGGER.info("PARCEL_DELIVERY_CLIENT_CHECK_PASS: package renderer, cinematic camera frame and camera restore");
            stage = 2;
            mc.stop();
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

    private record CameraTypeSnapshot(boolean firstPerson) {}
}
