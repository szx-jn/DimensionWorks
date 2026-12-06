package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllEntityTypes;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageEntity;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageRenderer;
import net.minecraft.client.renderer.RenderType;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryNetwork;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelThrowClient {
    private static final ResourceLocation OVERCHARGE_SOUND =
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "parcel_overcharge");
    private static ParcelDeliveryNetwork.Visual visual;
    private static long phaseStartNanos;
    private static boolean overchargeChimed;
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
        if (holdsLocalPlayer(mc.player) && !next.session().equals(visual.session())) return;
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

    public static boolean holdsLocalPlayer(Player player) {
        return visual != null && visual.sender().equals(player.getUUID());
    }

    public static TransitSequence.CameraFrame cameraFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !holdsLocalPlayer(mc.player)
            || !mc.level.dimension().location().equals(visual.dimension())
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
        if (mc.player == null || !mc.player.isAlive()) { clear(); return; }
        if (chargeTicks(mc.player) < ParcelThrowRules.OVERCHARGE) {
            overchargeChimed = false;
        } else if (!overchargeChimed) {
            overchargeChimed = true;
            mc.getSoundManager().play(new SimpleSoundInstance(OVERCHARGE_SOUND, SoundSource.PLAYERS, 1, 1,
                mc.player.getRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true));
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
        if (visual != null && !holdsLocalPlayer(mc.player) && age() > (visual.phase() == ParcelDeliveryNetwork.START
            ? ParcelThrowRules.WINDUP + ParcelThrowRules.FLIGHT + 30 : ParcelThrowRules.HOVER)) clear();
    }

    @SubscribeEvent public static void selectedItemName(RenderGuiLayerEvent.Pre event) {
        if (!event.getName().equals(VanillaGuiLayers.SELECTED_ITEM_NAME)) return;
        var player = Minecraft.getInstance().player;
        if (player != null && chargeTicks(player) >= 0) event.setCanceled(true);
    }

    @SubscribeEvent public static void hud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        int ticks = chargeTicks(mc.player);
        if (ticks >= 0) {
            ParcelChargeHud.render(event.getGuiGraphics(), ticks + event.getPartialTick().getGameTimeDeltaPartialTick(false),
                Math.max(mc.gui.leftHeight, mc.gui.rightHeight));
        }
    }

    private static int chargeTicks(Player player) {
        ItemStack stack = player.getUseItem();
        return player.isUsingItem() && PackageItem.isPackage(stack)
            ? stack.getUseDuration(player) - player.getUseItemRemainingTicks() : -1;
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
        visual = null;
        renderingPlayer = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) overchargeChimed = false;
        if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }
}
