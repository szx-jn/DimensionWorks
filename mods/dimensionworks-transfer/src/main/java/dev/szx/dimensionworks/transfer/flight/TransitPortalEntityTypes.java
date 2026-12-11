package dev.szx.dimensionworks.transfer.flight;

import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registration for the local-only visual anchor used by the transfer cinematic. */
public final class TransitPortalEntityTypes {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
        DeferredRegister.create(BuiltInRegistries.ENTITY_TYPE, WDTransfer.MOD_ID);

    public static final DeferredHolder<EntityType<?>, EntityType<TransitPortalVisualEntity>> PORTAL =
        ENTITY_TYPES.register("transit_portal_visual", () -> EntityType.Builder
            .of(TransitPortalVisualEntity::new, MobCategory.MISC)
            .sized(0.1f, 0.1f)
            .clientTrackingRange(1)
            .updateInterval(20)
            .build("transit_portal_visual"));

    private TransitPortalEntityTypes() {}
}
