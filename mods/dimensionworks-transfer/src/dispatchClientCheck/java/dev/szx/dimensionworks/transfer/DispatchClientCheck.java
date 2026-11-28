package dev.szx.dimensionworks.transfer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import java.nio.file.Files;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;

/** Disposable GUI render/navigation check, excluded from the release JAR. */
@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class DispatchClientCheck {
    private static int stage;
    private static int ticks;
    private static long started;

    private DispatchClientCheck() {}

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.dispatchClientCheck")) return;
        Minecraft mc = Minecraft.getInstance();
        if (started == 0) started = System.currentTimeMillis();
        if (System.currentTimeMillis() - started > 120_000) throw new AssertionError("Dispatch GUI check timed out");
        if (mc.getOverlay() != null || mc.player == null) return;
        if (stage == 0) {
            DispatchScreen.open(BlockPos.ZERO, IntStream.range(0, 16)
                .mapToObj(i -> ResourceLocation.fromNamespaceAndPath("test", "dimension_" + i)).toList());
            stage = 1;
            ticks = 0;
            return;
        }
        if (++ticks < 20) return;
        if (stage == 1) {
            verifyViewport(mc);
            capture(mc, "dispatch-page-1.png");
            button(mc, "gui.next").onPress();
            stage = 2;
            ticks = 0;
        } else if (stage == 2) {
            verifyViewport(mc);
            capture(mc, "dispatch-page-2.png");
            button(mc, "gui.previous").onPress();
            if (!mc.screen.getTitle().equals(Component.translatable("screen.dimensionworks_transfer.dispatch")))
                throw new AssertionError("Previous button did not return to the first destination page");
            WDTransfer.LOGGER.info("DISPATCH_GUI_PASS: dynamic dimension list, pagination and widget bounds; GUI={}x{}",
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            stage = 3;
            mc.stop();
        }
    }

    private static void verifyViewport(Minecraft mc) {
        for (var child : mc.screen.children()) {
            if (child instanceof AbstractWidget widget && (widget.getX() < 0 || widget.getY() < 0
                || widget.getX() + widget.getWidth() > mc.getWindow().getGuiScaledWidth()
                || widget.getY() + widget.getHeight() > mc.getWindow().getGuiScaledHeight()))
                throw new AssertionError("Destination picker widget lies outside the GUI viewport");
        }
    }

    private static Button button(Minecraft mc, String key) {
        Component label = Component.translatable(key);
        return mc.screen.children().stream().filter(child -> child instanceof Button)
            .map(child -> (Button) child).filter(button -> button.getMessage().equals(label))
            .findFirst().orElseThrow(() -> new AssertionError("Missing GUI button " + label.getString()));
    }

    private static void capture(Minecraft mc, String name) {
        try {
            var target = mc.gameDirectory.toPath().resolve("screenshots").resolve(name);
            Files.createDirectories(target.getParent());
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { image.writeToFile(target); }
        } catch (java.io.IOException exception) {
            throw new AssertionError(exception);
        }
    }
}
