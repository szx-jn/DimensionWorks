package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryNetwork;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelThrowClient {
    private static final ResourceLocation OVERCHARGE_SOUND =
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "parcel_overcharge");
    private static ParcelDeliveryNetwork.Visual visual;
    private static long phaseStartNanos;
    private static long frameNanos;
    private static boolean overchargeChimed;
    private static CameraType previousCamera;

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
        if (newPhase) frameNanos = phaseStartNanos = System.nanoTime();
        if (mc.player.getUUID().equals(next.sender()) && previousCamera == null) {
            previousCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (next.phase() == ParcelDeliveryNetwork.HOVER && newPhase) {
            mc.player.playSound(SoundEvents.GENERIC_EXPLODE.value(), .22f, 1.7f);
        }
    }

    private static double age(long now) { return (now - phaseStartNanos) / 50_000_000.0; }

    @SubscribeEvent public static void frame(RenderFrameEvent.Pre event) {
        if (visual != null) frameNanos = System.nanoTime();
    }

    public static boolean holdsLocalPlayer(Player player) {
        return visual != null && visual.sender().equals(player.getUUID());
    }

    public static TransitSequence.CameraFrame cameraFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !holdsLocalPlayer(mc.player) || !visibleIn(mc)) return null;
        Vec3 direction = visual.direction();
        Vec3 camera;
        Vec3 focus;
        if (visual.phase() == ParcelDeliveryNetwork.HOVER) {
            focus = visual.anchor();
            camera = focus.subtract(direction.scale(5)).add(0, 2.2, 0);
        } else {
            var shot = ParcelThrowMotion.shot(age(frameNanos), visual.anchor(), direction);
            camera = shot.eye();
            focus = shot.focus();
        }
        Vec3 look = focus.subtract(camera).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
        return new TransitSequence.CameraFrame(camera, yaw, pitch, true);
    }

    public static Vec3 parcelPosition() {
        Minecraft mc = Minecraft.getInstance();
        return visibleIn(mc) ? parcelPosition(age(frameNanos), playerScale(mc)) : null;
    }

    private static boolean visibleIn(Minecraft mc) {
        return visual != null && mc.level != null && mc.level.dimension().location().equals(visual.dimension());
    }

    private static float playerScale(Minecraft mc) {
        if (mc.player != null && holdsLocalPlayer(mc.player)) return mc.player.getScale();
        Player sender = mc.level.getPlayerByUUID(visual.sender());
        return sender != null ? sender.getScale() : 1;
    }

    private static Vec3 parcelPosition(double age, float scale) {
        return visual.phase() == ParcelDeliveryNetwork.START
            ? ParcelThrowMotion.parcel(age, visual.anchor(), visual.direction(), scale)
            : visual.anchor().add(0, .15, 0);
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
        double age = age(System.nanoTime());
        if (visibleIn(mc) && visual.phase() == ParcelDeliveryNetwork.START
            && age >= ParcelThrowRules.WINDUP && age < ParcelThrowRules.ARRIVAL
            && (mc.level.getGameTime() & 1) == 0) {
            Vec3 position = parcelPosition(age, playerScale(mc));
            for (int i = 0; i < 4; i++) {
                double angle = i * Math.PI / 2 + mc.level.getGameTime() * .18;
                Vec3 point = position.add(Math.cos(angle) * .8, Math.sin(mc.level.getGameTime() * .4 + i) * .3,
                    Math.sin(angle) * .8);
                mc.level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z,
                    Math.cos(angle) * -.15, 0, Math.sin(angle) * -.15);
            }
        }
        if (visual != null && !holdsLocalPlayer(mc.player) && age > (visual.phase() == ParcelDeliveryNetwork.START
            ? ParcelThrowRules.ARRIVAL + 30 : ParcelThrowRules.HOVER)) clear();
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
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        Minecraft mc = Minecraft.getInstance();
        if (!visibleIn(mc)) return;
        boolean throwing = visual.phase() == ParcelDeliveryNetwork.START;
        double age = age(frameNanos);
        if (throwing && age >= ParcelThrowRules.ARRIVAL) return;
        var model = AllPartialModels.PACKAGES.get(BuiltInRegistries.ITEM.getKey(visual.box().getItem()));
        if (model == null || !(visual.box().getItem() instanceof PackageItem item)) return;
        float playerScale = throwing ? playerScale(mc) : 1;
        Vec3 position = parcelPosition(age, playerScale);
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        try {
            pose.translate(position.x - camera.x, position.y - camera.y, position.z - camera.z);
            if (throwing) {
                pose.mulPose(Axis.YP.rotationDegrees(-throwYaw()));
                pose.mulPose(Axis.XP.rotationDegrees(ParcelThrowMotion.parcelPitch(age)));
            } else {
                pose.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
                pose.mulPose(Axis.YP.rotationDegrees((float) -(mc.level.getGameTime() * 3 + 90)));
            }
            float scale = throwing ? 8.4f / item.style.width() * ParcelThrowMotion.PLAYER_MODEL_SCALE * playerScale : .8f;
            pose.scale(scale, scale, scale);
            pose.translate(-.5, throwing ? -item.style.height() / 32.0 : 0, -.5);
            CachedBuffers.partial(model, Blocks.AIR.defaultBlockState()).light(LightTexture.FULL_BRIGHT)
                .renderInto(pose, buffers.getBuffer(RenderType.solid()));
            buffers.endBatch(RenderType.solid());
        } finally {
            pose.popPose();
        }
    }

    public static boolean isThrowing(LivingEntity entity) {
        return visual != null && visual.phase() == ParcelDeliveryNetwork.START
            && visual.sender().equals(entity.getUUID()) && entity.level().dimension().location().equals(visual.dimension());
    }

    public static boolean orientThrower(Player player, PoseStack pose) {
        if (!isThrowing(player)) return false;
        pose.mulPose(Axis.YP.rotationDegrees(180 - throwYaw()));
        return true;
    }

    private static float throwYaw() {
        return (float) Math.toDegrees(Math.atan2(-visual.direction().x, visual.direction().z));
    }

    public static void applyParcelPose(LivingEntity entity, PlayerModel<?> model) {
        if (isThrowing(entity)) ParcelThrowRig.apply(model, ParcelThrowMotion.pose(age(frameNanos)));
    }

    private static void clear() {
        visual = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) overchargeChimed = false;
        if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }
}
