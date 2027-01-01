package dev.szx.dimensionworks.transfer.client;

import com.mojang.math.Axis;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.box.PackageStyles;
import dev.szx.dimensionworks.transfer.WDTransfer;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import static dev.szx.dimensionworks.transfer.client.FusionMotion.ease;
import static dev.szx.dimensionworks.transfer.client.FusionMotion.HIT;
import static dev.szx.dimensionworks.transfer.client.FusionMotion.LEAP;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class FusionLight {
    private static final RenderType HEART = material("gui/archive/heart");
    private static final RenderType SPARK = material("gui/archive/spark");
    private static final RenderType STAR = material("entity/transit_star");

    private FusionLight() {}
    private static RenderType material(String name) {
        return RenderType.entityTranslucentEmissive(ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID,
            "textures/" + name + ".png"), false);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.level.dimension() != Level.OVERWORLD) return;
        if (!(mc.screen instanceof StationOpening scene)) return;
        var path = scene.motion;
        double t = scene.seconds();
        if (t > 9) return;
        if (t < HIT) parcel(event, path, t);
        if (t > .58 && t < 1.51) {
            for (int i = 0; i < 12; i++) {
                double u = (t * 2.3 + i * .37) % 1;
                var p = path.belt().add((i % 2 == 0 ? 1 : -1) * (.42 + .24 * u), .24 + .46 * Math.sin(u * Math.PI), -.65 * u);
                draw(event, STAR, p, .13 * (1 - u), i * 12, 0xb58a4e, 1 - ease(t, LEAP, 1.51));
            }
        }
        if (t >= HIT && t < HIT + .54) {
            double u = (t - HIT) / .54;
            for (int i = 0; i < 14; i++) {
                Vec3 point = path.box(HIT).add(.82 * u * Math.cos(i * 2.4), (1.29 + .26 * (i % 4)) * u - 2.69 * u * u,
                    1.07 * u * Math.sin(i * 2.4));
                draw(event, STAR, point, .24 * (1 - u), 330 * u + 21 * i, i % 2 == 0 ? 0xb58a4e : 0xb6d0bf, 1 - u);
            }
            var heart = path.box(HIT).lerp(path.chest(), ease(t, HIT, HIT + .16)).add(.27, 0, 0);
            draw(event, HEART, heart, .55 * (1 - u), 0, 0xffffff, 1 - u);
        }
        if (t >= HIT) {
            light(event, path, t, 1, 0xb58a4e, 0xe1c37d);
            light(event, path, t, -1, 0x477f70, 0x9bc8b1);
        }
        var source = mc.renderBuffers().bufferSource();
        source.endBatch(STAR);
        source.endBatch(HEART);
        source.endBatch(SPARK);
    }

    private static void parcel(RenderLevelStageEvent event, FusionMotion path, double t) {
        var item = (PackageItem) PackageStyles.getDefaultBox().getItem();
        var model = AllPartialModels.PACKAGES.get(BuiltInRegistries.ITEM.getKey(item));
        var pose = event.getPoseStack();
        var source = Minecraft.getInstance().renderBuffers().bufferSource();
        Vec3 d = path.box(t).subtract(event.getCamera().getPosition());
        float spin = (float) Math.max(0, (t - LEAP) / (HIT - LEAP));
        pose.pushPose();
        try {
            pose.translate(d.x, d.y, d.z);
            pose.mulPose(Axis.XP.rotationDegrees(-360 * spin));
            pose.mulPose(Axis.YP.rotationDegrees(14 + 84 * spin));
            float scale = 12f / item.style.width();
            pose.scale(scale, scale, scale);
            pose.translate(-.5, -item.style.height() / 32.0, -.5);
            CachedBuffers.partial(model, Blocks.AIR.defaultBlockState()).light(LightTexture.FULL_BRIGHT)
                .renderInto(pose, source.getBuffer(RenderType.solid()));
            source.endBatch(RenderType.solid());
        } finally {
            pose.popPose();
        }
    }

    private static void light(RenderLevelStageEvent event, FusionMotion path, double t, int side, int color, int core) {
        double alpha = ease(t, HIT, HIT + .09) - ease(t, 8.76, 9);
        double size = .58 + .45 * ease(t, 2.88, 4.36) + .54 * ease(t, 4.91, 5.63) + .045 * Math.sin(13 * t);
        // 按实际轨迹取样，垂直加速时缩短采样间隔，避免尾迹穿过镜头。
        double span = .32 - .29 * ease(t, 4.64, 5.57);
        for (int i = 32; i > 0; i--) {
            double at = t - span * i / 32;
            if (at < HIT) continue;
            double fade = 1 - i / 33.0;
            draw(event, SPARK, path.spark(at, side), size * (.08 + .39 * fade), 0, color, .59 * fade * alpha);
        }
        Vec3 center = path.spark(t, side);
        draw(event, SPARK, center, size, 0, color, alpha);
        draw(event, SPARK, center, size * .51, 0, core, alpha);
        draw(event, SPARK, center, size * .25, 0, 0xffffff, alpha);
    }

    private static void draw(RenderLevelStageEvent event, RenderType type, Vec3 pos, double size,
                             double angle, int color, double alpha) {
        if (alpha <= .01) return;
        var stack = event.getPoseStack();
        var d = pos.subtract(event.getCamera().getPosition());
        stack.pushPose();
        stack.translate(d.x, d.y, d.z);
        stack.mulPose(event.getCamera().rotation());
        stack.mulPose(Axis.ZP.rotationDegrees((float) angle));
        var out = Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(type);
        for (int i = 0; i < 4; i++) {
            int u = i == 1 || i == 2 ? 1 : 0, v = i < 2 ? 1 : 0;
            out.addVertex(stack.last().pose(), (u - .5f) * (float) size, (.5f - v) * (float) size, 0)
                .setColor((int) (255 * alpha) << 24 | color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(0, 0, 1);
        }
        stack.popPose();
    }
}
