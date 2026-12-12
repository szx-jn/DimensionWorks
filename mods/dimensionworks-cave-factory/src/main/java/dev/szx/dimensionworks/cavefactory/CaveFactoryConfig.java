package dev.szx.dimensionworks.cavefactory;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class CaveFactoryConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue STABILITY_SECONDS;
    public static final ModConfigSpec.IntValue AMPOULE_CAPACITY;
    public static final ModConfigSpec.BooleanValue BLOCK_ALEX_CAVES;
    public static final ModConfigSpec.BooleanValue BLOCK_TWILIGHT_FOREST;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        builder.push("factory");
        STABILITY_SECONDS = builder
            .comment("Real-time seconds before a filled ampoule decays after leaving its origin dimension.")
            .defineInRange("stabilitySeconds", 60, 1, 86_400);
        AMPOULE_CAPACITY = builder
            .comment("Fluid capacity of one ampoule in mB.")
            .defineInRange("ampouleCapacity", 250, 1, 10_000);
        builder.pop();
        builder.push("dimension_access");
        BLOCK_ALEX_CAVES = builder
            .comment("Prevent ordinary travel to the additional dimensions of Alex's Caves.")
            .define("blockAetherAndAlexCaves", true);
        BLOCK_TWILIGHT_FOREST = builder
            .comment("Prevent players from traveling to the Twilight Forest.")
            .define("blockTwilightForest", true);
        builder.pop();
        SPEC = builder.build();
    }

    public static boolean blockAlexCaves() {
        try {
            return BLOCK_ALEX_CAVES.get();
        } catch (IllegalStateException | NullPointerException ignored) {
            return true;
        }
    }

    public static boolean blockTwilightForest() {
        try {
            return BLOCK_TWILIGHT_FOREST.get();
        } catch (IllegalStateException | NullPointerException ignored) {
            return true;
        }
    }

    private CaveFactoryConfig() {}
}
