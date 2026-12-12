package dev.szx.dimensionworks.cavefactory.gametest;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinOperatingBlockEntity;
import dev.szx.dimensionworks.cavefactory.api.AmpouleExpiry;
import dev.szx.dimensionworks.cavefactory.compat.create.CreateModuleHost;
import dev.szx.dimensionworks.cavefactory.item.FluidAmpouleItem;
import dev.szx.dimensionworks.cavefactory.logic.FactoryDimension;
import dev.szx.dimensionworks.cavefactory.logic.FactoryModule;
import dev.szx.dimensionworks.cavefactory.logic.FactoryRecipeReload;
import dev.szx.dimensionworks.cavefactory.logic.MachineCapability;
import dev.szx.dimensionworks.cavefactory.logic.ModuleHost;
import dev.szx.dimensionworks.cavefactory.recipe.ModuleRecipeRule;
import dev.szx.dimensionworks.cavefactory.registry.CFFluids;
import dev.szx.dimensionworks.cavefactory.registry.CFItems;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.Set;

@GameTestHolder("dimensionworks_cave_factory")
@PrefixGameTestTemplate(false)
public final class CaveFactoryCoreGameTests {
    private CaveFactoryCoreGameTests() {}

    @GameTest(template = "empty_9x9x9")
    public static void ampouleComponentsPersistAndExpireWithoutMixing(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        ItemStack stack = new ItemStack(CFItems.FLUID_AMPOULE.get());
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("安瓿"));
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString("note", "保留"));
        var handler = stack.getCapability(Capabilities.FluidHandler.ITEM);
        FluidStack brine = new FluidStack(CFFluids.get(FactoryDimension.ABYSSAL).still().get(), 250);
        h.assertTrue(handler != null && handler.fill(brine, FluidAction.SIMULATE) == 250,
            "Native ampoule capability unavailable");
        h.assertTrue(handler.getFluidInTank(0).isEmpty(), "Simulation filled ampoule");
        h.assertTrue(handler.fill(brine, FluidAction.EXECUTE) == 250, "Ampoule did not fill");
        FluidAmpouleItem.setOrigin(stack, FactoryDimension.ABYSSAL);
        AmpouleExpiry.observe(stack, "minecraft:overworld", 1_000, 5_000);

        ItemStack loaded = ItemStack.parse(registries, stack.save(registries)).orElseThrow();
        h.assertTrue(ItemStack.isSameItemSameComponents(stack, loaded), "Ampoule changed on disk round trip");
        var restored = loaded.getCapability(Capabilities.FluidHandler.ITEM);
        h.assertTrue(restored.drain(100, FluidAction.EXECUTE).getAmount() == 100, "Partial drain failed");
        h.assertTrue(restored.fill(new FluidStack(CFFluids.get(FactoryDimension.MAGNETIC).still().get(), 50),
            FluidAction.EXECUTE) == 0, "Ampoule accepted a mixed fluid");
        h.assertTrue(stack.copyWithCount(2).getCapability(Capabilities.FluidHandler.ITEM)
            .fill(brine, FluidAction.EXECUTE) == 0, "Stacked ampoules duplicated fluid");
        h.assertTrue(!AmpouleExpiry.settle(loaded, 5_999).expired(), "Ampoule expired early");
        var expired = AmpouleExpiry.settle(loaded, 6_000);
        h.assertTrue(expired.expired()
            && expired.residue().is(CFItems.residue(FactoryDimension.ABYSSAL).get()),
            "Expiry lost its source residue");
        restored.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
        h.assertTrue(loaded.get(DataComponents.CUSTOM_NAME).getString().equals("安瓿")
            && loaded.get(DataComponents.CUSTOM_DATA).copyTag().getString("note").equals("保留"),
            "Draining erased unrelated components");
        h.succeed();
    }

    @GameTest(template = "empty_9x9x9")
    public static void legacyAmpoulePayloadRemainsReadable(GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        var brine = CFFluids.get(FactoryDimension.ABYSSAL).still().get();
        CompoundTag legacyFluid = new CompoundTag();
        legacyFluid.putString("FluidName", BuiltInRegistries.FLUID.getKey(brine).toString());
        legacyFluid.putInt("Amount", 200);
        CompoundTag fluidTag = new CompoundTag();
        fluidTag.putString("legacy_component", "retained");
        legacyFluid.put("Tag", fluidTag);

        CompoundTag legacyData = new CompoundTag();
        legacyData.put("Fluid", legacyFluid);
        legacyData.putString(FluidAmpouleItem.ORIGIN_KEY, FactoryDimension.ABYSSAL.dimensionId());
        legacyData.putLong(FluidAmpouleItem.EXPIRY_KEY, 500L);
        legacyData.putString("note", "preserve");
        ItemStack stack = new ItemStack(CFItems.FLUID_AMPOULE.get());
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(legacyData));
        ItemStack loaded = ItemStack.parse(registries, stack.save(registries)).orElseThrow();

        FluidStack restored = FluidAmpouleItem.storedFluid(loaded);
        h.assertTrue(restored.is(brine) && restored.getAmount() == 200, "Legacy fluid payload was lost");
        h.assertTrue(restored.get(DataComponents.CUSTOM_DATA).copyTag().getString("legacy_component").equals("retained"),
            "Legacy fluid components were lost");
        h.assertTrue(AmpouleExpiry.isFilled(loaded), "Ampoule API rejected the legacy payload");
        var expired = AmpouleExpiry.settle(loaded, 500L);
        h.assertTrue(expired.expired()
            && expired.residue().is(CFItems.residue(FactoryDimension.ABYSSAL).get()),
            "Legacy expiry lost its source residue");

        var handler = new FluidAmpouleItem.AmpouleFluidHandler(loaded);
        h.assertTrue(handler.drain(50, FluidAction.EXECUTE).getAmount() == 50, "Legacy fluid could not be drained");
        CompoundTag migrated = loaded.get(DataComponents.CUSTOM_DATA).copyTag();
        h.assertTrue(!migrated.contains(FluidAmpouleItem.FLUID_KEY)
            && migrated.getString("note").equals("preserve")
            && migrated.getString(FluidAmpouleItem.ORIGIN_KEY).equals(FactoryDimension.ABYSSAL.dimensionId()),
            "Migrating the fluid removed unrelated data");
        h.assertTrue(FluidAmpouleItem.storedFluid(loaded).getAmount() == 150, "Partial drain did not persist");
        h.succeed();
    }

    @GameTest(template = "empty_9x9x9")
    public static void createMappedBonusAndAttachmentPersist(GameTestHelper h) throws Exception {
        var manager = h.getLevel().getRecipeManager();
        var original = List.copyOf(manager.getRecipes());
        var ops = h.getLevel().registryAccess().createSerializationContext(JsonOps.INSTANCE);
        var recipe = Recipe.CODEC.parse(ops, JsonParser.parseString(
            "{\"type\":\"create:mixing\",\"ingredients\":[{\"item\":\"minecraft:copper_ingot\"}],\"results\":[{\"id\":\"minecraft:iron_ingot\"}]}"
        )).getOrThrow();
        var id = ResourceLocation.fromNamespaceAndPath("dimensionworks_cave_factory", "test_mixing");
        var recipes = new java.util.ArrayList<RecipeHolder<?>>(original);
        recipes.add(new RecipeHolder<>(id, recipe));
        recipes.add(new RecipeHolder<>(ResourceLocation.fromNamespaceAndPath(
            "dimensionworks_cave_factory", "test_mapping"),
            new ModuleRecipeRule(FactoryModule.PHASE_CONVERTER, Set.of(id))));
        manager.replaceRecipes(recipes);
        FactoryRecipeReload.invalidate();
        try {
            BlockPos basinPos = new BlockPos(3, 3, 3);
            BlockPos mixerPos = new BlockPos(3, 5, 3);
            h.setBlock(basinPos, AllBlocks.BASIN.get());
            h.setBlock(mixerPos, AllBlocks.MECHANICAL_MIXER.get());
            var mixer = h.getBlockEntity(mixerPos);
            var host = (CreateModuleHost) ModuleHost.find(mixer);
            h.assertTrue(host != null, "Native Create module capability unavailable");
            var owner = h.makeMockPlayer(GameType.SURVIVAL);
            h.assertTrue(host.install(owner, new ItemStack(CFItems.module(FactoryModule.PHASE_CONVERTER).get())),
                "Mapped module was rejected");
            var basin = (BasinBlockEntity) h.getBlockEntity(basinPos);
            var items = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, basin.getBlockPos(), null);
            items.insertItem(0, new ItemStack(Items.COPPER_INGOT, 5), false);
            var current = BasinOperatingBlockEntity.class.getDeclaredField("currentRecipe");
            current.setAccessible(true);
            current.set(mixer, recipe);
            var apply = BasinOperatingBlockEntity.class.getDeclaredMethod("applyBasinRecipe");
            apply.setAccessible(true);
            for (int i = 0; i < 5; i++) {
                apply.invoke(mixer);
            }
            int iron = 0;
            for (int slot = 0; slot < items.getSlots(); slot++) {
                if (items.getStackInSlot(slot).is(Items.IRON_INGOT)) {
                    iron += items.getStackInSlot(slot).getCount();
                }
            }
            h.assertTrue(iron == 6, "Five mapped basin operations did not create one bonus: " + iron);

            CompoundTag saved = mixer.saveWithFullMetadata(h.getLevel().registryAccess());
            var loaded = BlockEntity.loadStatic(mixer.getBlockPos(), mixer.getBlockState(), saved,
                h.getLevel().registryAccess());
            loaded.setLevel(h.getLevel());
            var restored = new CreateModuleHost(loaded, MachineCapability.ITEM_AND_MAPPED_RECIPES);
            h.assertTrue(restored.moduleAt(1) == FactoryModule.PHASE_CONVERTER && restored.isOwner(owner),
                "Create module or owner did not persist");
        } finally {
            manager.replaceRecipes(original);
            FactoryRecipeReload.invalidate();
        }
        h.succeed();
    }
}
