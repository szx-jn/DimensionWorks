package dev.szx.dimensionworks.transfer.dispatch;

import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Illustrated destination picker, styled as a brass-framed dispatch console. */
public final class DispatchScreen extends Screen {
    private static final int MAX_PANEL_WIDTH = 620;
    private static final int MAX_PANEL_HEIGHT = 440;
    private static final int CARD_GAP = 8;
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
        cards = category == null ? categoryCards() : destinationCards();
    }

    private List<Card> categoryCards() {
        List<Card> result = new ArrayList<>();
        addDimensionCategory(result, "overworld", "minecraft:overworld", OVERWORLD);
        addDimensionCategory(result, "nether", "minecraft:the_nether", NETHER);
        addDimensionCategory(result, "end", "minecraft:the_end", END);
        addDimensionCategory(result, "twilight", "twilightforest:twilight_forest", TWILIGHT);
        long alexCount = dimensions.stream().filter(ALEX_ROUTES::contains).count();
        if (alexCount > 0) {
            result.add(new Card("alex", Component.translatable("dispatch.dimensionworks_transfer.category.alex"),
                Component.translatable("dispatch.dimensionworks_transfer.alex_count", (int) alexCount),
                Component.translatable("dispatch.dimensionworks_transfer.category.alex_hint"),
                ALEX, null, 0x38BDF8, null));
        }
        result.add(new Card("final_destination",
            Component.translatable("dispatch.dimensionworks_transfer.final_destination"),
            Component.translatable("dispatch.dimensionworks_transfer.final_destination_subtitle"),
            Component.translatable("dispatch.dimensionworks_transfer.final_destination_hint"),
            texture("final_destination_0"), null, 0xB38BFF, null));
        return List.copyOf(result);
    }

    private void addDimensionCategory(List<Card> result, String key, String route, ResourceLocation image) {
        ResourceLocation id = ResourceLocation.tryParse(route);
        if (id != null && dimensions.contains(id)) {
            result.add(new Card(key, dimensionName(id), dimensionSubtitle(id),
                landingHint(id), image, id, accent(id), null));
        }
    }

    private List<Card> destinationCards() {
        List<ResourceLocation> routes = switch (category) {
            case "alex" -> dimensions.stream().filter(ALEX_ROUTES::contains).toList();
            default -> List.of();
        };
        List<Card> result = new ArrayList<>();
        for (ResourceLocation route : routes) {
            result.add(new Card(route.toString(), dimensionName(route), dimensionSubtitle(route),
                landingHint(route), texture(route.getPath()), route, accent(route), null));
        }
        return List.copyOf(result);
    }

    private Component dimensionSubtitle(ResourceLocation dimension) {
        if (dimension.getNamespace().equals("alex_caves_dimensions")
            || dimension.getNamespace().equals("twilightforest")) {
            return Component.literal(dimension.getPath().replace('_', ' '));
        }
        return Component.literal(dimension.toString());
    }

    private Component dimensionName(ResourceLocation dimension) {
        String translation = "dimension.dimensionworks_transfer."
            + dimension.getNamespace() + "." + dimension.getPath();
        if (net.minecraft.client.resources.language.I18n.exists(translation)) {
            return Component.translatable(translation);
        }
        String readable = dimension.getPath().replace('_', ' ');
        return Component.literal(readable);
    }

    private Component landingHint(ResourceLocation dimension) {
        return switch (dimension.toString()) {
            case "minecraft:overworld" -> Component.translatable("dispatch.dimensionworks_transfer.landing_overworld");
            case "minecraft:the_nether" -> Component.translatable("dispatch.dimensionworks_transfer.landing_nether");
            case "minecraft:the_end" -> Component.translatable("dispatch.dimensionworks_transfer.landing_end");
            case "twilightforest:twilight_forest" ->
                Component.translatable("dispatch.dimensionworks_transfer.landing_twilight");
            default -> Component.translatable("dispatch.dimensionworks_transfer.landing_safe");
        };
    }

    private static int accent(ResourceLocation dimension) {
        return switch (dimension.toString()) {
            case "minecraft:overworld" -> 0x58D7B0;
            case "minecraft:the_nether" -> 0xFF7048;
            case "minecraft:the_end" -> 0xB18AFF;
            case "dw:transfer" -> 0x59C9FF;
            case "twilightforest:twilight_forest" -> 0xA5D653;
            case "alex_caves_dimensions:magnetic_caves" -> 0x4BB8FF;
            case "alex_caves_dimensions:primordial_caves" -> 0xFFC857;
            case "alex_caves_dimensions:toxic_caves" -> 0x91D84E;
            case "alex_caves_dimensions:abyssal_chasm" -> 0x9C7BFF;
            case "alex_caves_dimensions:forlorn_hollows" -> 0x54D6C5;
            case "alex_caves_dimensions:candy_cavity" -> 0xFF6FB5;
            default -> hsv(Math.floorMod(dimension.toString().hashCode(), 360), 0.72F, 1.0F);
        };
    }

    private static int hsv(int hue, float saturation, float value) {
        float chroma = value * saturation;
        float x = chroma * (1 - Math.abs((hue / 60.0F) % 2 - 1));
        float m = value - chroma;
        float red;
        float green;
        float blue;
        if (hue < 60) { red = chroma; green = x; blue = 0; }
        else if (hue < 120) { red = x; green = chroma; blue = 0; }
        else if (hue < 180) { red = 0; green = chroma; blue = x; }
        else if (hue < 240) { red = 0; green = x; blue = chroma; }
        else if (hue < 300) { red = x; green = 0; blue = chroma; }
        else { red = chroma; green = 0; blue = x; }
        return (Math.round((red + m) * 255) << 16)
            | (Math.round((green + m) * 255) << 8)
            | Math.round((blue + m) * 255);
    }

    private int panelWidth() {
        return Math.min(MAX_PANEL_WIDTH, Math.max(1, width - 24));
    }

    private int panelHeight() {
        return Math.min(MAX_PANEL_HEIGHT, Math.max(1, height - 20));
    }

    private int panelLeft() {
        return (width - panelWidth()) / 2;
    }

    private int panelTop() {
        return (height - panelHeight()) / 2;
    }

    private int columns() {
        if (cards.size() > 4 && panelWidth() >= 240) return 3;
        return Math.min(2, Math.max(1, cards.size()));
    }

    private int gridTop() {
        return panelTop() + 50;
    }

    private int footerY() {
        return panelTop() + panelHeight() - 17;
    }

    private int columnsWidth() {
        return columns() * 176 + (columns() - 1) * CARD_GAP;
    }

    private int gridWidth() {
        return Math.min(panelWidth() - 20, columnsWidth());
    }

    private int tileWidth() {
        int cols = columns();
        return (gridWidth() - (cols - 1) * CARD_GAP) / cols;
    }

    private int rows() {
        return (cards.size() + columns() - 1) / columns();
    }

    private int tileHeight() {
        if (cards.isEmpty()) return 72;
        int availableHeight = Math.max(24, footerY() - gridTop() - 7);
        int rowCount = rows();
        return Math.max(24, Math.min(160,
            (availableHeight - Math.max(0, rowCount - 1) * CARD_GAP) / rowCount));
    }

    private int gridHeight() {
        return rows() * tileHeight() + Math.max(0, rows() - 1) * CARD_GAP;
    }

    private int gridLeft() {
        return (width - gridWidth()) / 2;
    }

    private int gridStartY() {
        int availableHeight = Math.max(0, footerY() - gridTop() - 7);
        return gridTop() + Math.max(0, (availableHeight - gridHeight()) / 2);
    }

    private int cardX(int index) {
        return gridLeft() + index % columns() * (tileWidth() + CARD_GAP);
    }

    private int cardY(int index) {
        return gridStartY() + index / columns() * (tileHeight() + CARD_GAP);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0x59090B10);
        int panelLeft = panelLeft();
        int panelTop = panelTop();
        int panelWidth = panelWidth();
        int panelHeight = panelHeight();
        int panelRight = panelLeft + panelWidth;
        int panelBottom = panelTop + panelHeight;

        graphics.fill(panelLeft - 2, panelTop - 2, panelRight + 2, panelBottom + 2, 0xE60A0E14);
        graphics.fill(panelLeft - 1, panelTop - 1, panelRight + 1, panelBottom + 1, 0xFFC89B54);
        graphics.fill(panelLeft, panelTop, panelRight, panelBottom, 0xD910131A);
        graphics.fill(panelLeft + 2, panelTop + 2, panelRight - 2, panelBottom - 2, 0xFF262C3A);
        graphics.fill(panelLeft + 3, panelTop + 3, panelRight - 3, panelBottom - 3, 0xD910131A);
        graphics.fill(panelLeft + 4, panelTop + 4, panelRight - 4, panelTop + 5, 0x28FFFFFF);
        drawRivet(graphics, panelLeft + 4, panelTop + 4);
        drawRivet(graphics, panelRight - 8, panelTop + 4);
        drawRivet(graphics, panelLeft + 4, panelBottom - 8);
        drawRivet(graphics, panelRight - 8, panelBottom - 8);

        int accent = hoveredCard(mouseX, mouseY) == null ? 0xC89B54 : hoveredCard(mouseX, mouseY).accent;
        graphics.fill(panelLeft + 12, panelTop + 7, panelLeft + 15, panelTop + 28, 0xFF000000 | accent);
        if (category != null) {
            graphics.drawString(font, Component.translatable("dispatch.dimensionworks_transfer.back"),
                panelLeft + 22, panelTop + 8, 0xFFE6BE7A);
        }
        Component heading = heading();
        int headingX = category == null ? panelLeft + 22 : panelLeft + 82;
        graphics.drawString(font, ellipsize(heading, panelWidth - (headingX - panelLeft) - 60),
            headingX, panelTop + 7, 0xFFF8FAFC);
        graphics.drawString(font, Component.translatable("dispatch.dimensionworks_transfer.console_subtitle"),
            panelLeft + 22, panelTop + 20, 0xFF94A3B8);
        drawCloseButton(graphics, panelRight - 27, panelTop + 7, mouseX, mouseY);
        graphics.fill(panelLeft + 10, panelTop + 34, panelRight - 10, panelTop + 35, 0xFFC89B54);
        graphics.fill(panelLeft + 10, panelTop + 36, panelRight - 10, panelTop + 37, 0xFF262C3A);

        Component current = currentDimensionLabel();
        graphics.drawString(font, ellipsize(current, panelWidth - 32),
            panelLeft + 14, panelTop + 40, 0xFFCBD5E1);

        drawCards(graphics, mouseX, mouseY);
        drawFooter(graphics, mouseX, mouseY);
    }

    private Component heading() {
        if (category == null) return title;
        if ("alex".equals(category)) {
            return Component.translatable("dispatch.dimensionworks_transfer.category.alex");
        }
        return title;
    }

    private Component currentDimensionLabel() {
        if (Minecraft.getInstance().level == null) {
            return Component.translatable("dispatch.dimensionworks_transfer.current_unknown");
        }
        ResourceLocation id = Minecraft.getInstance().level.dimension().location();
        return Component.translatable("dispatch.dimensionworks_transfer.current_dimension",
            dimensionName(id), id.toString());
    }

    private void drawCards(GuiGraphics graphics, int mouseX, int mouseY) {
        if (cards.isEmpty()) {
            graphics.drawCenteredString(font,
                Component.translatable("dispatch.dimensionworks_transfer.no_results"),
                width / 2, gridTop() + 16, 0xFF94A3B8);
            return;
        }
        for (int index = 0; index < cards.size(); index++) {
            Card card = cards.get(index);
            int x = cardX(index);
            int y = cardY(index);
            int w = tileWidth();
            int h = tileHeight();
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
            int lift = hover ? 2 : 0;
            y -= lift;
            int border = hover ? 0xFF000000 | card.accent : 0xFF394858;
            graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, 0xFF080B10);
            graphics.fill(x, y, x + w, y + h, border);
            graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, hover ? 0xFF1E2533 : 0xFF161B24);
            graphics.fill(x + 2, y + 2, x + w - 2, y + 3, 0x1AFFFFFF);

            if (h < 48) {
                ResourceLocation image = cardImage(card);
                int imageWidth = Math.min(Math.max(1, w / 3), Math.max(1, (h - 4) * 108 / 82));
                int imageHeight = imageWidth * 82 / 108;
                int imageX = x + 4;
                int imageY = y + (h - imageHeight) / 2;
                graphics.blit(image, imageX, imageY, imageWidth, imageHeight,
                    0, 0, 108, 82, 108, 82);
                int textX = imageX + imageWidth + 5;
                int textWidth = Math.max(1, x + w - textX - 5);
                graphics.fill(x + 2, y + 5, x + 4, y + h - 5, 0xFF000000 | card.accent);
                graphics.drawString(font, ellipsize(card.title, textWidth), textX,
                    y + (h - 9) / 2, hover ? 0xFFFFFFFF : 0xFFF8FAFC);
                continue;
            }

            int badgeRight = x + w - 6;
            if (card.badge != null) {
                int badgeWidth = Math.max(19, font.width(card.badge) + 10);
                graphics.fill(badgeRight - badgeWidth, y + 5, badgeRight, y + 18, 0xFF2B3038);
                graphics.fill(badgeRight - badgeWidth, y + 5, badgeRight - badgeWidth + 2, y + 18,
                    0xFF000000 | card.accent);
                graphics.drawCenteredString(font, card.badge, badgeRight - badgeWidth / 2, y + 8,
                    0xFFE6BE7A);
            }

            int compact = h < 84 ? 1 : 0;
            int availableImageHeight = Math.max(16, h - (compact == 1 ? 24 : 42));
            int imageWidth = Math.min(w - 12, Math.min(156, availableImageHeight * 108 / 82));
            int imageHeight = imageWidth * 82 / 108;
            int imageX = x + (w - imageWidth) / 2;
            int imageY = y + 5;
            ResourceLocation image = cardImage(card);
            graphics.fill(imageX - 2, imageY - 2, imageX + imageWidth + 2, imageY + imageHeight + 2,
                0xFF0A0E14);
            graphics.blit(image, imageX, imageY, imageWidth, imageHeight,
                0, 0, 108, 82, 108, 82);
            for (int strip = 0; strip < 5; strip++) {
                int stripY = imageY + imageHeight - 5 + strip;
                graphics.fill(imageX, stripY, imageX + imageWidth, stripY + 1,
                    (strip * 0x18) << 24 | 0x000000);
            }
            if (card.badge != null) {
                int badgeWidth = Math.max(19, font.width(card.badge) + 10);
                graphics.fill(badgeRight - badgeWidth, imageY + 3, badgeRight, imageY + 16, 0xEE151B24);
                graphics.drawCenteredString(font, card.badge, badgeRight - badgeWidth / 2,
                    imageY + 6, 0xFFF8FAFC);
            }

            int textY = imageY + imageHeight + 5;
            int stripeHeight = compact == 1 ? 10 : Math.min(27, h - (textY - y) - 5);
            graphics.fill(x + 7, textY, x + 10, textY + Math.max(1, stripeHeight), 0xFF000000 | card.accent);
            int textX = x + 14;
            int maxTextWidth = w - 24;
            graphics.drawString(font, ellipsize(card.title, maxTextWidth), textX, textY,
                hover ? 0xFFFFFFFF : 0xFFF8FAFC);
            if (compact == 0 && textY + 22 < y + h) {
                graphics.drawString(font, ellipsize(card.subtitle, maxTextWidth), textX, textY + 10,
                    0xFF94A3B8);
            }
            if (compact == 0 && textY + 32 < y + h) {
                graphics.drawString(font, ellipsize(card.hint, maxTextWidth), textX, textY + 20,
                    0xFF000000 | card.accent);
            }
        }
    }

    private ResourceLocation cardImage(Card card) {
        if (!"final_destination".equals(card.key)) return card.image;
        long frame = net.minecraft.Util.getMillis() / 180 % 6;
        return texture("final_destination_" + frame);
    }

    private Card hoveredCard(int mouseX, int mouseY) {
        for (int index = 0; index < cards.size(); index++) {
            int x = cardX(index);
            int y = cardY(index);
            if (mouseX >= x && mouseX < x + tileWidth()
                && mouseY >= y - 2 && mouseY < y + tileHeight()) return cards.get(index);
        }
        return null;
    }

    private void drawFooter(GuiGraphics graphics, int mouseX, int mouseY) {
        int left = panelLeft();
        int top = panelTop();
        int panelWidth = panelWidth();
        int y = footerY();
        graphics.fill(left + 10, y - 7, left + panelWidth - 10, y - 6, 0xFF394858);
        Card preview = hoveredCard(mouseX, mouseY);
        int accent = preview == null ? 0xC89B54 : preview.accent;
        graphics.fill(left + 14, y, left + 20, y + 6, 0xFF000000 | accent);
        Component hint = preview == null
            ? Component.translatable(category == null
                ? "dispatch.dimensionworks_transfer.select_hint"
                : "dispatch.dimensionworks_transfer.open_hint")
            : preview.hint;
        graphics.drawString(font, ellipsize(hint, panelWidth - 180), left + 26, y - 1, 0xFFCBD5E1);

    }

    private void drawCloseButton(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18;
        graphics.fill(x, y, x + 18, y + 18, hover ? 0xFF493638 : 0xFF222A34);
        graphics.fill(x, y, x + 18, y + 1, hover ? 0xFFEF8A83 : 0xFF576575);
        graphics.drawCenteredString(font, "×", x + 9, y + 4, hover ? 0xFFFFC5BE : 0xFFD7DEE6);
    }

    private void drawRivet(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + 4, y + 4, 0xFF694E2B);
        graphics.fill(x + 1, y + 1, x + 3, y + 3, 0xFFE6BE7A);
        graphics.fill(x + 1, y + 1, x + 2, y + 2, 0xFFFFF1C6);
    }

    private Component ellipsize(Component value, int maxWidth) {
        String text = value.getString();
        if (font.width(text) <= maxWidth) return value;
        while (!text.isEmpty() && font.width(text + "…") > maxWidth) {
            text = text.substring(0, text.length() - 1);
        }
        return Component.literal(text + "…");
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
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return super.mouseClicked(mouseX, mouseY, button);
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        int panelLeft = panelLeft();
        int panelTop = panelTop();
        int panelRight = panelLeft + panelWidth();
        if (mouseX >= panelRight - 27 && mouseX < panelRight - 9
            && mouseY >= panelTop + 7 && mouseY < panelTop + 25) {
            onClose();
            return true;
        }
        if (category != null && mouseX >= panelLeft + 10 && mouseX < panelLeft + 76
            && mouseY >= panelTop + 5 && mouseY < panelTop + 31) {
            category = null;
            rebuildWidgets();
            return true;
        }
        for (int index = 0; index < cards.size(); index++) {
            int x = cardX(index);
            int y = cardY(index);
            if (mouseX < x || mouseX >= x + tileWidth() || mouseY < y || mouseY >= y + tileHeight()) {
                continue;
            }
            Card card = cards.get(index);
            if ("final_destination".equals(card.key)) return true;
            if (card.route != null) {
                TransferNetwork.sendChoice(terminal, card.route.toString());
            } else {
                category = card.key;
                rebuildWidgets();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == 256) {
            if (category != null) {
                category = null;
                rebuildWidgets();
                return true;
            }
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

    private record Card(String key, Component title, Component subtitle, Component hint,
                        ResourceLocation image, ResourceLocation route, int accent, String badge) {}
}
