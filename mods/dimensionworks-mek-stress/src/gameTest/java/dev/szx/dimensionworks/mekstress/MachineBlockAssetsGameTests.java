package dev.szx.dimensionworks.mekstress;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DimensionWorksMekStress.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MachineBlockAssetsGameTests {
    @GameTest(template = "empty")
    public static void everyCustomMachineIsMineableWithAPickaxe(GameTestHelper helper) {
        for (String id : List.of(
            "cross_dimension_transmitter_tier1",
            "cross_dimension_transmitter_tier2",
            "cross_dimension_transmitter_tier3",
            "matter_ball_unpacker",
            "memory_drive_ddr1",
            "memory_drive_ddr2",
            "memory_drive_ddr3",
            "memory_drive_ddr4",
            "memory_drive_ddr5"
        )) {
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath(MOD_ID, id));
            helper.assertTrue(block != null && block.defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE),
                id + " must use the active 1.21.1 pickaxe tag");
        }
        helper.succeed();
    }

    private static final String MOD_ID = DimensionWorksMekStress.MOD_ID;
}
