package dev.szx.dimensionworks.transfer.dispatch;

import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Server-provided list of every registered destination dimension. */
public final class DispatchScreen extends Screen {
    private static final int PAGE_SIZE = 12;
    private final BlockPos terminal;
    private final List<ResourceLocation> dimensions;
    private int page;
    private static volatile boolean tutorialLocked;
    private boolean closingForCinematic;

    private DispatchScreen(BlockPos terminal, List<ResourceLocation> dimensions) {
        super(Component.translatable("screen.dimensionworks_transfer.dispatch"));
        this.terminal = terminal;
        this.dimensions = new ArrayList<>(dimensions);
    }

    public static void open(BlockPos terminal, List<ResourceLocation> dimensions) {
        Minecraft.getInstance().setScreen(new DispatchScreen(terminal, dimensions));
    }

    public static void tutorial(boolean locked) {
        tutorialLocked = locked;
    }

    @Override
    protected void init() {
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, dimensions.size());
        int gap = 5, cellHeight = 24;
        int columns = width >= 430 ? 3 : width >= 280 ? 2 : 1;
        int gridWidth = Math.min(width - 20, 3 * 132 + 2 * gap);
        int cellWidth = (gridWidth - (columns - 1) * gap) / columns;
        int rows = (end - start + columns - 1) / columns;
        int gridHeight = rows * (cellHeight + gap);
        int startX = (width - gridWidth) / 2;
        int startY = Math.max(35, (height - gridHeight) / 2);
        for (int i = start; i < end; i++) {
            ResourceLocation id = dimensions.get(i);
            int index = i - start;
            int x = startX + (index % columns) * (cellWidth + gap);
            int y = startY + (index / columns) * (cellHeight + gap);
            String displayName = id.getPath().replace('_', ' ');
            addRenderableWidget(Button.builder(Component.literal(displayName),
                button -> TransferNetwork.sendChoice(terminal, id.toString()))
                .bounds(x, y, cellWidth, cellHeight).tooltip(net.minecraft.client.gui.components.Tooltip.create(
                    Component.literal(id.toString()))).build());
        }
        if (page > 0) {
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatable("gui.previous"), button -> { page--; rebuildWidgets(); })
                .bounds(width / 2 - 100, height - 28, 96, 20).build());
        }
        if (end < dimensions.size()) {
            addRenderableWidget(net.minecraft.client.gui.components.Button.builder(
                Component.translatable("gui.next"), button -> { page++; rebuildWidgets(); })
                .bounds(width / 2 + 4, height - 28, 96, 20).build());
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x50070C12);
        graphics.drawCenteredString(font, title, width / 2, 13, 0xFFFFFFFF);
        int pages = Math.max(1, (dimensions.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        graphics.drawCenteredString(font, Component.literal((page + 1) + " / " + pages),
            width / 2, height - 14, 0xFFE1CFA6);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (tutorialLocked) {
            graphics.fill(0, 0, width, height, 0xAA000000);
            graphics.drawCenteredString(font,
                Component.translatable("message.dimensionworks_transfer.tutorial_title"),
                width / 2, height / 2, 0xFFFFFFFF);
        }
    }

    @Override
    public void onClose() {
        if (!closingForCinematic) TransferNetwork.sendClose();
        super.onClose();
    }

    public static void beginCinematicClose() {
        Minecraft client = Minecraft.getInstance();
        if (client.screen instanceof DispatchScreen screen) {
            screen.closingForCinematic = true;
            client.setScreen(null);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
