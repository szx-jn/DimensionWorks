package dev.szx.dimensionworks.cavefactory.registry;

import dev.szx.dimensionworks.cavefactory.DimensionWorksCaveFactory;
import dev.szx.dimensionworks.cavefactory.recipe.ModuleRecipeRule;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class CFRecipes {
    public static DeferredHolder<RecipeType<?>, RecipeType<ModuleRecipeRule>> MODULE_RECIPE_RULE_TYPE;

    public static DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ModuleRecipeRule>> MODULE_RECIPE_RULE_SERIALIZER;

    private CFRecipes() {}

    public static void register() {
        MODULE_RECIPE_RULE_TYPE = DimensionWorksCaveFactory.CFRegistry.RECIPE_TYPES.register(
            "module_recipe_rule",
            () -> RecipeType.simple(DimensionWorksCaveFactory.id("module_recipe_rule"))
        );

        MODULE_RECIPE_RULE_SERIALIZER = DimensionWorksCaveFactory.CFRegistry.RECIPE_SERIALIZERS.register(
            "module_recipe_rule",
            ModuleRecipeRule.Serializer::new
        );
    }
}
