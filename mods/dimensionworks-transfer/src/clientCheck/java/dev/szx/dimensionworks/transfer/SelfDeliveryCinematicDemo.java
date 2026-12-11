package dev.szx.dimensionworks.transfer;

import dev.szx.dimensionworks.transfer.client.SelfDeliveryClient;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Isolated visual fixture that loops the entire sequence in a fresh integrated test world. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class SelfDeliveryCinematicDemo {
    private static boolean announced;

    private SelfDeliveryCinematicDemo() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.selfDeliveryDemo")) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null || client.screen != null) return;
        if (SelfDeliveryClient.phase() == SelfDeliveryClient.Phase.IDLE) {
            SelfDeliveryClient.startDemo();
            if (!announced) {
                announced = true;
                WDTransfer.LOGGER.info("SELF_DELIVERY_DEMO_LOOP_READY");
            }
            return;
        }
        if (SelfDeliveryClient.phase() == SelfDeliveryClient.Phase.ARRIVAL
            && SelfDeliveryClient.phaseAge() >= 1_500) {
            SelfDeliveryClient.startDemo();
        }
    }
}
