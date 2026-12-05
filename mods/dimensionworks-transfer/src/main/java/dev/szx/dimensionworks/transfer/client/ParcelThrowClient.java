package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllEntityTypes;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageRenderer;
import net.minecraft.client.renderer.RenderType;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryNetwork;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelThrowClient {
    private static ParcelDeliveryNetwork.Visual visual;
    private static long phaseStartNanos;
    private static long warningPlayedFor;
    private static CameraType previousCamera;
    private static java.util.UUID renderingPlayer;

    private ParcelThrowClient() {}

    public static void receive(ParcelDeliveryNetwork.Visual next) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (next.phase() == ParcelDeliveryNetwork.END) {
            if (visual != null && visual.session().equals(next.session())) clear();
            return;
        }
        boolean newPhase = visual == null || !visual.session().equals(next.session()) || visual.phase() != next.phase();
        visual = next;
        if (newPhase) phaseStartNanos = System.nanoTime();
        if (mc.player.getUUID().equals(next.sender()) && previousCamera == null) {
            previousCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (next.phase() == ParcelDeliveryNetwork.HOVER && newPhase) {
            mc.player.playSound(SoundEvents.GENERIC_EXPLODE.value(), .22f, 1.7f);
        }
    }

    private static double age() { return (System.nanoTime() - phaseStartNanos) / 50_000_000.0; }

    public static boolean holdsMovement(Player player) {
        return visual != null && player.getUUID().equals(visual.sender())
            && player == Minecraft.getInstance().player;
    }

    public static TransitSequence.CameraFrame cameraFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (visual == null || mc.player == null || !mc.player.getUUID().equals(visual.sender())
            || (visual.phase() != ParcelDeliveryNetwork.START
                && visual.phase() != ParcelDeliveryNetwork.HOVER)) return null;
        if (visual.phase() == ParcelDeliveryNetwork.HOVER) {
            Vec3 direction = visual.direction().normalize();
            Vec3 focus = visual.anchor();
            Vec3 camera = focus.subtract(direction.scale(5)).add(0, 2.2, 0);
            Vec3 look = focus.subtract(camera).normalize();
            float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
            return new TransitSequence.CameraFrame(camera, yaw, pitch, true);
        }
        double age = age();
        Vec3 origin = visual.anchor();
        Vec3 direction = visual.direction().normalize();
        Vec3 parcel = origin.add(0, 2.05, 0).add(direction.scale(ParcelThrowRules.distance(age)));
        double windup = Math.clamp(age / ParcelThrowRules.WINDUP, 0, 1);
        Vec3 side = new Vec3(-direction.z, 0, direction.x);
        Vec3 camera = origin.add(0, 2.3, 0).add(direction.scale(ParcelThrowRules.cameraDistance(age)))
            .add(side.scale(4 * (1 - windup)));
        Vec3 focus = age < ParcelThrowRules.WINDUP + 4 ? origin.add(direction.scale(.5)).add(0, .9, 0) : parcel;
        Vec3 look = focus.subtract(camera).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
        return new TransitSequence.CameraFrame(camera, yaw, pitch, true);
    }

    public static Vec3 parcelPosition() {
        if (visual == null) return null;
        if (visual.phase() == ParcelDeliveryNetwork.START) {
            return visual.anchor().add(0, 2.05, 0)
                .add(visual.direction().normalize().scale(ParcelThrowRules.distance(age())));
        }
        return visual.phase() == ParcelDeliveryNetwork.HOVER
            ? visual.anchor().add(0, .15, 0) : null;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) { clear(); return; }
        if (holdsMovement(mc.player)) {
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.fallDistance = 0;
        }
        if (mc.player.isUsingItem() && !mc.player.getUseItem().isEmpty()
            && com.simibubi.create.content.logistics.box.PackageItem.isPackage(mc.player.getUseItem())
            && dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules.addressed(
                com.simibubi.create.content.logistics.box.PackageItem.getAddress(mc.player.getUseItem()))) {
            int used = mc.player.getUseItem().getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks();
            int charge = Math.min(used, ParcelThrowRules.OVERCHARGE);
            if (charge == ParcelThrowRules.OVERCHARGE && warningPlayedFor != mc.level.getGameTime()) {
                warningPlayedFor = mc.level.getGameTime();
                mc.player.playSound(SoundEvents.NOTE_BLOCK_CHIME.value(), .9f, 1.45f);
            }
            if (charge < ParcelThrowRules.OVERCHARGE) warningPlayedFor = -1;
        } else {
            warningPlayedFor = -1;
        }
        if (visual != null && visual.phase() == ParcelDeliveryNetwork.START
            && mc.level != null && mc.level.dimension().location().equals(visual.dimension())
            && age() >= ParcelThrowRules.WINDUP && age() < ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT
            && (mc.level.getGameTime() & 1) == 0) {
            Vec3 position = parcelPosition();
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + mc.level.getGameTime() * .18;
                Vec3 point = position.add(Math.cos(angle) * .8, Math.sin(mc.level.getGameTime() * .4 + i) * .3,
                    Math.sin(angle) * .8);
                mc.level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z,
                    Math.cos(angle) * -.15, 0, Math.sin(angle) * -.15);
            }
        }
        if (visual != null && age() > (visual.phase() == ParcelDeliveryNetwork.START
            ? ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT + 30 : ParcelThrowRules.HOVER)) clear();
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isUsingItem() || mc.player.getUseItem().isEmpty()) return;
        ItemStack stack = mc.player.getUseItem();
        if (!com.simibubi.create.content.logistics.box.PackageItem.isPackage(stack)
            || !dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules.addressed(
                com.simibubi.create.content.logistics.box.PackageItem.getAddress(stack))) return;
        int ticks = Math.min(stack.getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks(),
            ParcelThrowRules.OVERCHARGE);
        var g = event.getGuiGraphics();
        int width = g.guiWidth();
        int height = g.guiHeight();
        int left = width / 2 - 72;
        int top = height / 2 + 30;
        g.fill(left - 1, top - 1, left + 145, top + 9, 0xC0101118);
        g.fill(left, top, left + 144, top + 8, 0xC0312933);
        int filled = ticks * 144 / ParcelThrowRules.OVERCHARGE;
        int color = ticks < ParcelThrowRules.FULL ? 0xFFEFA33F
            : ticks < ParcelThrowRules.OVERCHARGE ? 0xFFFFD45B : 0xFFFF2938;
        if (filled > 0) g.fill(left, top, left + filled, top + 8, color);
        int fullMarker = left + ParcelThrowRules.FULL * 144 / ParcelThrowRules.OVERCHARGE;
        g.fill(fullMarker - 1, top - 2, fullMarker + 1, top + 10, 0xFFFFF1B8);
        if (ticks >= ParcelThrowRules.OVERCHARGE) drawSpikes(g, width, height, mc.level.getGameTime());
    }

    private static void drawSpikes(net.minecraft.client.gui.GuiGraphics g, int width, int height, long tick) {
        float pulse = (float) (0.46 + 0.42 * Math.sin(tick * .85));
        int alpha = (int) (pulse * 255) << 24;
        int red = alpha | 0x00FF2030;
        for (int i = 0; i < 11; i++) {
            int x = i * width / 10;
            int y = i * height / 10;
            int len = 10 + (i % 3) * 4;
            for (int step = 0; step < len; step++) {
                int half = Math.max(0, 4 * (len - step) / len);
                g.fill(x - half, step, x + half + 1, step + 1, red);
                g.fill(x - half, height - 1 - step, x + half + 1, height - step, red);
                g.fill(step, y - half, step + 1, y + half + 1, red);
                g.fill(width - 1 - step, y - half, width - step, y + half + 1, red);
            }
        }
    }

    @SubscribeEvent public static void renderParcel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || visual == null
            || Minecraft.getInstance().level == null
            || !Minecraft.getInstance().level.dimension().location().equals(visual.dimension())) return;
        Vec3 position = parcelPosition();
        if (position == null) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
        pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
        pose.scale(.8f, .8f, .8f);
        var buffers = mc.renderBuffers().bufferSource();
        PackageEntity display = AllEntityTypes.PACKAGE.get().create(mc.level);
        if (display != null) {
            display.setBox(visual.box());
            var model = AllPartialModels.PACKAGES.get(net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(visual.box().getItem()));
            if (model != null) PackageRenderer.renderBox(display, (float) (mc.level.getGameTime() * 3),
                pose, buffers, 0x00F000F0, model);
        }
        buffers.endBatch(RenderType.solid());
        pose.popPose();
    }

    @SubscribeEvent public static void posePlayer(RenderPlayerEvent.Pre event) {
        renderingPlayer = event.getEntity().getUUID();
    }

    @SubscribeEvent public static void restorePose(RenderPlayerEvent.Post event) {
        if (event.getEntity().getUUID().equals(renderingPlayer)) renderingPlayer = null;
    }

    public static void applyParcelPose(net.minecraft.client.model.PlayerModel<?> model) {
        if (visual == null || visual.phase() != ParcelDeliveryNetwork.START
            || renderingPlayer == null || !renderingPlayer.equals(visual.sender())) return;
        double progress = Math.clamp(age() / ParcelThrowRules.WINDUP, 0, 1);
        float pull = (float) (0.5 + 0.35 * progress);
        model.body.yRot = visual.leftArm() ? -.28f : .28f;
        var arm = visual.leftArm() ? model.leftArm : model.rightArm;
        arm.xRot = -2.55f * pull;
        arm.yRot = visual.leftArm() ? -.52f : .52f;
        arm.zRot = visual.leftArm() ? -.42f : .42f;
    }

    private static void clear() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && holdsMovement(mc.player)) {
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.fallDistance = 0;
        }
        visual = null;
        renderingPlayer = null;
        if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }
}
