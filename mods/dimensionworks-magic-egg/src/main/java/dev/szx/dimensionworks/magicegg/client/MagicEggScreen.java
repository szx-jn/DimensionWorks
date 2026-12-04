package dev.szx.dimensionworks.magicegg.client;

import dev.szx.dimensionworks.magicegg.MagicEggNetwork;
import dev.szx.dimensionworks.magicegg.SelectionSession;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 魔法皮蛋效果配置界面及本地转场、注入动画。 */
public final class MagicEggScreen extends Screen {
    private static final int ROW_HEIGHT = 32;
    private static final int TEXT = 0xFF1D1B20;
    private static final int MUTED = 0xFF625B71;
    private static final int RARITY_COLOR = 0xFF6750A4;
    private static final int SURFACE = 0xFFFDF7FF;
    private static final int SURFACE_CONTAINER = 0xFFF2ECF6;
    private static final int OUTLINE = 0xFFCAC4D0;
    private static final int PAGE_TRANSITION_TICKS = 4;

    private enum Page { REUSE, LIST, LEVEL }
    private enum Animation { NONE, OPENING, COLLAPSING, EXPANDING, WAITING, INJECTION, BURST }

    private final UUID token;
    private final List<Entry> catalogue;
    private final Map<String, Entry> entriesById = new HashMap<>();
    private final List<SelectionSession.Choice> previous;
    private final Map<String, Integer> selected = new HashMap<>();
    private final List<Button> effectButtons = new ArrayList<>();
    private final List<FlatButton> filters = new ArrayList<>();
    private final ItemStack eggStack;
    private Page page;
    private Page pendingPage;
    private Animation animation = Animation.OPENING;
    private int animationTicks;
    private boolean released;
    private boolean disposed;
    private final InjectionSequence injection = new InjectionSequence();
    private boolean selectedOnly;
    private String query = "";
    private int category;
    private int scrollRow;
    private int left, top, panelWidth, panelHeight, listTop, listBottom, visibleRows, columns;
    private List<Entry> filtered = List.of();
    private Entry editingEntry;
    private EditBox search;
    private EditBox levelInput;
    private FlatButton selectedFilter;
    private FlatButton levelSaveButton;
    private List<SelectionSession.Choice> confirmed = List.of();

    private record Entry(String id, MobEffect effect) {
        Component name() { return Component.translatable(effect.getDescriptionId()); }
        int category() {
            return effect.getCategory() == MobEffectCategory.BENEFICIAL ? 1
                    : effect.getCategory() == MobEffectCategory.NEUTRAL ? 2 : 3;
        }
        int color() { return category() == 1 ? 0xFF26734D : category() == 2 ? 0xFF806016 : 0xFFB3261E; }
    }

    public static void open(UUID token, List<String> catalogue, boolean hasPrevious,
                            List<SelectionSession.Choice> previous) {
        Minecraft.getInstance().setScreen(new MagicEggScreen(token, catalogue, hasPrevious, previous));
    }

    public static void prepared(UUID token, List<SelectionSession.Choice> choices) {
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().screen instanceof MagicEggScreen screen
                    && !screen.disposed && screen.token.equals(token)
                    && screen.animation == Animation.WAITING) {
                screen.beginInjection(choices);
            }
        });
    }

    private MagicEggScreen(UUID token, List<String> catalogue, boolean hasPrevious,
                           List<SelectionSession.Choice> previous) {
        super(text("title"));
        this.token = token;
        this.catalogue = catalogue.stream().map(id -> new Entry(id,
                BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.parse(id)).orElseThrow()))
                .sorted(Comparator.comparing(entry -> entry.name().getString())).toList();
        this.catalogue.forEach(entry -> entriesById.put(entry.id(), entry));
        this.previous = previous.stream().filter(choice -> entriesById.containsKey(choice.id())
                && SelectionSession.validLevel(choice.level())).toList();
        this.page = hasPrevious ? Page.REUSE : Page.LIST;
        this.eggStack = new ItemStack(BuiltInRegistries.ITEM
                .getOptional(ResourceLocation.parse("kubejs:magic_century_egg")).orElse(Items.EGG));
    }

    private static Component text(String key, Object... arguments) {
        return Component.translatable("gui.dimensionworks_magic_egg." + key, arguments);
    }

    @Override
    protected void init() {
        panelWidth = Math.min(620, width - 16);
        panelHeight = Math.min(430, height - 16);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        listTop = top + 88;
        listBottom = top + panelHeight - 62;
        columns = panelWidth >= 460 ? 2 : 1;
        visibleRows = Math.max(1, (listBottom - listTop) / ROW_HEIGHT);
        effectButtons.clear();
        filters.clear();
        selectedFilter = null;
        levelSaveButton = null;

        if (animation == Animation.INJECTION || animation == Animation.BURST) return;
        if (animation == Animation.WAITING) {
            int buttonWidth = Math.min(132, panelWidth - 40);
            addRenderableWidget(new FlatButton(width / 2 - buttonWidth / 2, top + panelHeight - 34,
                    buttonWidth, 24, text("cancel"), 0xFFE9E3EF, button -> onClose()));
            return;
        }

        if (page == Page.REUSE) {
            int buttonWidth = Math.min(194, (panelWidth - 36) / 2);
            int y = top + panelHeight - 34;
            addRenderableWidget(new FlatButton(left + 14, y, buttonWidth, 22,
                    text("reuse_no"), 0xFFE9E3EF, button -> {
                        selected.clear();
                        switchPage(Page.LIST);
                    }));
            addRenderableWidget(new FlatButton(left + panelWidth - 14 - buttonWidth, y, buttonWidth, 22,
                    text("reuse_yes"), 0xFF6750A4, button -> {
                        selected.clear();
                        previous.forEach(choice -> selected.put(choice.id(), choice.level()));
                        switchPage(Page.LIST);
                    }));
            return;
        }

        if (page == Page.LEVEL) {
            int available = panelWidth - 28;
            int buttonY = top + panelHeight - 32;
            int gap = 5;
            int backWidth = Math.min(68, available / 4);
            int saveWidth = Math.min(112, available / 3);
            boolean hasSelected = selected.containsKey(editingEntry.id());
            int removeWidth = hasSelected ? available - backWidth - saveWidth - gap * 2 : 0;
            addRenderableWidget(new FlatButton(left + 14, buttonY, backWidth, 24,
                    text("level_back"), 0xFFE9E3EF, button -> switchPage(Page.LIST)));
            if (hasSelected) {
                addRenderableWidget(new FlatButton(left + 14 + backWidth + gap, buttonY, removeWidth, 24,
                        text("level_remove"), 0xFFF5DEDF, button -> {
                            selected.remove(editingEntry.id());
                            switchPage(Page.LIST);
                        }));
            }
            levelSaveButton = addRenderableWidget(new FlatButton(left + panelWidth - 14 - saveWidth,
                    buttonY, saveWidth, 24, text("level_save"), 0xFF6750A4, button -> saveLevel()));
            levelInput = new EditBox(font, left + 28, top + 90, panelWidth - 56, 28, text("level_input"));
            levelInput.setBordered(false);
            levelInput.setTextColor(TEXT);
            levelInput.setMaxLength(3);
            levelInput.setFilter(value -> value.matches("[0-9]{0,3}"));
            levelInput.setValue(Integer.toString(selected.getOrDefault(editingEntry.id(), 5)));
            levelInput.setResponder(value -> levelSaveButton.active = parseLevel(value) != null);
            levelInput.setFocused(true);
            addRenderableWidget(levelInput);
            levelSaveButton.active = parseLevel(levelInput.getValue()) != null;
            return;
        }

        int searchWidth = panelWidth - 132;
        search = new EditBox(font, left + 26, top + 41, searchWidth - 20, 18, text("search"));
        search.setBordered(false);
        search.setTextColor(TEXT);
        search.setMaxLength(128);
        search.setHint(text("search"));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scrollRow = 0;
            refreshEffects();
        });
        addRenderableWidget(search);
        selectedFilter = addRenderableWidget(new FlatButton(left + panelWidth - 110, top + 39, 96, 22,
                text("selected_only"), 0xFFE9E3EF, button -> {
                    selectedOnly = !selectedOnly;
                    scrollRow = 0;
                    refreshEffects();
                }));
        String[] categories = {"all", "beneficial", "neutral", "harmful"};
        int tabWidth = (panelWidth - 28 - 18) / 4;
        for (int index = 0; index < categories.length; index++) {
            int filter = index;
            filters.add(addRenderableWidget(new FlatButton(left + 14 + index * (tabWidth + 6), top + 64,
                    tabWidth, 20, text(categories[index]), 0xFFE9E3EF, button -> {
                        category = filter;
                        scrollRow = 0;
                        refreshEffects();
                    })));
        }
        int y = top + panelHeight - 31;
        addRenderableWidget(new FlatButton(left + 14, y, 60, 24, text("clear"), 0xFFE9E3EF, button -> {
            selected.clear();
            refreshEffects();
        }));
        addRenderableWidget(new FlatButton(left + 80, y, 64, 24, text("cancel"), 0xFFE9E3EF, button -> onClose()));
        int confirmWidth = Math.min(220, panelWidth - 170);
        addRenderableWidget(new FlatButton(left + panelWidth - 14 - confirmWidth, y, confirmWidth, 22,
                text("confirm"), 0xFF6750A4, button -> prepareSelection()));
        refreshEffects();
    }

    private void refreshEffects() {
        String focusedId = getFocused() instanceof EffectButton button ? button.entry.id() : null;
        if (focusedId != null) setFocused(null);
        effectButtons.forEach(this::removeWidget);
        effectButtons.clear();
        String needle = query.trim().toLowerCase(Locale.ROOT);
        filtered = catalogue.stream().filter(entry -> (category == 0 || category == entry.category())
                && (!selectedOnly || selected.containsKey(entry.id()))
                && (entry.name().getString().toLowerCase(Locale.ROOT).contains(needle)
                    || entry.id().contains(needle))).toList();
        scrollRow = Math.max(0, Math.min(scrollRow, maxScroll()));
        if (selectedFilter != null) selectedFilter.fill = selectedOnly ? 0xFFE8DEF8 : 0xFFE9E3EF;
        for (int index = 0; index < filters.size(); index++) {
            filters.get(index).fill = category == index ? 0xFFE8DEF8 : 0xFFE9E3EF;
        }
        int cellWidth = (panelWidth - 34 - (columns - 1) * 6) / columns;
        for (int index = 0; index < visibleRows * columns; index++) {
            int entryIndex = scrollRow * columns + index;
            if (entryIndex >= filtered.size()) break;
            Entry entry = filtered.get(entryIndex);
            EffectButton button = new EffectButton(left + 14 + (index % columns) * (cellWidth + 6),
                    listTop + (index / columns) * ROW_HEIGHT, cellWidth, entry);
            effectButtons.add(addRenderableWidget(button));
            if (entry.id().equals(focusedId)) setFocused(button);
        }
    }

    private Integer parseLevel(String value) {
        if (value.isEmpty()) return null;
        int level = Integer.parseInt(value);
        return SelectionSession.validLevel(level) ? level : null;
    }

    private void saveLevel() {
        Integer level = parseLevel(levelInput.getValue());
        if (level == null) return;
        selected.put(editingEntry.id(), level);
        switchPage(Page.LIST);
    }

    private void switchPage(Page target) {
        if (animation != Animation.NONE || target == page) return;
        pendingPage = target;
        animation = Animation.COLLAPSING;
        animationTicks = 0;
    }

    private void prepareSelection() {
        if (animation != Animation.NONE) return;
        confirmed = catalogue.stream().filter(entry -> selected.containsKey(entry.id()))
                .map(entry -> new SelectionSession.Choice(entry.id(), selected.get(entry.id()))).toList();
        animation = Animation.WAITING;
        animationTicks = 0;
        rebuildWidgets();
        MagicEggNetwork.prepare(token, confirmed);
    }

    private void beginInjection(List<SelectionSession.Choice> accepted) {
        if (!injection.start()) return;
        confirmed = List.copyOf(accepted);
        animation = Animation.INJECTION;
        animationTicks = 0;
        rebuildWidgets();
    }

    private float injectionProgress(float partialTick) {
        return injection.progress(partialTick);
    }

    private int maxScroll() {
        return Math.max(0, (filtered.size() + columns - 1) / columns - visibleRows);
    }

    private float easedProgress(float progress) {
        float value = Math.max(0.0f, Math.min(1.0f, progress));
        return value * value * (3.0f - 2.0f * value);
    }

    private float pageScale(float partialTick) {
        float progress = easedProgress((animationTicks + partialTick) / PAGE_TRANSITION_TICKS);
        return switch (animation) {
            case OPENING -> 0.90f + 0.10f * progress;
            case COLLAPSING -> 1.0f - 0.13f * progress;
            case EXPANDING -> 0.87f + 0.13f * progress;
            default -> 1.0f;
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (animation == Animation.OPENING || animation == Animation.COLLAPSING || animation == Animation.EXPANDING) {
            float scale = pageScale(partialTick);
            graphics.pose().pushPose();
            graphics.pose().translate(width / 2.0f, height / 2.0f, 0);
            graphics.pose().scale(scale, scale, 1.0f);
            graphics.pose().translate(-width / 2.0f, -height / 2.0f, 0);
            super.render(graphics, mouseX, mouseY, partialTick);
            graphics.pose().popPose();
            return;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (animation == Animation.INJECTION || animation == Animation.BURST) {
            renderInjection(graphics, partialTick);
            return;
        }

        int shade = animation == Animation.OPENING
                ? (int) (72 + 38 * easedProgress((animationTicks + partialTick) / 7.0f)) : 110;
        graphics.fill(0, 0, width, height, (shade << 24) | 0x001D1730);
        fillRoundedRect(graphics, left, top, panelWidth, panelHeight, 12, SURFACE);
        fillRoundedRect(graphics, left + 14, top + 5, panelWidth - 28, 3, 2, 0xFFB8A8DD);
        if (animation == Animation.WAITING) {
            graphics.drawCenteredString(font, text("title"), width / 2, top + 92, TEXT);
            fillRoundedRect(graphics, width / 2 - 94, top + 119, 188, 32, 8, 0xFFE8DEF8);
            graphics.drawCenteredString(font, text("waiting"), width / 2, top + 131, RARITY_COLOR);
            return;
        }

        if (page == Page.REUSE) {
            graphics.drawString(font, text("reuse_title"), left + 14, top + 14, TEXT, false);
            graphics.drawString(font, fit(text("reuse_question"), panelWidth - 28),
                    left + 14, top + 34, RARITY_COLOR, false);
            graphics.drawString(font, text("reuse_count", previous.size()), left + 14, top + 50, MUTED, false);
            graphics.drawString(font, fit(text("reuse_warning"), panelWidth - 28),
                    left + 14, top + 66, MUTED, false);
            int rows = Math.max(1, (top + panelHeight - 52 - listTop) / 18);
            scrollRow = Math.min(scrollRow, Math.max(0, previous.size() - rows));
            for (int row = 0; row < rows && scrollRow + row < previous.size(); row++) {
                SelectionSession.Choice choice = previous.get(scrollRow + row);
                Entry entry = entriesById.get(choice.id());
                int rowY = listTop + row * 18 - 3;
                fillRoundedRect(graphics, left + 14, rowY, panelWidth - 28, 17, 5, SURFACE_CONTAINER);
                graphics.drawString(font, fit(entry.name(), panelWidth - 88),
                        left + 22, listTop + row * 18, entry.color(), false);
                graphics.drawString(font, text("level_short", choice.level()),
                        left + panelWidth - 64, listTop + row * 18, RARITY_COLOR, false);
            }
            if (previous.isEmpty()) graphics.drawString(font, text("none"), left + 18, listTop, MUTED, false);
            drawScrollbar(graphics, previous.size(), rows, 18, top + panelHeight - 52);
            return;
        }

        if (page == Page.LEVEL) {
            graphics.drawString(font, fit(text("level_title", editingEntry.name()), panelWidth - 28),
                    left + 14, top + 14, TEXT, false);
            graphics.drawString(font, fit(Component.literal(editingEntry.id()), panelWidth - 28),
                    left + 14, top + 34, MUTED, false);
            graphics.drawString(font, text("level_hint"), left + 28, top + 68, RARITY_COLOR, false);
            fillRoundedRect(graphics, left + 24, top + 84, panelWidth - 48, 40, 9, SURFACE_CONTAINER);
            if (levelInput != null && levelInput.isFocused()) {
                graphics.renderOutline(left + 24, top + 84, panelWidth - 48, 40, RARITY_COLOR);
            }
            graphics.drawString(font, text("level_range"), left + 28, top + 136, MUTED, false);
            graphics.drawString(font, fit(text("level_description"), panelWidth - 56),
                    left + 28, top + 154, MUTED, false);
            return;
        }

        graphics.drawString(font, title, left + 14, top + 13, TEXT, false);
        graphics.drawString(font, fit(text("subtitle"), panelWidth - 28),
                left + 14, top + 27, MUTED, false);
        fillRoundedRect(graphics, left + 14, top + 38, panelWidth - 132, 24, 8, SURFACE_CONTAINER);
        if (search != null && search.isFocused()) {
            graphics.renderOutline(left + 14, top + 38, panelWidth - 132, 24, RARITY_COLOR);
        }
        graphics.fill(left + 22, top + 47, left + 29, top + 54, MUTED);
        if (filtered.isEmpty()) graphics.drawCenteredString(font, text("empty"), width / 2, listTop + 10, MUTED);
        drawScrollbar(graphics, (filtered.size() + columns - 1) / columns, visibleRows, ROW_HEIGHT, listBottom);
        graphics.fill(left + 14, listBottom + 5, left + panelWidth - 14, listBottom + 6, 0xFFE8E2EC);
        graphics.drawString(font, text("count", selected.size(), filtered.size()),
                left + 14, top + panelHeight - 54, MUTED, false);
        graphics.drawString(font, fit(text("disclaimer_1"), panelWidth - 28),
                left + 14, top + panelHeight - 40, MUTED, false);
    }

    private void renderInjection(GuiGraphics graphics, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF2F5F1FA);
        float centerX = width / 2.0f;
        float centerY = height / 2.0f - 8.0f;

        if (animation == Animation.INJECTION) {
            float progress = injectionProgress(partialTick);
            int visualCount = Math.min(64, confirmed.size());
            float total = Math.max(1, visualCount);
            for (int index = 0; index < visualCount; index++) {
                SelectionSession.Choice choice = confirmed.get(index);
                Entry entry = entriesById.get(choice.id());
                float delay = total <= 1 ? 0.0f : (index / (total - 1.0f)) * 0.22f;
                float t = easedProgress((progress - delay) / (1.0f - delay));
                if (t <= 0.0f) continue;
                double angle = Math.PI * 2.0 * index / total;
                float radiusX = Math.max(70.0f, Math.min(210.0f, panelWidth * 0.39f));
                float radiusY = Math.max(55.0f, Math.min(150.0f, panelHeight * 0.34f));
                float startX = centerX + (float) Math.cos(angle) * radiusX;
                float startY = centerY + (float) Math.sin(angle) * radiusY;
                float controlX = (startX + centerX) / 2.0f + (float) Math.sin(angle) * 34.0f;
                float controlY = Math.min(startY, centerY) - 46.0f;
                float inverse = 1.0f - t;
                float x = inverse * inverse * startX + 2.0f * inverse * t * controlX + t * t * centerX;
                float y = inverse * inverse * startY + 2.0f * inverse * t * controlY + t * t * centerY;
                float alpha = 1.0f - t;
                float scale = 1.0f - 0.78f * t;
                int color = ((int) (alpha * 255.0f) << 24) | (entry.color() & 0x00FFFFFF);
                graphics.pose().pushPose();
                graphics.pose().translate(x, y, 0);
                graphics.pose().scale(scale, scale, 1.0f);
                graphics.drawCenteredString(font, fit(text("injection_label", entry.name(), choice.level()), 140),
                        0, 0, color);
                graphics.pose().popPose();
            }
            graphics.drawCenteredString(font, text("injecting", confirmed.size()),
                    width / 2, height / 2 + 76, MUTED);
            float eggScale = 1.0f + progress * 0.18f;
            fillRoundedRect(graphics, (int) centerX - 30, (int) centerY - 30, 60, 60, 24, 0xFFE8DEF8);
            renderEgg(graphics, centerX, centerY, eggScale, 0.0f);
            return;
        }

        float progress = injectionProgress(partialTick);
        float flash = Math.max(0.0f, 1.0f - progress);
        graphics.fill(0, 0, width, height, ((int) (flash * 180.0f) << 24) | 0x00FFFFFF);
        renderEgg(graphics, centerX, centerY, 1.18f + progress * 0.20f,
                (float) Math.sin((animationTicks + partialTick) * 2.4f) * 2.0f);
        int particles = 18;
        for (int index = 0; index < particles; index++) {
            double angle = Math.PI * 2.0 * index / particles;
            float distance = 14.0f + progress * 78.0f;
            int x = (int) (centerX + Math.cos(angle) * distance);
            int y = (int) (centerY + Math.sin(angle) * distance);
            int alpha = (int) (flash * 255.0f);
            fillRoundedRect(graphics, x - 2, y - 2, 5, 5, 2, (alpha << 24) | 0x006750A4);
        }
        graphics.drawCenteredString(font, text("burst"), width / 2, height / 2 + 78,
                ((int) (flash * 255.0f) << 24) | 0x006750A4);
    }

    private void renderEgg(GuiGraphics graphics, float centerX, float centerY, float scale, float shake) {
        graphics.pose().pushPose();
        graphics.pose().translate(centerX - 8.0f + shake, centerY - 8.0f, 0);
        graphics.pose().scale(scale, scale, 1.0f);
        graphics.renderItem(eggStack, 0, 0);
        graphics.pose().popPose();
    }

    private String fit(Component label, int maxWidth) {
        String value = label.getString();
        return font.width(value) <= maxWidth ? value
                : font.plainSubstrByWidth(value, maxWidth - font.width("…")) + "…";
    }

    private void drawScrollbar(GuiGraphics graphics, int totalRows, int rows, int rowHeight, int bottom) {
        if (totalRows <= rows) return;
        int trackHeight = Math.min(bottom - listTop, rows * rowHeight);
        int thumbHeight = Math.max(8, trackHeight * rows / totalRows);
        int y = listTop + (trackHeight - thumbHeight) * scrollRow / (totalRows - rows);
        int x = left + panelWidth - 10;
        fillRoundedRect(graphics, x, listTop, 4, trackHeight, 2, 0xFFE8E2EC);
        fillRoundedRect(graphics, x, y, 4, thumbHeight, 2, 0xFF9487AD);
    }

    private void fillRoundedRect(GuiGraphics graphics, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0) return;
        int corner = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (corner == 0) {
            graphics.fill(x, y, x + width, y + height, color);
            return;
        }
        for (int row = 0; row < corner; row++) {
            int inset = corner - (int) Math.sqrt(corner * corner - (corner - row) * (corner - row));
            graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            graphics.fill(x + inset, y + height - row - 1, x + width - inset, y + height - row, color);
        }
        graphics.fill(x, y + corner, x + width, y + height - corner, color);
    }

    private static int blend(int start, int end, float amount) {
        int a = (int) (((start >>> 24) & 255) + (((end >>> 24) & 255) - ((start >>> 24) & 255)) * amount);
        int r = (int) (((start >>> 16) & 255) + (((end >>> 16) & 255) - ((start >>> 16) & 255)) * amount);
        int g = (int) (((start >>> 8) & 255) + (((end >>> 8) & 255) - ((start >>> 8) & 255)) * amount);
        int b = (int) ((start & 255) + ((end & 255) - (start & 255)) * amount);
        return a << 24 | r << 16 | g << 8 | b;
    }

    @Override
    public void tick() {
        super.tick();
        if (disposed) return;
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            // 死亡/断线必须能终止动画，不能经过禁止手动跳过动画的 onClose 守卫。
            super.onClose();
            return;
        }

        switch (animation) {
            case OPENING -> {
                if (++animationTicks >= 7) animation = Animation.NONE;
            }
            case COLLAPSING -> {
                if (++animationTicks >= PAGE_TRANSITION_TICKS) {
                    page = pendingPage;
                    animation = Animation.EXPANDING;
                    animationTicks = 0;
                    rebuildWidgets();
                }
            }
            case EXPANDING -> {
                if (++animationTicks >= PAGE_TRANSITION_TICKS) animation = Animation.NONE;
            }
            case INJECTION, BURST -> {
                if (injection.tick()) {
                    released = true;
                    MagicEggNetwork.release(token);
                    // 完成是系统关闭，不是用户尝试跳过；直接关闭，且下一 tick 不再释放。
                    super.onClose();
                } else {
                    animation = injection.stage() == InjectionSequence.Stage.BURST
                            ? Animation.BURST : Animation.INJECTION;
                    animationTicks = injection.ticks();
                }
            }
            default -> {}
        }
    }

    @Override
    public void onClose() {
        if (animation == Animation.INJECTION || animation == Animation.BURST) return;
        super.onClose();
    }

    @Override
    public void removed() {
        if (disposed) return;
        disposed = true;
        injection.cancel();
        if (!released && minecraft.getConnection() != null) MagicEggNetwork.cancel(token);
        super.removed();
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (animation == Animation.INJECTION || animation == Animation.BURST
                || animation == Animation.COLLAPSING || animation == Animation.EXPANDING) return true;
        if (page == Page.LIST && search != null && !search.isFocused()) {
            int next = switch (key) {
                case 264 -> scrollRow + 1;
                case 265 -> scrollRow - 1;
                case 267 -> scrollRow + visibleRows;
                case 266 -> scrollRow - visibleRows;
                case 268 -> 0;
                case 269 -> maxScroll();
                default -> scrollRow;
            };
            if (next != scrollRow) {
                scrollRow = next;
                refreshEffects();
                return true;
            }
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (animation == Animation.OPENING || animation == Animation.COLLAPSING
                || animation == Animation.EXPANDING || animation == Animation.INJECTION
                || animation == Animation.BURST) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (animation != Animation.NONE) return true;
        int scrollBottom = page == Page.REUSE ? top + panelHeight - 52 : listBottom;
        if (page == Page.REUSE && mouseX >= left && mouseX <= left + panelWidth
                && mouseY >= listTop && mouseY < scrollBottom) {
            int rows = Math.max(1, (scrollBottom - listTop) / 18);
            scrollRow = Math.max(0, Math.min(Math.max(0, previous.size() - rows),
                    scrollRow + (delta > 0 ? -1 : 1)));
            return true;
        }
        if (page == Page.LIST && mouseX >= left && mouseX <= left + panelWidth
                && mouseY >= listTop && mouseY < listBottom) {
            scrollRow = Math.max(0, Math.min(maxScroll(), scrollRow + (delta > 0 ? -1 : 1)));
            refreshEffects();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, delta);
    }

    @Override
    public boolean isPauseScreen() { return false; }

    private class FlatButton extends Button {
        private int fill;
        private float hover;

        FlatButton(int x, int y, int width, int height, Component label, int fill, OnPress onPress) {
            super(x, y, width, height, label, onPress, DEFAULT_NARRATION);
            this.fill = fill;
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            hover += ((isHoveredOrFocused() ? 1.0f : 0.0f) - hover) * 0.32f;
            int buttonFill = active ? fill : 0xFFE8E5EB;
            fillRoundedRect(graphics, getX(), getY(), getWidth(), getHeight(), Math.min(9, getHeight() / 2),
                    blend(buttonFill, 0xFFD6CDE3, hover * 0.34f));
            if (isHoveredOrFocused()) {
                graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), 0xFFB6A9CF);
            }
            graphics.drawCenteredString(font, fit(getMessage(), getWidth() - 6),
                    getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2,
                    active ? labelColor(fill) : MUTED);
        }
    }

    private static int labelColor(int background) {
        int red = background >> 16 & 255;
        int green = background >> 8 & 255;
        int blue = background & 255;
        return red * 299 + green * 587 + blue * 114 > 155_000 ? TEXT : 0xFFFFFFFF;
    }

    private final class EffectButton extends Button {
        private final Entry entry;
        private float hover;

        EffectButton(int x, int y, int width, Entry entry) {
            super(x, y, width, ROW_HEIGHT - 4, entry.name(),
                    button -> {
                        editingEntry = entry;
                        switchPage(Page.LEVEL);
                    }, DEFAULT_NARRATION);
            this.entry = entry;
            setTooltip(Tooltip.create(entry.name().copy().append("\n" + entry.id())
                    .append("\n").append(text(entry.effect().isInstantenous() ? "instant" : "duration"))));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Integer level = selected.get(entry.id());
            hover += ((isHoveredOrFocused() ? 1.0f : 0.0f) - hover) * 0.32f;
            int base = level == null ? SURFACE_CONTAINER : 0xFFE8DEF8;
            fillRoundedRect(graphics, getX(), getY(), getWidth(), getHeight(), 8,
                    blend(base, 0xFFE2DCE8, hover * 0.45f));
            if (isHoveredOrFocused() || level != null) {
                graphics.renderOutline(getX(), getY(), getWidth(), getHeight(),
                        level == null ? OUTLINE : 0xFFB6A9CF);
            }
            fillRoundedRect(graphics, getX() + 7, getY() + 8, 12, 12, 4,
                    level == null ? 0xFFD9D3DE : RARITY_COLOR);
            if (level != null) {
                graphics.drawString(font, "✓", getX() + 9, getY() + 9, 0xFFFFFFFF, false);
            }
            graphics.drawString(font, fit(entry.name(), getWidth() - 32),
                    getX() + 25, getY() + 4, entry.color(), false);
            Component detail = level == null ? text("not_selected")
                    : text("selected_level", level);
            graphics.drawString(font, font.plainSubstrByWidth(detail.getString(), getWidth() - 30),
                    getX() + 25, getY() + 16, MUTED, false);
        }
    }
}
