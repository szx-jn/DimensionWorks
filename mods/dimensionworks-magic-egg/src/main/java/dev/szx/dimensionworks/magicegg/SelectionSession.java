package dev.szx.dimensionworks.magicegg;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;

/** 一次食用只允许准备并完成一次；选择在动画结束后才正式提交。 */
public final class SelectionSession {
    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 255;

    public record Choice(String id, int level) {}

    private final UUID token = UUID.randomUUID();
    private final List<String> catalogue;
    private final Set<String> catalogueSet;
    private final List<Choice> previous;
    private final boolean hasPrevious;
    private final CompoundTag countdownData;
    private List<Choice> prepared;
    private boolean completed;

    public SelectionSession(List<String> catalogue, List<Choice> previous, boolean hasPrevious, CompoundTag countdownData) {
        this.catalogue = List.copyOf(catalogue);
        this.catalogueSet = Set.copyOf(catalogue);
        Map<String, Integer> previousLevels = new HashMap<>();
        for (Choice choice : previous) {
            if (catalogueSet.contains(choice.id()) && validLevel(choice.level())) {
                previousLevels.putIfAbsent(choice.id(), choice.level());
            }
        }
        this.previous = catalogue.stream()
                .filter(previousLevels::containsKey)
                .map(id -> new Choice(id, previousLevels.get(id)))
                .toList();
        this.hasPrevious = hasPrevious;
        this.countdownData = countdownData;
    }

    public UUID token() { return token; }
    public List<String> catalogue() { return catalogue; }
    public List<Choice> previous() { return previous; }
    public boolean hasPrevious() { return hasPrevious; }
    CompoundTag countdownData() { return countdownData; }

    public static boolean validLevel(int level) {
        return level >= MIN_LEVEL && level <= MAX_LEVEL;
    }

    /** null 表示 token、效果 ID 或等级无效；空列表是有效的“无效果”选择。 */
    public List<Choice> prepare(UUID requestToken, List<Choice> requested) {
        if (completed || prepared != null || !token.equals(requestToken)) return null;

        Map<String, Integer> levels = new HashMap<>();
        for (Choice choice : requested) {
            if (!catalogueSet.contains(choice.id()) || !validLevel(choice.level())
                    || levels.putIfAbsent(choice.id(), choice.level()) != null) {
                return null;
            }
        }

        prepared = catalogue.stream()
                .filter(levels::containsKey)
                .map(id -> new Choice(id, levels.get(id)))
                .toList();
        return prepared;
    }

    /** 仅动画完成后调用；重复释放和未准备的会话均被拒绝。 */
    public List<Choice> complete(UUID requestToken) {
        if (completed || prepared == null || !token.equals(requestToken)) return null;
        completed = true;
        return prepared;
    }
}
