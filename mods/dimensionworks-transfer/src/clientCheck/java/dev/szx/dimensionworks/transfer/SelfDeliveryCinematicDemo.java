package dev.szx.dimensionworks.transfer;

import com.mojang.authlib.GameProfile;
import dev.szx.dimensionworks.transfer.client.SelfDeliveryClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Isolated visual fixture that loops the entire sequence in a fresh integrated test world. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class SelfDeliveryCinematicDemo {
    private static final int TARGET_ENTITY_ID = Integer.MAX_VALUE - 512;
    private static final UUID TARGET_ID = UUID.nameUUIDFromBytes(
        "dimensionworks.demo.target".getBytes(StandardCharsets.UTF_8));
    private static boolean announced;
    private static RemotePlayer target;
    private static ClientLevel targetLevel;
    private static long startedAt;

    private SelfDeliveryCinematicDemo() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.selfDeliveryDemo")) return;
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || client.level == null) return;
        if (SelfDeliveryClient.isDemo()) {
            moveDemoTarget(client);
            return;
        }
        removeDemoTarget();
        if (client.screen != null) return;
        if (SelfDeliveryClient.phase() == SelfDeliveryClient.Phase.IDLE) {
            SelfDeliveryClient.startDemo();
            if (!announced) {
                announced = true;
                WDTransfer.LOGGER.info("SELF_DELIVERY_DEMO_LOOP_READY");
            }
        }
    }

    private static void moveDemoTarget(Minecraft client) {
        if (targetLevel != client.level) {
            removeDemoTarget();
            target = new RemotePlayer(client.level, new GameProfile(TARGET_ID, "玩家示例"));
            target.setId(TARGET_ENTITY_ID);
            target.setNoGravity(true);
            target.setOnGround(true);
            targetLevel = client.level;
            startedAt = net.minecraft.Util.getMillis();
            targetLevel.addEntity(target);
        }
        Vec3 origin = SelfDeliveryClient.demoOrigin();
        if (origin == null) return;
        double elapsed = (net.minecraft.Util.getMillis() - startedAt) / 1_000.0;
        double angle = elapsed * .7;
        target.setPos(origin.x + Math.cos(angle) * 2.2, origin.y, origin.z + Math.sin(angle) * 2.2);
        float yaw = (float) Math.toDegrees(angle + Math.PI / 2);
        target.setYRot(yaw);
        target.setYHeadRot(yaw);
        target.yRotO = yaw;
        target.yHeadRotO = yaw;
        target.setXRot(0);
    }

    private static void removeDemoTarget() {
        if (targetLevel != null && target != null) {
            targetLevel.removeEntity(target.getId(), Entity.RemovalReason.DISCARDED);
        }
        target = null;
        targetLevel = null;
    }
}
