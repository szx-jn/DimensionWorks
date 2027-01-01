package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

import static dev.szx.dimensionworks.transfer.tutorial.TutorialPresentationFlow.*;

@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TutorialOverlay {
    private static final ResourceLocation SKY = layer("sky");
    private static final ResourceLocation WORKS = layer("works");
    private static final ResourceLocation PARCEL = layer("parcel");
    private static final ResourceLocation HEART = layer("heart");
    private static final ResourceLocation RELAY = layer("relay");
    private static final String PREFIX = "message.dimensionworks_transfer.tutorial_";
    private static int stage = NOT_STARTED;
    private static int lastCue;
    private static long started, nextAck;

    private TutorialOverlay() {}

    private static ResourceLocation layer(String name) {
        return ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "textures/gui/archive/" + name + ".png");
    }

    public static boolean isLocked() { return stage == STORY; }
    public static boolean prompting() { return stage == ENTRY_PROMPT; }

    public static void setPresentation(int value) {
        if (value < STORY || value > COMPLETE) throw new IllegalArgumentException("Invalid stage: " + value);
        stage = value;
        started = Util.getMillis();
        nextAck = started + STORY_DURATION_MILLIS;
        lastCue = -1;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        stage = NOT_STARTED;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!isLocked() || mc.player == null || mc.isPaused()) return;
        long now = Util.getMillis();
        int cue = sceneAt(now - started);
        if (cue != lastCue && cue < SCENE_COUNT) {
            lastCue = cue;
            var sound = switch (cue) {
                case 0 -> SoundEvents.IRON_TRAPDOOR_CLOSE;
                case 1 -> SoundEvents.PISTON_EXTEND;
                case 2 -> SoundEvents.BEACON_ACTIVATE;
                default -> SoundEvents.AMETHYST_BLOCK_CHIME;
            };
            mc.player.playSound(sound, .45f, cue == 3 ? 1.2f : .76f);
        }
        if (now >= nextAck) {
            TransferNetwork.completeTutorialPresentation();
            nextAck = now + 1000;
        }
    }

    @SubscribeEvent
    public static void renderStory(RenderGuiEvent.Pre event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !isLocked() || TransitSequence.flightActive()) return;
        event.setCanceled(true);
        archive(event.getGuiGraphics(), mc.font, Util.getMillis() - started);
    }

    @SubscribeEvent
    public static void renderPrompt(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (prompting() && mc.player != null && mc.screen == null && !TransitSequence.flightActive()) {
            prompt(event.getGuiGraphics(), mc.font);
        }
    }

    private static void archive(GuiGraphics g, Font font, long elapsed) {
        int w = g.guiWidth(), h = g.guiHeight();
        float t = Math.min(4, (float) elapsed / SCENE_DURATION_MILLIS);
        float rise = ease(t, .78f, 1.5f), open = ease(t, 1.74f, 2.46f), resolve = ease(t, 2.94f, 3.58f);
        float pulse = (float) Math.sin(t * 18);
        float scale = Math.max(w / 492f, h / 256f);
        float unit = Math.min(w / 320f, h / 220f);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        sprite(g, SKY, w / 2f, h / 2f + rise * h * .06f, 512 * scale, 256 * scale, 0, 1);
        sprite(g, WORKS, w / 2f + (t - .6f) * 8 * scale, h / 2f + rise * h * .33f,
            512 * scale, 256 * scale, 0, 1 - open);
        float x = w / 2f, y = h * .43f;
        sprite(g, PARCEL, x - (1 - t) * 12 * scale, h / 2f + (43 - 32) * scale + rise * h * .33f,
            64 * scale, 64 * scale, 0, 1 - rise);
        g.setColor(1, 1, 1, 1);
        TransitBackground.render(g, open);
        float radius = (52 * rise + 32 * open + 37 * resolve) * unit;
        sprite(g, RELAY, x, y, 2 * radius, 2 * radius, -37 * t, rise);
        sprite(g, RELAY, x, y, 1.43f * radius, 1.43f * radius, 52 * t, open);
        float size = (52 + 3 * pulse - 20 * open) * unit;
        sprite(g, HEART, x, y, size, size, 0, rise * (1 - resolve));
        float box = (20 + 68 * resolve) * unit;
        sprite(g, PARCEL, x, y - (4 + pulse * 2) * unit, box, box, 0, resolve);
        g.setColor(1, 1, 1, 1);
        g.fill(0, 0, w, h / 14, 0xff0a0e0d);
        g.fillGradient(0, h * 7 / 10, w, h, 0x000a0e0d, 0xff0a0e0d);
        g.fill(0, h * 13 / 14, w, h, 0xff0a0e0d);
        int alpha = (int) (255 * sceneOpacity(elapsed));
        if (alpha >= 5) {
            var lines = font.split(Component.translatable(PREFIX + "scene_" + sceneAt(elapsed)), w - 32);
            int top = h * 85 / 100 - lines.size() * (font.lineHeight + 2) / 2;
            for (var line : lines) {
                g.drawString(font, line, (w - font.width(line)) / 2, top, (alpha << 24) | 0xffe4dfd0, true);
                top += font.lineHeight + 2;
            }
        }
        for (int i = 0; i < SCENE_COUNT; i++) {
            int left = w / 2 - 42 + i * 22;
            g.fill(left, h * 95 / 100, left + 18, h * 95 / 100 + 1, 0xff36423b);
            g.fill(left, h * 95 / 100, left + (int) (18 * Math.clamp(t - i, 0, 1)), h * 95 / 100 + 1, 0xffc4a36c);
        }
    }

    private static float ease(float t, float start, float end) {
        float f = Math.clamp((t - start) / (end - start), 0, 1);
        return f * f * (3 - 2 * f);
    }

    private static void sprite(GuiGraphics g, ResourceLocation image, float x, float y,
                               float width, float height, float angle, float alpha) {
        if (alpha <= 0) return;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        if (angle != 0) g.pose().mulPose(Axis.ZP.rotationDegrees(angle));
        g.pose().scale(width / 256, height / 256, 1);
        g.setColor(1, 1, 1, alpha);
        g.blit(image, -128, -128, 0, 0, 256, 256, 256, 256);
        g.pose().popPose();
    }

    private static void prompt(GuiGraphics g, Font font) {
        var mapping = TransferKeyMappings.OPEN_TRANSFER;
        Component text = mapping.isUnbound() ? Component.translatable(PREFIX + "unbound")
            : Component.translatable(PREFIX + "enter", mapping.getTranslatedKeyMessage().copy()
                .withStyle(style -> style.withColor(0xffc4a36c).withBold(true)));
        var lines = font.split(text, g.guiWidth() - 36);
        int half = lines.stream().mapToInt(font::width).max().orElseThrow() / 2 + 10;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 3;
        g.fill(x - half, y - 6, x + half, y + 4 + lines.size() * 11, 0xdc0b110e);
        g.fill(x - half, y - 6, x - half + 2, y + 4 + lines.size() * 11, 0xff639b83);
        for (var line : lines) {
            g.drawString(font, line, x - font.width(line) / 2, y, 0xffe6e6dd, true);
            y += 11;
        }
    }
}
