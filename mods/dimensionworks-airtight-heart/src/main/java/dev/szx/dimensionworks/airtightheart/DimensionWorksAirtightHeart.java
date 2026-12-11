package dev.szx.dimensionworks.airtightheart;

import dev.szx.dimensionworks.airtightheart.compat.ccb.AirtightArmorState;
import dev.szx.dimensionworks.airtightheart.compat.ccb.HeartAirSupply;
import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.ty.createcraftedbeginning.api.canister.event.CanisterContainerEvent;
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
        NeoForge.EVENT_BUS.addListener(this::onGasConsumption);
        NeoForge.EVENT_BUS.addListener(this::onPlayerTick);
    }

    private void onGasConsumption(CanisterContainerEvent event) {
        if (HeartAirSupply.NATURAL_AIR.equals(event.getGasType().getResourceLocation())
            && GearHeartProgressServices.equippedStage(event.getPlayer()) >= AirtightUpgradePolicy.HEART_STAGE_FOR_GAS) {
            event.setCanceled(true);
        }
    }

    private void onPlayerTick(PlayerTickEvent.Pre event) {
        if (!event.getEntity().level().isClientSide) {
            AirtightArmorState.normalizePlayerInventory(event.getEntity());
        }
    }
}
