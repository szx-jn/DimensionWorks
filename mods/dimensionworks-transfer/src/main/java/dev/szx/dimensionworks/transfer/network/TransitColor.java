package dev.szx.dimensionworks.transfer.network;

import net.minecraft.resources.ResourceLocation;

/** Stable color mapping shared by the outbound and inbound halves of a parcel flight. */
final class TransitColor {
    private TransitColor() {}

    static int forDimension(ResourceLocation dimension) {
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
            default -> {
                int hue = Math.floorMod(dimension.toString().hashCode(), 360);
                yield hsv(hue, 0.72F, 1.0F);
            }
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
}
