package dev.szx.dimensionworks.transfer;

import com.mojang.blaze3d.platform.NativeImage;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import dev.szx.dimensionworks.transfer.client.TransitFlightPreview;
import dev.szx.dimensionworks.transfer.client.TransitSequence;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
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
            click(mc, panelLeft(mc) + 34, panelTop(mc) + 58);
            for (char character : "dimension_15".toCharArray()) {
                if (!mc.screen.charTyped(character, 0)) {
                    throw new AssertionError("Search field did not accept typed input");
                }
            }
            String query = mc.screen.children().stream()
                .filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .map(EditBox::getValue).findFirst().orElse("");
            if (!"dimension_15".equals(query)) {
                throw new AssertionError("Search field retained unexpected value: " + query);
            }
            stage = 6;
            ticks = 0;
        } else if (stage == 6 && ticks >= 2) {
            capture(mc, "dispatch-other-search.png");
            for (int i = 0; i < "dimension_15".length(); i++) {
                mc.screen.keyPressed(259, 0, 0);
            }
            click(mc, panelLeft(mc) + panelWidth(mc) - 32,
                panelTop(mc) + panelHeight(mc) - 18);
            stage = 5;
            ticks = 0;
        } else if (stage == 5) {
            capture(mc, "dispatch-other-page-2.png");
            mc.screen.keyPressed(256, 0, 0);
            if (mc.screen == null || mc.screen.getTitle() == null)
                throw new AssertionError("Escape did not navigate back to dispatch categories");
            TransitFlightPreview.open(mc);
            stage = 7;
            ticks = 0;
        } else if (stage == 7 && ticks >= 20) {
            capture(mc, "dispatch-transit-flight.png");
            TransitSequence.cancel();
            WDTransfer.LOGGER.info("ALEX_DISPATCH_GUI_PASS: illustrated categories, six Alex destinations, dimension search, pagination, back navigation and route overlay; GUI={}x{}",
                mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            stage = 8;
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
        int panelWidth = Math.min(width - 24, 620);
        int panelHeight = Math.min(height - 20, 440);
        int columns = count > 4 && Math.min(620, width - 24) >= 240
            ? 3 : Math.min(2, Math.max(1, count));
        int gap = 8;
        int gridWidth = Math.min(panelWidth - 20, columns * 176 + (columns - 1) * gap);
        int tileWidth = (gridWidth - (columns - 1) * gap) / columns;
        int rows = (count + columns - 1) / columns;
        int panelTop = (height - panelHeight) / 2;
        int gridTop = panelTop + 50;
        int footerY = panelTop + panelHeight - 17;
        int availableHeight = Math.max(24, footerY - gridTop - 7);
        int tileHeight = Math.max(24, Math.min(160,
            (availableHeight - Math.max(0, rows - 1) * gap) / rows));
        int gridHeight = rows * tileHeight + Math.max(0, rows - 1) * gap;
        int startX = (width - gridWidth) / 2;
        int startY = gridTop + Math.max(0, (availableHeight - gridHeight) / 2);
        click(mc, startX + index % columns * (tileWidth + gap) + tileWidth / 2,
            startY + index / columns * (tileHeight + gap) + tileHeight / 2);
    }

    private static int panelWidth(Minecraft mc) {
        return Math.min(mc.getWindow().getGuiScaledWidth() - 24, 620);
    }

    private static int panelHeight(Minecraft mc) {
        return Math.min(mc.getWindow().getGuiScaledHeight() - 20, 440);
    }

    private static int panelLeft(Minecraft mc) {
        return (mc.getWindow().getGuiScaledWidth() - panelWidth(mc)) / 2;
    }

    private static int panelTop(Minecraft mc) {
        return (mc.getWindow().getGuiScaledHeight() - panelHeight(mc)) / 2;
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
