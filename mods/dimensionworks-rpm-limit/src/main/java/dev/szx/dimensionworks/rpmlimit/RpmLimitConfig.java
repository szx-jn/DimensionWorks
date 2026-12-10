package dev.szx.dimensionworks.rpmlimit;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class RpmLimitConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue DEFAULT_RPM;
    public static final ModConfigSpec.IntValue MAX_RPM;
    public static final ModConfigSpec.IntValue CACHE_INTERVAL_TICKS;

    public static final ModConfigSpec.BooleanValue OVERSPEED_ENABLED;
    public static final ModConfigSpec.IntValue OVERSPEED_CAP;
    public static final ModConfigSpec.BooleanValue OVERSPEED_STRESS_SCALING;
    public static final ModConfigSpec.ConfigValue<String> OVERSPEED_STEP_TABLE;
    public static final ModConfigSpec.IntValue OVERSPEED_DEFAULT_SATURATION;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> OVERSPEED_CLASS_WHITELIST;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("rpm");
        DEFAULT_RPM = builder.defineInRange("defaultRpm", 32, 1, 10240);
        MAX_RPM = builder.defineInRange("maxRpm", 10240, 1, 10240);
        CACHE_INTERVAL_TICKS = builder.comment("12 ticks = 0.6 seconds")
            .defineInRange("cacheIntervalTicks", 12, 1, 200);
        builder.pop();

        builder.push("overspeed");
        OVERSPEED_ENABLED = builder
            .comment("Machines spinning past their own saturation point process several batches per tick.")
            .define("enabled", true);
        OVERSPEED_CAP = builder
            .comment("Hard ceiling for the batch multiplier of every machine.")
            .defineInRange("cap", 15, 1, 64);
        OVERSPEED_STRESS_SCALING = builder
            .comment("Multiply the machine's stress impact by its batch multiplier.")
            .define("stressScaling", true);
        OVERSPEED_STEP_TABLE = builder
            .comment(
                "Step table written as ratio:multiplier pairs, where ratio = RPM / the machine's saturation point.",
                "The multiplier of the last reached breakpoint is used; the cap above overrides larger values.",
                "Fallback value: " + OverspeedCurve.DEFAULT_TABLE
            )
            .define("stepTable", OverspeedCurve.DEFAULT_TABLE);
        OVERSPEED_DEFAULT_SATURATION = builder
            .comment("Saturation point assumed for whitelisted machines that are not known by name.")
            .defineInRange("defaultSaturationRpm", 512, 1, 10240);
        OVERSPEED_CLASS_WHITELIST = builder
            .comment(
                "Extra block entity classes that should batch too, as fully qualified or simple names.",
                "Rotation-only and item-moving blocks must stay out of this list."
            )
            .defineListAllowEmpty(
                List.of("classWhitelist"),
                List::of,
                entry -> entry instanceof String
            );
        builder.pop();

        SPEC = builder.build();
    }

    private RpmLimitConfig() {}
}
