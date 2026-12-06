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
                require(mc.player.position().distanceToSqr(anchor) < 1.0e-6
                    && ParcelThrowClient.cameraFrame() != null && ParcelThrowClient.parcelPosition() != null,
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
            require(ticks >= ParcelThrowRules.WINDUP, "The unaddressed package must travel before it is lost");
            if (mc.player.position().distanceToSqr(originalPosition) >= 4) return;
            require(mc.options.getCameraType() == camera && mc.player.getMainHandItem().isEmpty(),
                "The real END must restore the camera and consume the lost parcel exactly once");
            require(overchargeChimes == 1, "Expected one overcharge cue while holding and throwing, got " + overchargeChimes);
            mc.getSoundManager().removeListener(OVERCHARGE_LISTENER);
            WDTransfer.LOGGER.info("PARCEL_DELIVERY_CLIENT_CHECK_PASS: unaddressed charge HUD and one overcharge cue, animated cape, {} held ticks against downward movement, consumed parcel and camera restored",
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
