package dev.szx.dimensionworks.transfer.elastic.client;

import com.anthonyhilyard.itemborders.config.ItemBordersConfig;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** Reuse Item Borders' Prism-backed color API; one instance owns the animation. */
public final class TranscendentRarityStyle {
    private static final TextColor COLOR =
        ItemBordersConfig.getColor("6_red_orange_yellow_green_aqua_blue_magenta");

    private TranscendentRarityStyle() {}

    public static Style apply(Style style) {
        return style.withColor(COLOR);
    }
}
