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
import net.minecraft.core.particles.DustParticleOptions;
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
import org.joml.Vector3f;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelThrowClient {
    private static final ResourceLocation OVERCHARGE_SOUND =
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "parcel_overcharge");
    private static final DustParticleOptions PURSUIT_SPARK =
        new DustParticleOptions(new Vector3f(.24f, .67f, .58f), .85f);
    private static final long TICK_NANOS = 50_000_000;
    private static final double ROLL_TICKS = 12;
    private static ParcelDeliveryNetwork.Visual visual;
    private static long phaseStartNanos;
    private static long frameNanos;
    private static Vec3 approachFrom;
    private static long approachSampleNanos;
    private static long approachEndNanos;
    private static boolean overchargeChimed;
    private static CameraType previousCamera;

    private ParcelThrowClient() {}

    public static void receive(ParcelDeliveryNetwork.Visual next) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        long now = System.nanoTime();
        if (next.phase() == ParcelDeliveryNetwork.END) {
            if (visual != null && visual.session().equals(next.session())) {
                if (visual.phase() == ParcelDeliveryNetwork.APPROACH && approachEndNanos == 0) {
                    // Give the last position sample one frame interval to reach the impact point.
                    approachEndNanos = now + TICK_NANOS;
                    restoreCamera(mc);
                } else if (approachEndNanos == 0) {
                    clear();
                }
            }
            return;
        }
        if (holdsLocalPlayer(mc.player) && !next.session().equals(visual.session())) return;
        boolean newPhase = visual == null || !visual.session().equals(next.session()) || visual.phase() != next.phase()
            || !visual.dimension().equals(next.dimension());
        if (next.phase() == ParcelDeliveryNetwork.APPROACH && (newPhase || !next.anchor().equals(visual.anchor()))) {
            approachFrom = newPhase ? next.anchor() : visual.anchor();
            approachSampleNanos = now;
            if (!newPhase && visibleIn(mc)) pursuitTrail(mc, approachFrom, next.anchor(), age(now));
        }
        visual = next;
        approachEndNanos = 0;
        if (newPhase) frameNanos = phaseStartNanos = now;
        if (mc.player.getUUID().equals(next.sender()) && previousCamera == null) {
            previousCamera = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private static double age(long now) { return (now - phaseStartNanos) / (double) TICK_NANOS; }

    @SubscribeEvent public static void frame(RenderFrameEvent.Pre event) {
        if (visual != null) frameNanos = System.nanoTime();
    }

    public static boolean holdsLocalPlayer(Player player) {
        return visual != null && approachEndNanos == 0 && visual.sender().equals(player.getUUID());
    }

    public static TransitSequence.CameraFrame cameraFrame() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !holdsLocalPlayer(mc.player) || !visibleIn(mc)) return null;
        Vec3 direction = visual.direction();
        Vec3 camera;
        Vec3 focus;
        if (visual.phase() == ParcelDeliveryNetwork.APPROACH) {
            Vec3 parcel = approachPosition();
            Player target = mc.level.getPlayerByUUID(visual.subject());
            Vec3 recipient = target == null ? parcel : target.getBoundingBox().getCenter();
            focus = parcel.lerp(recipient, .5);
            camera = recipient.subtract(direction.scale(7)).add(0, 2.5, 0);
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
            : approachPosition();
    }

    private static Vec3 approachPosition() {
        return approachFrom.lerp(visual.anchor(), Math.clamp((frameNanos - approachSampleNanos) / (double) TICK_NANOS, 0, 1));
    }

    private static void pursuitTrail(Minecraft mc, Vec3 from, Vec3 to, double age) {
        Vec3 forward = to.subtract(from).normalize();
        Vec3 up = Math.abs(forward.y) < .95 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 right = forward.cross(up).normalize();
        Vec3 lift = right.cross(forward);
        for (int i = 0; i < 2; i++) {
            double angle = (age - i * .5) * (2 * Math.PI / ROLL_TICKS) + i * Math.PI;
            Vec3 radial = right.scale(Math.cos(angle)).add(lift.scale(Math.sin(angle)));
            Vec3 point = from.add(forward.scale(-.24 - i * .35)).add(radial.scale(.34));
            mc.level.addParticle(PURSUIT_SPARK, point.x, point.y, point.z, radial.x * .06, radial.y * .06, radial.z * .06);
        }
        Vec3 smoke = from.add(forward.scale(-.48));
        mc.level.addParticle(ParticleTypes.SMOKE, smoke.x, smoke.y, smoke.z, -.06 * forward.x,
            .015 - .06 * forward.y, -.06 * forward.z);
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
        long now = System.nanoTime();
        double age = age(now);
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
        if (visual != null && !holdsLocalPlayer(mc.player)) {
            if (approachEndNanos != 0 && now >= approachEndNanos
                || visual.phase() == ParcelDeliveryNetwork.APPROACH && now - approachSampleNanos > 20 * TICK_NANOS
                || visual.phase() == ParcelDeliveryNetwork.START && age > ParcelThrowRules.ARRIVAL + 30) clear();
        }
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
                pose.mulPose(Axis.YP.rotationDegrees(ParcelThrowMotion.modelYaw(visual.direction())));
                pose.mulPose(Axis.XP.rotationDegrees(ParcelThrowMotion.parcelPitch(age)));
            } else {
                Vec3 direction = visual.anchor().subtract(approachFrom);
                if (direction.horizontalDistanceSqr() < 1.0e-6) direction = visual.direction();
                pose.mulPose(Axis.YP.rotationDegrees(ParcelThrowMotion.modelYaw(direction)));
                float turn = (float) (age % ROLL_TICKS * (360 / ROLL_TICKS));
                pose.mulPose(Axis.ZP.rotationDegrees(18 * Mth.sin(turn * Mth.DEG_TO_RAD)));
                pose.mulPose(Axis.XP.rotationDegrees(turn));
            }
            float scale = throwing ? 8.4f / item.style.width() * ParcelThrowMotion.PLAYER_MODEL_SCALE * playerScale
                : ParcelThrowRules.ARRIVAL_MODEL_SCALE;
            pose.scale(scale, scale, scale);
            pose.translate(-.5, -item.style.height() / 32.0, -.5);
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
        pose.mulPose(Axis.YP.rotationDegrees(ParcelThrowMotion.modelYaw(visual.direction())));
        return true;
    }

    public static void applyParcelPose(LivingEntity entity, PlayerModel<?> model) {
        if (isThrowing(entity)) ParcelThrowRig.apply(model, ParcelThrowMotion.pose(age(frameNanos)));
    }

    private static void clear() {
        visual = null;
        approachEndNanos = 0;
        approachFrom = null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) overchargeChimed = false;
        restoreCamera(mc);
    }

    private static void restoreCamera(Minecraft mc) {
        if (previousCamera != null) {
            mc.options.setCameraType(previousCamera);
            previousCamera = null;
        }
    }
}
