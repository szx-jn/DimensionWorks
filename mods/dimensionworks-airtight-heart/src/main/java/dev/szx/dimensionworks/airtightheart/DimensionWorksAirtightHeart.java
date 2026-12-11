package dev.szx.dimensionworks.airtightheart;

import dev.szx.dimensionworks.airtightheart.compat.ccb.AirtightArmorState;
import dev.szx.dimensionworks.airtightheart.compat.ccb.HeartAirSupply;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.ty.createcraftedbeginning.content.airtights.gascanister.container.CanisterContainerSuppliers;

@Mod(DimensionWorksAirtightHeart.MOD_ID)
public final class DimensionWorksAirtightHeart {
    public static final String MOD_ID = "dimensionworks_airtight_heart";

    public DimensionWorksAirtightHeart(IEventBus modBus) {
        modBus.addListener((FMLCommonSetupEvent event) -> event.enqueueWork(() ->
            CanisterContainerSuppliers.addCanisterContainerSuppliers(
                HeartAirSupply::forPlayer,
                CanisterContainerSuppliers.SupplyOrder.CONTAINER_PRIORITY
            )
        ));
        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
    }

    private void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide) {
            AirtightArmorState.normalizePlayerInventory(event.getEntity());
        }
    }
}
