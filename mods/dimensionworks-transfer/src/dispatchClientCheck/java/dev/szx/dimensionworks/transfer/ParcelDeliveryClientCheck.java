package dev.szx.dimensionworks.transfer;

import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.simibubi.create.content.logistics.box.PackageItem;
import dev.szx.dimensionworks.transfer.client.ParcelThrowClient;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** A real client use/release round trip in the isolated integrated-server world. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class ParcelDeliveryClientCheck {
    private static final ResourceLocation OVERCHARGE_SOUND =
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "parcel_overcharge");
    private static int stage;
    private static int ticks;
    private static long started;
    private static CameraType camera;
    private static Vec3 originalPosition;
    private static Vec3 anchor;
    private static boolean chargeScreenshot;
    private static int overchargeChimes;
    private static int initialDiamonds;
    private static double firstIncomingDistance = -1;
    private static boolean approachScreenshot;

    private static final SoundEventListener OVERCHARGE_LISTENER = (sound, event, range) -> {
        if (OVERCHARGE_SOUND.equals(sound.getLocation())) {
            require(!sound.isLooping(), "The overcharge cue must be a one-shot sound");
            overchargeChimes++;
        }
    };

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
                var parcel = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND)));
                PackageItem.addAddress(parcel, "@" + player.getGameProfile().getName());
                player.setItemInHand(InteractionHand.MAIN_HAND, parcel);
                player.inventoryMenu.broadcastChanges();
            });
            stage = 1;
        } else if (stage == 1 && PackageItem.isPackage(mc.player.getMainHandItem())) {
            require(PackageItem.getAddress(mc.player.getMainHandItem()).equals("@" + mc.player.getGameProfile().getName()),
                "The fixture must use a real self-addressed parcel");
            initialDiamonds = mc.player.getInventory().countItem(Items.DIAMOND);
            camera = mc.options.getCameraType();
            originalPosition = mc.player.position();
            mc.getSoundManager().addListener(OVERCHARGE_LISTENER);
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            stage = 2;
        } else if (stage == 2 && mc.player.isUsingItem()) {
            int used = mc.player.getUseItem().getUseDuration(mc.player) - mc.player.getUseItemRemainingTicks();
            if (!chargeScreenshot && used >= 25) {
                require(overchargeChimes == 0, "The cue must stay silent before overcharge");
                saveScreenshot(mc, "parcel-charge.png");
                chargeScreenshot = true;
            }
            if (used < ParcelThrowRules.OVERCHARGE + 36) return;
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
                Vec3 parcel = ParcelThrowClient.parcelPosition();
                if (mc.player.position().distanceToSqr(originalPosition) < 4) {
                    if (parcel == null || parcel.distanceToSqr(originalPosition) > 144) return;
                    double distance = parcel.distanceTo(mc.player.getBoundingBox().getCenter());
                    if (firstIncomingDistance < 0) firstIncomingDistance = distance;
                    if (!approachScreenshot && firstIncomingDistance - distance > 3) {
                        require(mc.player.getInventory().countItem(Items.DIAMOND) == initialDiamonds
                                && ParcelThrowClient.cameraFrame() != null,
                            "The client must display the incoming parcel before impact and inventory delivery");
                        saveScreenshot(mc, "parcel-throw-approach.png");
                        approachScreenshot = true;
                    }
                    return;
                }
                require(mc.player.position().distanceToSqr(anchor) < 1.0e-6
                    && ParcelThrowClient.cameraFrame() != null && parcel != null,
                    "The real client must stay at the airborne anchor throughout the throw");
                mc.player.setDeltaMovement(0, -1.4, 0);
                mc.player.move(MoverType.SELF, mc.player.getDeltaMovement());
                require(mc.player.position().distanceToSqr(anchor) < 1.0e-6 && mc.player.getDeltaMovement().equals(Vec3.ZERO),
                    "Client-side downward movement must be canceled");
                ++ticks;
                if (ticks == ParcelThrowRules.WINDUP - 4) {
                    verifyCapeFollowsTorso(mc);
                    saveScreenshot(mc, "parcel-throw-windup.png");
                }
                if (ticks == ParcelThrowRules.WINDUP + 5) saveScreenshot(mc, "parcel-throw-flight.png");
                if (ticks == ParcelThrowRules.ARRIVAL - 5) saveScreenshot(mc, "parcel-throw-exit.png");
                return;
            }
            require(ticks >= ParcelThrowRules.WINDUP && approachScreenshot,
                "The addressed package must fly back and visibly approach before impact");
            if (mc.player.position().distanceToSqr(originalPosition) >= 4
                || mc.player.getInventory().countItem(Items.DIAMOND) == initialDiamonds) return;
            require(mc.options.getCameraType() == camera && !PackageItem.isPackage(mc.player.getMainHandItem())
                    && mc.player.getInventory().countItem(Items.DIAMOND) == initialDiamonds + 1,
                "The real END must restore the camera and deliver the parcel once on impact");
            require(overchargeChimes == 1, "Expected one overcharge cue while holding and throwing, got " + overchargeChimes);
            mc.getSoundManager().removeListener(OVERCHARGE_LISTENER);
            WDTransfer.LOGGER.info("PARCEL_DELIVERY_CLIENT_CHECK_PASS: charge HUD and one cue, animated cape, {} held ticks, rendered approach and cargo delivered on impact, camera restored",
                ticks);
            stage = 5;
            mc.stop();
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void verifyCapeFollowsTorso(Minecraft mc) {
        var skin = mc.player.getSkin();
        var capeSkin = new PlayerSkin(skin.texture(), null, skin.texture(), null, skin.model(), false);
        var model = new PlayerModel<AbstractClientPlayer>(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
        var cape = new CapeLayer(new RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>() {
            @Override public PlayerModel<AbstractClientPlayer> getModel() { return model; }
            @Override public ResourceLocation getTextureLocation(AbstractClientPlayer player) { return skin.texture(); }
        });
        var thrower = capePlayer(mc, mc.player.getUUID(), capeSkin);
        var bystander = capePlayer(mc, UUID.randomUUID(), capeSkin);
        ParcelThrowClient.applyParcelPose(thrower, model);
        require(Math.abs(model.body.xRot) > .2f, "The cape fixture must sample a visible torso bend");
        var torso = new PoseStack();
        model.body.translateAndRotate(torso);
        var neutral = capeVertex(cape, bystander);
        var expected = torso.last().pose().transformPosition(new Vector3f(neutral));
        require(expected.distance(neutral) > .05f
                && capeVertex(cape, thrower).distance(expected) < 1.0e-5f,
            "The actual cape layer must inherit the thrower's torso transform only");
    }

    private static RemotePlayer capePlayer(Minecraft mc, UUID uuid, PlayerSkin skin) {
        return new RemotePlayer(mc.level, new GameProfile(uuid, "CapeFixture")) {
            @Override public PlayerSkin getSkin() { return skin; }
            @Override public boolean isModelPartShown(PlayerModelPart part) { return true; }
        };
    }

    private static Vector3f capeVertex(CapeLayer cape, AbstractClientPlayer player) {
        var pose = new PoseStack();
        try (var bytes = new ByteBufferBuilder(2048)) {
            var buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS, DefaultVertexFormat.NEW_ENTITY);
            cape.render(pose, ignored -> buffer, LightTexture.FULL_BRIGHT, player, 0, 0, 0, 0, 0, 0);
            require(pose.clear() && pose.last().pose().equals(new Matrix4f()),
                "Cape rendering must restore the pose stack");
            try (var mesh = buffer.buildOrThrow()) {
                var vertices = mesh.vertexBuffer();
                return new Vector3f(vertices.getFloat(0), vertices.getFloat(4), vertices.getFloat(8));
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
