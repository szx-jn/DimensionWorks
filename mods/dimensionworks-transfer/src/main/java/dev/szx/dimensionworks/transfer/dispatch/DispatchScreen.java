package dev.szx.dimensionworks.transfer.dispatch;

import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Illustrated destination categories; all routes remain validated by the server. */
public final class DispatchScreen extends Screen {
    private static final ResourceLocation OVERWORLD = texture("overworld");
    private static final ResourceLocation NETHER = texture("nether");
    private static final ResourceLocation END = texture("end");
    private static final ResourceLocation TWILIGHT = texture("twilight");
    private static final ResourceLocation ALEX = texture("alexscaves");
    private static final List<ResourceLocation> ALEX_ROUTES = List.of(
        dim("magnetic_caves"), dim("primordial_caves"), dim("toxic_caves"),
        dim("abyssal_chasm"), dim("forlorn_hollows"), dim("candy_cavity"));

    private final BlockPos terminal;
    private final List<ResourceLocation> dimensions;
    private static volatile boolean tutorialLocked;
    private boolean closingForCinematic;
    private String category;
    private int page;
    private List<Card> allCards = List.of();
    private List<Card> cards = List.of();

    private DispatchScreen(BlockPos terminal, List<ResourceLocation> dimensions) {
        super(Component.translatable("screen.dimensionworks_transfer.dispatch"));
        this.terminal = terminal;
        this.dimensions = new ArrayList<>(dimensions);
    }

    private static ResourceLocation texture(String name) {
        return ResourceLocation.fromNamespaceAndPath("dimensionworks_transfer",
            "textures/gui/destinations/" + name + ".png");
    }

    private static ResourceLocation dim(String path) {
        return ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", path);
    }

    public static void open(BlockPos terminal, List<ResourceLocation> dimensions) {
        Minecraft.getInstance().setScreen(new DispatchScreen(terminal, dimensions));
    }

    public static void tutorial(boolean locked) {
        tutorialLocked = locked;
    }

    @Override
    protected void init() {
        allCards = category == null ? categoryCards() : destinationCards();
        updatePage();
    }

    private void updatePage() {
        int start = Math.min(page * 6, allCards.size());
        cards = allCards.subList(start, Math.min(start + 6, allCards.size()));
    }

    private int tileHeight() {
        int panelHeight = Math.min(height - 24, 440);
        int columns = cards.size() > 3 && width >= 440 ? 3 : Math.min(2, Math.max(1, cards.size()));
        int rows = (cards.size() + columns - 1) / columns;
        int availableHeight = panelHeight - 67;
        return Math.min(118, Math.max(72, (availableHeight - Math.max(0, rows - 1) * 8) / rows));
    }

    private List<Card> categoryCards() {
        List<Card> result = new ArrayList<>();
        addDimensionCategory(result, "overworld", "minecraft:overworld", OVERWORLD);
        addDimensionCategory(result, "nether", "minecraft:the_nether", NETHER);
        addDimensionCategory(result, "end", "minecraft:the_end", END);
        addDimensionCategory(result, "twilight", "twilightforest:twilight_forest", TWILIGHT);
        if (dimensions.stream().anyMatch(ALEX_ROUTES::contains)) {
            result.add(new Card("alex", Component.translatable("dispatch.dimensionworks_transfer.category.alex"),
                Component.translatable("dispatch.dimensionworks_transfer.category.alex_hint"), ALEX, null));
        }
        Set<ResourceLocation> known = Set.of(
            ResourceLocation.withDefaultNamespace("overworld"),
            ResourceLocation.withDefaultNamespace("the_nether"),
            ResourceLocation.withDefaultNamespace("the_end"),
            ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest"));
        List<ResourceLocation> other = dimensions.stream()
            .filter(id -> !known.contains(id) && !ALEX_ROUTES.contains(id)).toList();
        if (!other.isEmpty()) {
            result.add(new Card("other", Component.translatable("dispatch.dimensionworks_transfer.category.other"),
                Component.translatable("dispatch.dimensionworks_transfer.category.other_hint"),
                texture("other"), null));
        }
        return List.copyOf(result);
    }

    private void addDimensionCategory(List<Card> result, String key, String route, ResourceLocation image) {
        ResourceLocation id = ResourceLocation.tryParse(route);
        if (id != null && dimensions.contains(id)) {
            result.add(new Card(key, dimensionName(id), Component.translatable(
                "dispatch.dimensionworks_transfer.category.single"), image, id));
        }
    }

    private List<Card> destinationCards() {
        List<ResourceLocation> routes = switch (category) {
            case "alex" -> dimensions.stream().filter(ALEX_ROUTES::contains).toList();
            case "other" -> {
                Set<ResourceLocation> known = Set.of(
                    ResourceLocation.withDefaultNamespace("overworld"),
                    ResourceLocation.withDefaultNamespace("the_nether"),
                    ResourceLocation.withDefaultNamespace("the_end"),
                    ResourceLocation.fromNamespaceAndPath("twilightforest", "twilight_forest"));
                yield dimensions.stream().filter(id -> !known.contains(id) && !ALEX_ROUTES.contains(id)).toList();
            }
            default -> List.of();
        };
        List<Card> result = new ArrayList<>();
        for (ResourceLocation route : routes) {
            String texture = ALEX_ROUTES.contains(route) ? route.getPath() : "other";
            Component subtitle = ALEX_ROUTES.contains(route)
                ? Component.translatable("dispatch.dimensionworks_transfer.category.single")
                : Component.literal(route.toString());
            result.add(new Card(route.toString(), dimensionName(route),
                subtitle, texture(texture), route));
        }
        return List.copyOf(result);
    }

    private Component dimensionName(ResourceLocation dimension) {
        String path = dimension.getPath();
        String translation = "dimension.dimensionworks_transfer." + dimension.getNamespace() + "." + path;
        if (net.minecraft.client.resources.language.I18n.exists(translation)) {
            return Component.translatable(translation);
        }
        String readable = path.replace('_', ' ');
        return Component.literal(readable + "  ·  " + dimension.getNamespace());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xD60A1119);
        int panelWidth = Math.min(width - 24, 480);
        int panelHeight = Math.min(height - 24, 440);
        int left = (width - panelWidth) / 2;
        int top = (height - panelHeight) / 2;
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xF018252C);
        graphics.fill(left, top, left + panelWidth, top + 2, 0xFF72D9D1);
        graphics.fill(left, top + 28, left + panelWidth, top + 29, 0xFF526974);
        Component heading = category == null
            ? title
            : category.equals("alex")
                ? Component.translatable("dispatch.dimensionworks_transfer.category.alex")
                : category.equals("other")
                    ? Component.translatable("dispatch.dimensionworks_transfer.category.other")
                    : Component.translatable("screen.dimensionworks_transfer.dispatch");
        graphics.drawCenteredString(font, heading, width / 2, top + 9, 0xFFF2F5F3);
        int columns = cards.size() > 3 && width >= 440 ? 3 : Math.min(2, Math.max(1, cards.size()));
        int gap = 8;
        int gridWidth = Math.min(panelWidth - 20, columns * 142 + (columns - 1) * gap);
        int tileWidth = (gridWidth - (columns - 1) * gap) / columns;
        int tileHeight = tileHeight();
        int rows = (cards.size() + columns - 1) / columns;
        int gridHeight = rows * tileHeight + Math.max(0, rows - 1) * gap;
        int startX = (width - gridWidth) / 2;
        int startY = top + 39 + Math.max(0, (panelHeight - 48 - gridHeight) / 2);
        for (int index = 0; index < cards.size(); index++) {
            Card card = cards.get(index);
            int x = startX + index % columns * (tileWidth + gap);
            int y = startY + index / columns * (tileHeight + gap);
            boolean hover = mouseX >= x && mouseX < x + tileWidth && mouseY >= y && mouseY < y + tileHeight;
            graphics.fill(x, y, x + tileWidth, y + tileHeight, hover ? 0xFF314650 : 0xFF1B2B33);
            graphics.fill(x, y, x + tileWidth, y + 1, hover ? 0xFFFFD179 : 0xFF5F838C);
            int imageWidth = Math.min(Math.min(108, tileWidth - 10),
                Math.max(1, (tileHeight - 32) * 108 / 82));
            int imageHeight = imageWidth * 82 / 108;
            int imageX = x + (tileWidth - imageWidth) / 2;
            graphics.blit(card.image, imageX, y + 4, 0, 0, imageWidth, imageHeight, 108, 82);
            graphics.drawCenteredString(font, ellipsize(card.title, tileWidth - 10),
                x + tileWidth / 2, y + imageHeight + 7, 0xFFF3E6C9);
            graphics.drawCenteredString(font, ellipsize(card.subtitle, tileWidth - 10),
                x + tileWidth / 2, y + imageHeight + 19, 0xFFB4C7CC);
        }
        int footerY = top + panelHeight - 18;
        if (category != null) graphics.drawString(font, Component.translatable("gui.back"), left + 10, footerY, 0xFFE2C28A);
        int pages = Math.max(1, (allCards.size() + 5) / 6);
        if (pages == 1) {
            graphics.drawCenteredString(font, Component.translatable("dispatch.dimensionworks_transfer.select_hint"),
                width / 2, footerY, 0xFFB4C7CC);
        }
        if (pages > 1) {
            graphics.drawString(font, Component.translatable("dispatch.dimensionworks_transfer.previous"), left + panelWidth - 151,
                footerY, page > 0 ? 0xFFE2C28A : 0xFF64757A);
            graphics.drawCenteredString(font,
                Component.translatable("dispatch.dimensionworks_transfer.page", page + 1, pages),
                left + panelWidth - 76, footerY, 0xFFB4C7CC);
            graphics.drawString(font, Component.translatable("dispatch.dimensionworks_transfer.next"), left + panelWidth - 48,
                footerY, page + 1 < pages ? 0xFFE2C28A : 0xFF64757A);
        }
    }

    private Component ellipsize(Component value, int maxWidth) {
        String text = value.getString();
        if (font.width(text) <= maxWidth) return value;
        while (!text.isEmpty() && font.width(text + "…") > maxWidth) text = text.substring(0, text.length() - 1);
        return Component.literal(text + "…");
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics, mouseX, mouseY, partialTick);
        if (tutorialLocked) {
            graphics.fill(0, 0, width, height, 0xAA000000);
            graphics.drawCenteredString(font,
                Component.translatable("message.dimensionworks_transfer.tutorial_title"),
                width / 2, height / 2, 0xFFFFFFFF);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        int panelWidth = Math.min(width - 24, 480);
        int panelHeight = Math.min(height - 24, 440);
        int top = (height - panelHeight) / 2;
        int left = (width - panelWidth) / 2;
        int pages = Math.max(1, (allCards.size() + 5) / 6);
        if (category != null && mouseX < left + 58 && mouseY >= top + panelHeight - 24) {
            category = null;
            page = 0;
            rebuildWidgets();
            return true;
        }
        if (pages > 1 && mouseY >= top + panelHeight - 24) {
            if (mouseX >= left + panelWidth - 156 && mouseX < left + panelWidth - 110 && page > 0) {
                page--;
                updatePage();
                return true;
            }
            if (mouseX >= left + panelWidth - 54 && mouseX < left + panelWidth - 10 && page + 1 < pages) {
                page++;
                updatePage();
                return true;
            }
        }
        int columns = cards.size() > 3 && width >= 440 ? 3 : Math.min(2, Math.max(1, cards.size()));
        int gap = 8;
        int gridWidth = Math.min(panelWidth - 20, columns * 142 + (columns - 1) * gap);
        int tileWidth = (gridWidth - (columns - 1) * gap) / columns;
        int tileHeight = tileHeight();
        int rows = (cards.size() + columns - 1) / columns;
        int gridHeight = rows * tileHeight + Math.max(0, rows - 1) * gap;
        int startX = (width - gridWidth) / 2;
        int startY = top + 39 + Math.max(0, (panelHeight - 48 - gridHeight) / 2);
        for (int index = 0; index < cards.size(); index++) {
            int x = startX + index % columns * (tileWidth + gap);
            int y = startY + index / columns * (tileHeight + gap);
            if (mouseX < x || mouseX >= x + tileWidth || mouseY < y || mouseY >= y + tileHeight) continue;
            Card card = cards.get(index);
            if (card.route != null) {
                TransferNetwork.sendChoice(terminal, card.route.toString());
            } else {
                category = card.key;
                page = 0;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256 && category != null) {
            category = null;
            page = 0;
            rebuildWidgets();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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

    private record Card(String key, Component title, Component subtitle, ResourceLocation image,
                        ResourceLocation route) {}
}
