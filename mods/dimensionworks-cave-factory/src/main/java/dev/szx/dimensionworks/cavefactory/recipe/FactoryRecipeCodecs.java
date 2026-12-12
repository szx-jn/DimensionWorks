package dev.szx.dimensionworks.cavefactory.recipe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import dev.szx.dimensionworks.cavefactory.logic.FactoryModule;

final class FactoryRecipeCodecs {
    private FactoryRecipeCodecs() {}
    static final Codec<FactoryModule> MODULE = Codec.STRING.comapFlatMap(id -> {
        for (FactoryModule value : FactoryModule.values()) if (value.id().equals(id)) return DataResult.success(value);
        return DataResult.error(() -> "Unknown factory module " + id);
    }, FactoryModule::id);
}
