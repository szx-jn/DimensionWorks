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
import net.minecraft.client.gui.components.AbstractWidget;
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
    private static final int TEXT = 0xFFE2DED3;
    private static final int MUTED = 0xFFA6A398;
    private static final int RARITY_COLOR = 0xFFB39A66;
    private static final int SURFACE = 0xFF171A1B;
    private static final int SURFACE_CONTAINER = 0xFF242828;
    private static final int OUTLINE = 0xFF4B504C;
    private static final int ACCENT = 0xFF66877C;
    private static final int ACCENT_SURFACE = 0xFF30413C;
    private static final int BUTTON_SURFACE = 0xFF292E2D;
    private static final int BUTTON_HOVER = 0xFF3B4540;
    private static final long OPEN_TRANSITION_NANOS = 180_000_000L;
    private static final long PAGE_TRANSITION_NANOS = 120_000_000L;

    private enum Page { REUSE, LIST }
    private enum Animation { NONE, OPENING, COLLAPSING, EXPANDING, CLOSING, WAITING, INJECTION, BURST }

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
    private long animationStartedNanos = System.nanoTime();
    private boolean released;
    private boolean disposed;
    private boolean levelDialogOpen;
    private boolean levelDialogClosing;
    private long levelDialogStartedNanos;
    private int dialogLeft, dialogTop, dialogWidth, dialogHeight;
    private List<AbstractWidget> pageWidgets = List.of();
    private final List<AbstractWidget> dialogWidgets = new ArrayList<>();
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
        int color() { return category() == 1 ? 0xFF83A08A : category() == 2 ? 0xFFB9A16C : 0xFFB77D73; }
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
                    buttonWidth, 24, text("cancel"), BUTTON_SURFACE, button -> onClose()));
            return;
        }

        if (page == Page.REUSE) {
            int buttonWidth = Math.min(194, (panelWidth - 36) / 2);
            int y = top + panelHeight - 34;
            addRenderableWidget(new FlatButton(left + 14, y, buttonWidth, 22,
                    text("reuse_no"), BUTTON_SURFACE, button -> {
                        selected.clear();
                        switchPage(Page.LIST);
                    }));
            addRenderableWidget(new FlatButton(left + panelWidth - 14 - buttonWidth, y, buttonWidth, 22,
                    text("reuse_yes"), ACCENT, button -> {
                        selected.clear();
                        previous.forEach(choice -> selected.put(choice.id(), choice.level()));
                        switchPage(Page.LIST);
                    }));
            return;
        }

        int searchWidth = panelWidth - 132;
        search = new EditBox(font, left + 26, top + 41, searchWidth - 20, 18, text("search"));
        search.setBordered(false);
        search.setTextColor(TEXT);
        search.setTextShadow(false);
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
                text("selected_only"), BUTTON_SURFACE, button -> {
                    selectedOnly = !selectedOnly;
                    scrollRow = 0;
                    refreshEffects();
                }));
        String[] categories = {"all", "beneficial", "neutral", "harmful"};
        int tabWidth = (panelWidth - 28 - 18) / 4;
        for (int index = 0; index < categories.length; index++) {
            int filter = index;
            filters.add(addRenderableWidget(new FlatButton(left + 14 + index * (tabWidth + 6), top + 64,
                    tabWidth, 20, text(categories[index]), BUTTON_SURFACE, button -> {
                        category = filter;
                        scrollRow = 0;
                        refreshEffects();
                    })));
        }
        int y = top + panelHeight - 31;
        addRenderableWidget(new FlatButton(left + 14, y, 60, 24, text("clear"), BUTTON_SURFACE, button -> {
            selected.clear();
            refreshEffects();
        }));
        addRenderableWidget(new FlatButton(left + 80, y, 64, 24, text("cancel"), BUTTON_SURFACE, button -> onClose()));
        int confirmWidth = Math.min(220, panelWidth - 170);
        addRenderableWidget(new FlatButton(left + panelWidth - 14 - confirmWidth, y, confirmWidth, 22,
                text("confirm"), ACCENT, button -> prepareSelection()));
        refreshEffects();
        if (search != null) {
            search.setTextShadow(false);
            search.setFocused(true);
            setFocused(search);
            setInitialFocus(search);
        }
        pageWidgets = renderables.stream().filter(AbstractWidget.class::isInstance)
                .map(AbstractWidget.class::cast).toList();
        if (levelDialogOpen) initLevelDialog();
    }

    private void initLevelDialog() {
        dialogWidth = Math.min(370, panelWidth - 32);
        dialogHeight = 202;
        dialogLeft = (width - dialogWidth) / 2;
        dialogTop = (height - dialogHeight) / 2;
        pageWidgets.forEach(widget -> {
            widget.active = false;
            widget.visible = false;
        });

        int available = dialogWidth - 28;
        int buttonY = dialogTop + dialogHeight - 36;
        int gap = 6;
        int backWidth = Math.min(70, available / 4);
        int saveWidth = Math.min(112, available / 3);
        boolean hasSelected = selected.containsKey(editingEntry.id());
        int removeWidth = hasSelected ? available - backWidth - saveWidth - gap * 2 : 0;
        dialogWidgets.clear();
        dialogWidgets.add(addRenderableWidget(new FlatButton(dialogLeft + 14, buttonY, backWidth, 24,
                text("level_back"), BUTTON_SURFACE, button -> closeLevelDialog())));
        if (hasSelected) {
            dialogWidgets.add(addRenderableWidget(new FlatButton(dialogLeft + 14 + backWidth + gap, buttonY, removeWidth, 24,
                    text("level_remove"), 0xFF49332F, button -> {
                        selected.remove(editingEntry.id());
                        closeLevelDialog();
                    })));
        }
        levelSaveButton = addRenderableWidget(new FlatButton(dialogLeft + dialogWidth - 14 - saveWidth,
                buttonY, saveWidth, 24, text("level_save"), ACCENT, button -> saveLevel()));
        dialogWidgets.add(levelSaveButton);
        levelInput = new EditBox(font, dialogLeft + 24, dialogTop + 88, dialogWidth - 48, 30,
                text("level_input"));
        levelInput.setBordered(false);
        levelInput.setTextColor(TEXT);
        levelInput.setTextShadow(false);
        levelInput.setMaxLength(3);
        levelInput.setFilter(value -> value.matches("[0-9]{0,3}"));
        levelInput.setValue(Integer.toString(selected.getOrDefault(editingEntry.id(), 5)));
        levelInput.setResponder(value -> levelSaveButton.active = parseLevel(value) != null);
        dialogWidgets.add(addRenderableWidget(levelInput));
        levelSaveButton.active = parseLevel(levelInput.getValue()) != null;
        levelInput.setFocused(true);
        setFocused(levelInput);
        setInitialFocus(levelInput);
    }

    @Override
    protected void setInitialFocus() {
        if (levelDialogOpen && levelInput != null) {
            setInitialFocus(levelInput);
        } else if (page == Page.LIST && search != null) {
            setInitialFocus(search);
        } else {
            super.setInitialFocus();
        }
    }

    private void closeLevelDialog() {
        if (levelDialogClosing) return;
        levelDialogClosing = true;
        levelDialogStartedNanos = System.nanoTime();
        dialogWidgets.forEach(widget -> widget.active = false);
    }

    private void finishLevelDialog() {
        levelDialogOpen = false;
        levelDialogClosing = false;
        levelInput = null;
        dialogWidgets.clear();
        rebuildWidgets();
    }

    private void openLevelDialog(Entry entry) {
        if (animation != Animation.NONE || levelDialogOpen) return;
        editingEntry = entry;
        levelDialogOpen = true;
        levelDialogClosing = false;
        levelDialogStartedNanos = System.nanoTime();
        rebuildWidgets();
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
        if (selectedFilter != null) selectedFilter.fill = selectedOnly ? ACCENT_SURFACE : BUTTON_SURFACE;
        for (int index = 0; index < filters.size(); index++) {
            filters.get(index).fill = category == index ? ACCENT_SURFACE : BUTTON_SURFACE;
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
        closeLevelDialog();
    }

    private void switchPage(Page target) {
        if (animation != Animation.NONE || target == page) return;
        pendingPage = target;
        animation = Animation.COLLAPSING;
        animationStartedNanos = System.nanoTime();
    }

    private void prepareSelection() {
        if (animation != Animation.NONE || levelDialogOpen) return;
        confirmed = catalogue.stream().filter(entry -> selected.containsKey(entry.id()))
                .map(entry -> new SelectionSession.Choice(entry.id(), selected.get(entry.id()))).toList();
        animation = Animation.WAITING;
        rebuildWidgets();
        MagicEggNetwork.prepare(token, confirmed);
    }

    private void beginInjection(List<SelectionSession.Choice> accepted) {
        if (!injection.start()) return;
        confirmed = List.copyOf(accepted);
        animation = Animation.INJECTION;
        rebuildWidgets();
    }

    private int maxScroll() {
        return Math.max(0, (filtered.size() + columns - 1) / columns - visibleRows);
    }

    private float easedProgress(float progress) {
        float value = Math.max(0.0f, Math.min(1.0f, progress));
        return value * value * (3.0f - 2.0f * value);
    }

    private float animationProgress(long durationNanos) {
        return easedProgress((System.nanoTime() - animationStartedNanos) / (float) durationNanos);
    }

    private float animationRawProgress(long durationNanos) {
        return Math.max(0.0f, Math.min(1.0f,
                (System.nanoTime() - animationStartedNanos) / (float) durationNanos));
    }

    private int transitionShade() {
        return switch (animation) {
            case OPENING -> (int) (160 * (1.0f - animationProgress(OPEN_TRANSITION_NANOS)));
            case COLLAPSING -> (int) (100 * animationProgress(PAGE_TRANSITION_NANOS));
            case EXPANDING -> (int) (100 * (1.0f - animationProgress(PAGE_TRANSITION_NANOS)));
            case CLOSING -> (int) (160 * animationProgress(OPEN_TRANSITION_NANOS));
            default -> 0;
        };
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (levelDialogOpen) {
            graphics.flush();
            renderBlurredBackground(partialTick);
            renderLevelDialog(graphics);
            dialogWidgets.forEach(widget -> widget.render(graphics, mouseX, mouseY, partialTick));
            float progress = easedProgress((System.nanoTime() - levelDialogStartedNanos)
                    / (float) OPEN_TRANSITION_NANOS);
            int shade = (int) ((levelDialogClosing ? progress : 1.0f - progress) * 120.0f);
            if (shade > 0) graphics.fill(dialogLeft, dialogTop, dialogLeft + dialogWidth,
                    dialogTop + dialogHeight, (shade << 24) | 0x00000000);
        }
        int shade = transitionShade();
        if (shade > 0) graphics.fill(0, 0, width, height, (shade << 24) | 0x00000000);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (animation == Animation.INJECTION || animation == Animation.BURST) {
            renderInjection(graphics, partialTick);
            return;
        }

        int shade = levelDialogOpen ? 0xA8000000 : 0xB5000000;
        graphics.fill(0, 0, width, height, shade);
        fillRoundedRect(graphics, left, top, panelWidth, panelHeight, 12, SURFACE);
        fillRoundedRect(graphics, left + 14, top + 5, panelWidth - 28, 2, 1, ACCENT);
        if (animation == Animation.WAITING) {
            drawCentered(graphics, text("title"), width / 2, top + 92, TEXT);
            fillRoundedRect(graphics, width / 2 - 94, top + 119, 188, 32, 8, ACCENT_SURFACE);
            drawCentered(graphics, text("waiting"), width / 2, top + 131, RARITY_COLOR);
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

        graphics.drawString(font, title, left + 14, top + 13, TEXT, false);
        graphics.drawString(font, fit(text("subtitle"), panelWidth - 28),
                left + 14, top + 27, MUTED, false);
        fillRoundedRect(graphics, left + 14, top + 38, panelWidth - 132, 24, 8, SURFACE_CONTAINER);
        if (search != null && search.isFocused()) {
            graphics.renderOutline(left + 14, top + 38, panelWidth - 132, 24, RARITY_COLOR);
        }
        graphics.fill(left + 22, top + 47, left + 29, top + 54, MUTED);
        if (filtered.isEmpty()) drawCentered(graphics, text("empty"), width / 2, listTop + 10, MUTED);
        drawScrollbar(graphics, (filtered.size() + columns - 1) / columns, visibleRows, ROW_HEIGHT, listBottom);
        graphics.fill(left + 14, listBottom + 5, left + panelWidth - 14, listBottom + 6, OUTLINE);
        graphics.drawString(font, text("count", selected.size(), filtered.size()),
                left + 14, top + panelHeight - 54, MUTED, false);
        graphics.drawString(font, fit(text("disclaimer_1"), panelWidth - 28),
                left + 14, top + panelHeight - 40, MUTED, false);
        if (levelDialogOpen) {
            renderDialogBackdropControls(graphics);
            graphics.fill(0, 0, width, height, 0x64000000);
            renderLevelDialog(graphics);
        }
    }

    private void renderDialogBackdropControls(GuiGraphics graphics) {
        if (!query.isEmpty()) graphics.drawString(font,
                font.plainSubstrByWidth(query, panelWidth - 166), left + 34, top + 46, MUTED, false);
        if (selectedFilter != null) drawBackdropButton(graphics, selectedFilter);
        filters.forEach(button -> drawBackdropButton(graphics, button));

        for (EffectButton button : effectButtons.stream().filter(EffectButton.class::isInstance)
                .map(EffectButton.class::cast).toList()) {
            Integer level = selected.get(button.entry.id());
            fillRoundedRect(graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                    8, level == null ? SURFACE_CONTAINER : ACCENT_SURFACE);
            graphics.drawString(font, fit(button.entry.name(), button.getWidth() - 32),
                    button.getX() + 25, button.getY() + 4, blend(button.entry.color(), MUTED, 0.35f), false);
            Component detail = level == null ? text("not_selected") : text("selected_level", level);
            graphics.drawString(font, font.plainSubstrByWidth(detail.getString(), button.getWidth() - 30),
                    button.getX() + 25, button.getY() + 16, MUTED, false);
        }
    }

    private void drawBackdropButton(GuiGraphics graphics, FlatButton button) {
        fillRoundedRect(graphics, button.getX(), button.getY(), button.getWidth(), button.getHeight(),
                Math.min(9, button.getHeight() / 2), button.fill);
        drawCentered(graphics, fit(button.getMessage(), button.getWidth() - 6),
                button.getX() + button.getWidth() / 2, button.getY() + (button.getHeight() - 8) / 2,
                MUTED);
    }

    private void renderLevelDialog(GuiGraphics graphics) {
        fillRoundedRect(graphics, dialogLeft - 5, dialogTop + 5, dialogWidth + 10,
                dialogHeight, 14, 0xFF090B0B);
        fillRoundedRect(graphics, dialogLeft, dialogTop, dialogWidth, dialogHeight, 12, 0xFF1B1F1F);
        fillRoundedRect(graphics, dialogLeft + 14, dialogTop + 7, dialogWidth - 28,
                2, 1, ACCENT);
        graphics.drawString(font, fit(text("level_title", editingEntry.name()), dialogWidth - 28),
                dialogLeft + 14, dialogTop + 17, TEXT, false);
        graphics.drawString(font, fit(Component.literal(editingEntry.id()), dialogWidth - 28),
                dialogLeft + 14, dialogTop + 37, MUTED, false);
        graphics.drawString(font, text("level_hint"), dialogLeft + 24, dialogTop + 68,
                RARITY_COLOR, false);
        fillRoundedRect(graphics, dialogLeft + 19, dialogTop + 82, dialogWidth - 38, 42,
                9, SURFACE_CONTAINER);
        if (levelInput != null && levelInput.isFocused()) {
            graphics.renderOutline(dialogLeft + 19, dialogTop + 82, dialogWidth - 38,
                    42, ACCENT);
        }
        graphics.drawString(font, text("level_range"), dialogLeft + 24, dialogTop + 134,
                MUTED, false);
        graphics.drawString(font, fit(text("level_description"), dialogWidth - 48),
                dialogLeft + 24, dialogTop + 151, MUTED, false);
    }

    private void renderInjection(GuiGraphics graphics, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF20E0F13);
        float centerX = width / 2.0f;
        float centerY = height / 2.0f - 8.0f;

        if (injection.stage() == InjectionSequence.Stage.INJECTION) {
            float progress = injection.progress();
            int visualCount = confirmed.size();
            float total = Math.max(1, visualCount);
            for (int index = 0; index < visualCount; index++) {
                SelectionSession.Choice choice = confirmed.get(index);
                Entry entry = entriesById.get(choice.id());
                float t = easedProgress(InjectionSequence.cardProgress(progress, index, visualCount));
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
                String label = fit(text("injection_label", entry.name(), choice.level()), 120);
                int labelWidth = font.width(label);
                graphics.blit(-labelWidth / 2 - 12, -5, 0, 10, 10,
                        Minecraft.getInstance().getMobEffectTextures().get(
                                BuiltInRegistries.MOB_EFFECT.wrapAsHolder(entry.effect())));
                graphics.drawString(font, label, -labelWidth / 2 + 1, -3, color, false);
                graphics.pose().popPose();
            }
            drawCentered(graphics, text("injecting", confirmed.size()),
                    width / 2, height / 2 + 76, MUTED);
            float pulse = InjectionSequence.absorptionPulse(progress, visualCount);
            float eggScale = 1.08f + pulse * 0.20f;
            fillRoundedRect(graphics, (int) centerX - 30, (int) centerY - 30, 60, 60, 24, 0xFF252A28);
            renderEgg(graphics, centerX, centerY, eggScale, 0.0f);
            return;
        }

        float progress = injection.progress();
        float flash = Math.max(0.0f, 1.0f - progress);
        graphics.fill(0, 0, width, height, ((int) (flash * 96.0f) << 24) | 0x00FFFFFF);
        float jelly = (float) Math.sin(progress * Math.PI);
        renderEgg(graphics, centerX, centerY, 1.10f + jelly * 0.16f,
                (float) Math.sin(System.nanoTime() / 42_000_000.0) * 1.2f);
        int particles = 18;
        for (int index = 0; index < particles; index++) {
            double angle = Math.PI * 2.0 * index / particles;
            float distance = 14.0f + progress * 78.0f;
            int x = (int) (centerX + Math.cos(angle) * distance);
            int y = (int) (centerY + Math.sin(angle) * distance);
            int alpha = (int) (flash * 255.0f);
            fillRoundedRect(graphics, x - 2, y - 2, 5, 5, 2, (alpha << 24) | (ACCENT & 0x00FFFFFF));
        }
        drawCentered(graphics, text("burst"), width / 2, height / 2 + 78,
                ((int) (flash * 230.0f) << 24) | (ACCENT & 0x00FFFFFF));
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
        fillRoundedRect(graphics, x, listTop, 4, trackHeight, 2, OUTLINE);
        fillRoundedRect(graphics, x, y, 4, thumbHeight, 2, ACCENT);
    }

    private void drawCentered(GuiGraphics graphics, Component value, int centerX, int y, int color) {
        var ordered = value.getVisualOrderText();
        graphics.drawString(font, ordered, centerX - font.width(ordered) / 2, y, color, false);
    }

    private void drawCentered(GuiGraphics graphics, String value, int centerX, int y, int color) {
        graphics.drawString(font, value, centerX - font.width(value) / 2, y, color, false);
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
        if (levelDialogOpen && levelDialogClosing
                && animationRawProgress(OPEN_TRANSITION_NANOS) >= 1.0f) {
            finishLevelDialog();
        }
        if (minecraft.player == null || !minecraft.player.isAlive()) {
            // 死亡/断线必须能终止动画，不能经过禁止手动跳过动画的 onClose 守卫。
            super.onClose();
            return;
        }

        switch (animation) {
            case OPENING -> {
                if (animationRawProgress(OPEN_TRANSITION_NANOS) >= 1.0f) animation = Animation.NONE;
            }
            case COLLAPSING -> {
                if (animationRawProgress(PAGE_TRANSITION_NANOS) >= 1.0f) {
                    page = pendingPage;
                    animation = Animation.EXPANDING;
                    animationStartedNanos = System.nanoTime();
                    rebuildWidgets();
                }
            }
            case EXPANDING -> {
                if (animationRawProgress(PAGE_TRANSITION_NANOS) >= 1.0f) animation = Animation.NONE;
            }
            case CLOSING -> {
                if (animationRawProgress(OPEN_TRANSITION_NANOS) >= 1.0f) {
                    super.onClose();
                    return;
                }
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
                }
            }
            default -> {}
        }
    }

    @Override
    public void onClose() {
        if (levelDialogOpen) {
            closeLevelDialog();
            return;
        }
        if (animation == Animation.INJECTION || animation == Animation.BURST) return;
        if (animation == Animation.CLOSING) return;
        animation = Animation.CLOSING;
        animationStartedNanos = System.nanoTime();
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
                || animation == Animation.COLLAPSING || animation == Animation.EXPANDING
                || animation == Animation.CLOSING) return true;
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
        if ((animation == Animation.OPENING && animationRawProgress(OPEN_TRANSITION_NANOS) < 1.0f)
                || animation == Animation.COLLAPSING
                || animation == Animation.EXPANDING || animation == Animation.INJECTION
                || animation == Animation.BURST || animation == Animation.CLOSING) return true;
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double delta) {
        if (levelDialogOpen) return true;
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
            int buttonFill = active ? fill : BUTTON_SURFACE;
            fillRoundedRect(graphics, getX(), getY(), getWidth(), getHeight(), Math.min(9, getHeight() / 2),
                    blend(buttonFill, BUTTON_HOVER, hover * 0.34f));
            if (isHoveredOrFocused()) {
                graphics.renderOutline(getX(), getY(), getWidth(), getHeight(), ACCENT);
            }
            drawCentered(graphics, fit(getMessage(), getWidth() - 6),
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
                    button -> openLevelDialog(entry), DEFAULT_NARRATION);
            this.entry = entry;
            setTooltip(Tooltip.create(entry.name().copy().append("\n" + entry.id())
                    .append("\n").append(text(entry.effect().isInstantenous() ? "instant" : "duration"))));
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Integer level = selected.get(entry.id());
            hover += ((isHoveredOrFocused() ? 1.0f : 0.0f) - hover) * 0.32f;
            int base = level == null ? SURFACE_CONTAINER : ACCENT_SURFACE;
            fillRoundedRect(graphics, getX(), getY(), getWidth(), getHeight(), 8,
                    blend(base, BUTTON_HOVER, hover * 0.45f));
            if (isHoveredOrFocused() || level != null) {
                graphics.renderOutline(getX(), getY(), getWidth(), getHeight(),
                        level == null ? OUTLINE : ACCENT);
            }
            fillRoundedRect(graphics, getX() + 7, getY() + 8, 12, 12, 4,
                    level == null ? 0xFF3A3940 : RARITY_COLOR);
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
