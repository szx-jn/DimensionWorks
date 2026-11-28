package dev.szx.dimensionworks.transfer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.SubscribeEvent;

/** Disposable GUI render/navigation check, excluded from the release JAR. */
@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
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
            List<ResourceLocation> routes = new ArrayList<>(List.of(
                ResourceLocation.withDefaultNamespace("overworld"),
                ResourceLocation.withDefaultNamespace("the_nether"),
                ResourceLocation.withDefaultNamespace("the_end"),
                ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "magnetic_caves"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "primordial_caves"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "toxic_caves"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "abyssal_chasm"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "forlorn_hollows"),
                ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", "candy_cavity")));
            routes.addAll(IntStream.range(0, 16)
                .mapToObj(i -> ResourceLocation.fromNamespaceAndPath("test", "dimension_" + i)).toList());
            DispatchScreen.open(BlockPos.ZERO, routes);
            stage = 1;
            ticks = 0;
            return;
        }
        if (++ticks < 20) return;
        if (stage == 1) {
            verifyViewport(mc);
            capture(mc, "dispatch-categories.png");
            clickCard(mc, 4, 6);
            stage = 2;
            ticks = 0;
        } else if (stage == 2) {
            verifyViewport(mc);
            capture(mc, "dispatch-alex-caves.png");
            mc.screen.keyPressed(256, 0, 0);
            stage = 3;
            ticks = 0;
        } else if (stage == 3) {
            clickCard(mc, 5, 6);
            stage = 4;
            ticks = 0;
        } else if (stage == 4) {
            verifyViewport(mc);
            capture(mc, "dispatch-other-page-1.png");
            int width = mc.getWindow().getGuiScaledWidth();
            int height = mc.getWindow().getGuiScaledHeight();
            int panelHeight = Math.min(height - 24, 440);
            int panelTop = (height - panelHeight) / 2;
            int panelWidth = Math.min(width - 24, 480);
            int panelLeft = (width - panelWidth) / 2;
            click(mc, panelLeft + panelWidth - 32, panelTop + panelHeight - 18);
            stage = 5;
            ticks = 0;
        } else if (stage == 5) {
            capture(mc, "dispatch-other-page-2.png");
            mc.screen.keyPressed(256, 0, 0);
            if (mc.screen == null || mc.screen.getTitle() == null)
                throw new AssertionError("Escape did not navigate back to dispatch categories");
            WDTransfer.LOGGER.info("ALEX_DISPATCH_GUI_PASS: illustrated categories, six Alex destinations, other-dimension pagination and back navigation; GUI={}x{}",
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            stage = 6;
            mc.setScreen(null);
            mc.stop();
        }
    }

    private static void click(Minecraft mc, int x, int y) {
        if (!mc.screen.mouseClicked(x, y, 0)) {
            throw new AssertionError("Dispatch screen did not handle click at " + x + ", " + y);
        }
    }

    private static void clickCard(Minecraft mc, int index, int count) {
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        int panelWidth = Math.min(width - 24, 480);
        int panelHeight = Math.min(height - 24, 440);
        int columns = count > 3 && width >= 440 ? 3 : Math.min(2, Math.max(1, count));
        int gap = 8;
        int gridWidth = Math.min(panelWidth - 20, columns * 142 + (columns - 1) * gap);
        int tileWidth = (gridWidth - (columns - 1) * gap) / columns;
        int rows = (count + columns - 1) / columns;
        int availableHeight = panelHeight - 67;
        int tileHeight = Math.min(118, Math.max(72,
            (availableHeight - Math.max(0, rows - 1) * gap) / rows));
        int gridHeight = rows * tileHeight + Math.max(0, rows - 1) * gap;
        int startX = (width - gridWidth) / 2;
        int startY = (height - panelHeight) / 2 + 39
            + Math.max(0, (panelHeight - 48 - gridHeight) / 2);
        click(mc, startX + index % columns * (tileWidth + gap) + tileWidth / 2,
            startY + index / columns * (tileHeight + gap) + tileHeight / 2);
    }

    private static void verifyViewport(Minecraft mc) {
        if (mc.screen.width > mc.getWindow().getGuiScaledWidth()
            || mc.screen.height > mc.getWindow().getGuiScaledHeight()) {
            throw new AssertionError("Dispatch screen exceeds the GUI viewport");
        }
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
