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
    private static final int TEXT = 0xFFE9EEF5;
    private static final int MUTED = 0xFFA8B4C7;
    private static final int RARITY_COLOR = 0xFFFF55FF;
    private static final int PAGE_TRANSITION_TICKS = 4;
    private static final int INJECTION_TICKS = 24;
    private static final int BURST_TICKS = 6;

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
        int color() { return category() == 1 ? 0xFF75D9AC : category() == 2 ? 0xFFE4C477 : 0xFFFF9298; }
    }

    public static void open(UUID token, List<String> catalogue, boolean hasPrevious,
                            List<SelectionSession.Choice> previous) {
        Minecraft.getInstance().setScreen(new MagicEggScreen(token, catalogue, hasPrevious, previous));
    }

    public static void prepared(UUID token, List<SelectionSession.Choice> choices) {
        Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().screen instanceof MagicEggScreen screen
                    && screen.token.equals(token) && screen.animation == Animation.WAITING) {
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
        listTop = top + 98;
        listBottom = top + panelHeight - 80;
        columns = panelWidth >= 460 ? 2 : 1;
        visibleRows = Math.max(1, (listBottom - listTop) / ROW_HEIGHT);
        effectButtons.clear();
        filters.clear();
        selectedFilter = null;
        levelSaveButton = null;

        if (animation == Animation.INJECTION || animation == Animation.BURST) return;
        if (animation == Animation.WAITING) {
            int buttonWidth = 110;
            addRenderableWidget(new FlatButton(width / 2 - buttonWidth / 2, top + panelHeight - 34,
                    buttonWidth, 22, text("cancel"), 0xFF364052, button -> onClose()));
            return;
        }

        if (page == Page.REUSE) {
            int buttonWidth = Math.min(170, (panelWidth - 44) / 2);
            int y = top + panelHeight - 34;
            addRenderableWidget(new FlatButton(left + 14, y, buttonWidth, 22,
                    text("reuse_no"), 0xFF364052, button -> {
                        selected.clear();
                        switchPage(Page.LIST);
                    }));
            addRenderableWidget(new FlatButton(left + panelWidth - 14 - buttonWidth, y, buttonWidth, 22,
                    text("reuse_yes"), 0xFF275F50, button -> {
                        selected.clear();
                        previous.forEach(choice -> selected.put(choice.id(), choice.level()));
                        switchPage(Page.LIST);
                    }));
            return;
        }

        if (page == Page.LEVEL) {
            addRenderableWidget(new FlatButton(left + 14, top + panelHeight - 34, 90, 22,
                    text("level_back"), 0xFF364052, button -> switchPage(Page.LIST)));
            if (selected.containsKey(editingEntry.id())) {
                addRenderableWidget(new FlatButton(left + 112, top + panelHeight - 34, 90, 22,
                        text("level_remove"), 0xFF63343E, button -> {
                            selected.remove(editingEntry.id());
                            switchPage(Page.LIST);
                        }));
            }
            int saveWidth = 112;
            levelSaveButton = addRenderableWidget(new FlatButton(left + panelWidth - 14 - saveWidth,
                    top + panelHeight - 34, saveWidth, 22, text("level_save"), 0xFF275F50, button -> saveLevel()));
            levelInput = new EditBox(font, left + 28, top + 146, panelWidth - 56, 24, text("level_input"));
            levelInput.setBordered(true);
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
        search = new EditBox(font, left + 18, top + 43, searchWidth - 8, 16, text("search"));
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
        selectedFilter = addRenderableWidget(new FlatButton(left + panelWidth - 110, top + 40, 96, 22,
                text("selected_only"), 0xFF364052, button -> {
                    selectedOnly = !selectedOnly;
                    scrollRow = 0;
                    refreshEffects();
                }));
        String[] categories = {"all", "beneficial", "neutral", "harmful"};
        int tabWidth = (panelWidth - 28 - 18) / 4;
        for (int index = 0; index < categories.length; index++) {
            int filter = index;
            filters.add(addRenderableWidget(new FlatButton(left + 14 + index * (tabWidth + 6), top + 70,
                    tabWidth, 20, text(categories[index]), 0xFF364052, button -> {
                        category = filter;
                        scrollRow = 0;
                        refreshEffects();
                    })));
        }
        int y = top + panelHeight - 30;
        addRenderableWidget(new FlatButton(left + 14, y, 60, 22, text("clear"), 0xFF364052, button -> {
            selected.clear();
            refreshEffects();
        }));
        addRenderableWidget(new FlatButton(left + 80, y, 60, 22, text("cancel"), 0xFF364052, button -> onClose()));
        int confirmWidth = Math.min(190, (panelWidth - 28) / 2);
        addRenderableWidget(new FlatButton(left + panelWidth - 14 - confirmWidth, y, confirmWidth, 22,
                text("confirm"), 0xFF275F50, button -> prepareSelection()));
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
        if (selectedFilter != null) selectedFilter.fill = selectedOnly ? 0xFF275F50 : 0xFF364052;
        for (int index = 0; index < filters.size(); index++) {
            filters.get(index).fill = category == index ? 0xFF325876 : 0xFF364052;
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
        confirmed = List.copyOf(accepted);
        animation = Animation.INJECTION;
        animationTicks = 0;
        rebuildWidgets();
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
                ? (int) (30 + 146 * easedProgress((animationTicks + partialTick) / 7.0f)) : 176;
        graphics.fill(0, 0, width, height, (shade << 24) | 0x00081019);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFA172130);
        graphics.fill(left, top, left + panelWidth, top + 2, RARITY_COLOR);
        if (animation == Animation.WAITING) {
            graphics.drawCenteredString(font, text("title"), width / 2, top + 96, TEXT);
            graphics.drawCenteredString(font, text("waiting"), width / 2, top + 132, RARITY_COLOR);
            return;
        }

        if (page == Page.REUSE) {
            graphics.drawString(font, text("reuse_title"), left + 14, top + 13, TEXT, false);
            graphics.drawString(font, fit(text("reuse_question"), panelWidth - 28),
                    left + 14, top + 36, RARITY_COLOR, false);
            graphics.drawString(font, text("reuse_count", previous.size()), left + 14, top + 58, MUTED, false);
            graphics.drawString(font, text("reuse_warning"), left + 14, top + 76, 0xFFE4C477, false);
            int rows = Math.max(1, (top + panelHeight - 52 - listTop) / 18);
            scrollRow = Math.min(scrollRow, Math.max(0, previous.size() - rows));
            for (int row = 0; row < rows && scrollRow + row < previous.size(); row++) {
                SelectionSession.Choice choice = previous.get(scrollRow + row);
                Entry entry = entriesById.get(choice.id());
                graphics.drawString(font, fit(entry.name(), panelWidth - 88),
                        left + 18, listTop + row * 18, entry.color(), false);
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
                    left + 14, top + 36, MUTED, false);
            graphics.drawString(font, text("level_hint"), left + 28, top + 113, RARITY_COLOR, false);
            graphics.fill(left + 24, top + 140, left + panelWidth - 24, top + 172, 0xFF0E1825);
            graphics.drawString(font, text("level_range"), left + 28, top + 183, MUTED, false);
            graphics.drawString(font, text("level_description"), left + 28, top + 211, MUTED, false);
            return;
        }

        graphics.drawString(font, title, left + 14, top + 13, TEXT, false);
        graphics.drawString(font, fit(text("subtitle"), panelWidth - 28),
                left + 14, top + 27, RARITY_COLOR, false);
        graphics.fill(left + 14, top + 40, left + panelWidth - 118, top + 62, 0xFF0E1825);
        if (filtered.isEmpty()) graphics.drawCenteredString(font, text("empty"), width / 2, listTop + 10, MUTED);
        drawScrollbar(graphics, (filtered.size() + columns - 1) / columns, visibleRows, ROW_HEIGHT, listBottom);
        graphics.drawString(font, text("count", selected.size(), filtered.size()),
                left + 14, top + panelHeight - 72, MUTED, false);
        graphics.drawString(font, text("disclaimer_1"), left + 14, top + panelHeight - 57, 0xFFE4C477, false);
        graphics.drawString(font, text("disclaimer_2"), left + 14, top + panelHeight - 45, 0xFFE4C477, false);
    }

    private void renderInjection(GuiGraphics graphics, float partialTick) {
        graphics.fill(0, 0, width, height, 0xD0081019);
        float centerX = width / 2.0f;
        float centerY = height / 2.0f - 8.0f;

        if (animation == Animation.INJECTION) {
            float progress = Math.max(0.0f, Math.min(1.0f, (animationTicks + partialTick) / INJECTION_TICKS));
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
                    width / 2, height / 2 + 78, RARITY_COLOR);
            float eggScale = 1.0f + progress * 0.45f;
            renderEgg(graphics, centerX, centerY, eggScale, 0.0f);
            return;
        }

        float progress = (animationTicks + partialTick) / BURST_TICKS;
        float flash = Math.max(0.0f, 1.0f - progress);
        graphics.fill(0, 0, width, height, ((int) (flash * 180.0f) << 24) | 0x00FFFFFF);
        renderEgg(graphics, centerX, centerY, 1.55f + progress * 0.35f,
                (float) Math.sin((animationTicks + partialTick) * 2.4f) * 2.0f);
        int particles = 18;
        for (int index = 0; index < particles; index++) {
            double angle = Math.PI * 2.0 * index / particles;
            float distance = 14.0f + progress * 78.0f;
            int x = (int) (centerX + Math.cos(angle) * distance);
            int y = (int) (centerY + Math.sin(angle) * distance);
            int alpha = (int) (flash * 255.0f);
            graphics.fill(x - 2, y - 2, x + 3, y + 3, (alpha << 24) | 0x00FFAAFF);
        }
        graphics.drawCenteredString(font, text("burst"), width / 2, height / 2 + 78,
                (int) (flash * 255.0f) << 24 | 0x00FFFFFF);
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
        graphics.fill(x, listTop, x + 3, listTop + trackHeight, 0xFF29364A);
        graphics.fill(x, y, x + 3, y + thumbHeight, 0xFF91AAC8);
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
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            onClose();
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
            case INJECTION -> {
                if (++animationTicks >= INJECTION_TICKS) {
                    animation = Animation.BURST;
                    animationTicks = 0;
                }
            }
            case BURST -> {
                if (++animationTicks >= BURST_TICKS) {
                    released = true;
                    MagicEggNetwork.release(token);
                    onClose();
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
        if (!released) MagicEggNetwork.cancel(token);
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
            graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(),
                    blend(fill, 0xFF7188A8, hover * 0.28f));
            if (isHoveredOrFocused()) graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), 0xFF91AAC8);
            graphics.drawCenteredString(font, fit(getMessage(), getWidth() - 6),
                    getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, TEXT);
        }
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
            int base = level == null ? 0xFF233044 : 0xFF234638;
            graphics.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(),
                    blend(base, 0xFF7188A8, hover * 0.28f));
            if (isHoveredOrFocused()) graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), 0xFF91AAC8);
            graphics.fill(getX() + 7, getY() + 8, getX() + 19, getY() + 20,
                    level == null ? 0xFF34445B : 0xFF75D9AC);
            if (level != null) {
                graphics.drawString(font, "✓", getX() + 9, getY() + 9, 0xFF10251C, false);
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
