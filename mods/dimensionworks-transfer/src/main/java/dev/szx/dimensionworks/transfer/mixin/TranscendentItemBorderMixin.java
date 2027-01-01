package dev.szx.dimensionworks.transfer.mixin;

import com.anthonyhilyard.iceberg.util.GuiHelper;
import com.anthonyhilyard.itemborders.ItemBorders;
import com.anthonyhilyard.itemborders.config.ItemBordersConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Replaces the single-color Item Borders frame with a clockwise moving mineral-metal signal for transcendent tools. */
@Mixin(value = ItemBorders.class, remap = false)
public abstract class TranscendentItemBorderMixin {
    private static final String TRANSCENDENT_RARITY = "DIMENSIONWORKS_TRANSFER_TRANSCENDENT";
    private static final long CYCLE_MILLIS = 6_000L;
    private static final int[] MINERAL_PALETTE = {0x527E72, 0xA88754, 0x77847D, 0xB29D6E};

    @Inject(method = "renderBorder(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/inventory/Slot;)V",
        at = @At("HEAD"), cancellable = true, remap = false)
    private static void dimensionworks$renderTranscendentSlot(PoseStack poseStack, Slot slot, CallbackInfo ci) {
        if (isTarget(slot.getItem())) {
            renderFlow(poseStack, slot.getItem(), slot.x, slot.y);
            ci.cancel();
        }
    }

    @Inject(method = "renderBorder(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemStack;II)V",
        at = @At("HEAD"), cancellable = true, remap = false)
    private static void dimensionworks$renderTranscendentHotbar(PoseStack poseStack, ItemStack stack, int x, int y,
                                                                  CallbackInfo ci) {
        if (!ItemBordersConfig.getInstance().hotBar.get() || !isTarget(stack)) return;
        renderFlow(poseStack, stack, x, y);
        ci.cancel();
    }

    private static boolean isTarget(ItemStack stack) {
        return !stack.isEmpty() && TRANSCENDENT_RARITY.equals(stack.getRarity().name());
    }

    private static void renderFlow(PoseStack poseStack, ItemStack stack, int x, int y) {
        if (stack.isEmpty()) return;
        RenderSystem.disableDepthTest();
        poseStack.pushPose();
        poseStack.translate(0, 0, ItemBordersConfig.getInstance().overItems.get() ? 290 : 100);
        Matrix4f matrix = poseStack.last().pose();
        float time = (System.currentTimeMillis() % CYCLE_MILLIS) / (float) CYCLE_MILLIS;

        // Pixel order follows the screen perimeter clockwise: top, right, bottom, left.
        for (int i = 0; i < 15; i++) {
            drawPixel(matrix, x + i, y, i, time, false);
            drawPixel(matrix, x + 15, y + i, 15 + i, time, false);
            drawPixel(matrix, x + 15 - i, y + 15, 30 + i, time, false);
            drawPixel(matrix, x, y + 15 - i, 45 + i, time, false);

            // A dim outer halo makes the traveling spectrum read as light rather than a hue swap.
            drawPixel(matrix, x + i, y - 1, i, time, true);
            drawPixel(matrix, x + 16, y + i, 15 + i, time, true);
            drawPixel(matrix, x + 15 - i, y + 16, 30 + i, time, true);
            drawPixel(matrix, x - 1, y + 15 - i, 45 + i, time, true);
        }
        poseStack.popPose();
    }

    private static void drawPixel(Matrix4f matrix, int x, int y, int perimeterIndex, float time, boolean halo) {
        float hue = (perimeterIndex / 60.0f - time) % 1.0f;
        if (hue < 0) hue += 1.0f;
        int rgb = paletteColor(hue);
        int argb = ((halo ? 0x48 : 0xEE) << 24) | rgb;
        GuiHelper.drawGradientRect(matrix, -1, x, y, x + 1, y + 1, argb, argb);
    }

    private static int paletteColor(float phase) {
        float position = phase * MINERAL_PALETTE.length;
        int index = (int) position;
        float blend = position - index;
        int from = MINERAL_PALETTE[index % MINERAL_PALETTE.length];
        int to = MINERAL_PALETTE[(index + 1) % MINERAL_PALETTE.length];
        int red = interpolate((from >> 16) & 0xFF, (to >> 16) & 0xFF, blend);
        int green = interpolate((from >> 8) & 0xFF, (to >> 8) & 0xFF, blend);
        int blue = interpolate(from & 0xFF, to & 0xFF, blend);
        return red << 16 | green << 8 | blue;
    }

    private static int interpolate(int from, int to, float amount) {
        return from + Math.round((to - from) * amount);
    }
}
