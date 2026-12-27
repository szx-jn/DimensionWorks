package dev.szx.dimensionworks.transfer;

import com.mojang.logging.LogUtils;
import dev.szx.dimensionworks.transfer.api.ITransferNetworkRouter;
import dev.szx.dimensionworks.transfer.api.TransferServices;
import dev.szx.dimensionworks.transfer.dispatch.DispatchBlocks;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import dev.szx.dimensionworks.transfer.tutorial.TutorialManager;
import dev.szx.dimensionworks.transfer.worldgen.ModChunkGenerators;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(WDTransfer.MOD_ID)
public final class WDTransfer {
    public static final String MOD_ID = "dimensionworks_transfer";

    /** Namespace used by every datapack file that describes the transfer dimension. */
    public static final String DIMENSION_NAMESPACE = "dw";

    public static final Logger LOGGER = LogUtils.getLogger();

    public WDTransfer(IEventBus modEventBus) {
        TransferServices.install(new TransferServices.Services(
            player -> player instanceof ServerPlayer serverPlayer && TutorialManager.locked(serverPlayer),
            (level, terminal) -> DispatchController.ensure(level, terminal),
            new ITransferNetworkRouter() {
                @Override
                public void onStationReady(ServerPlayer player) {
                    dev.szx.dimensionworks.transfer.worldgen.StationEvents.runaway(player);
                }

                @Override
                public void onToggleRequested(ServerPlayer player) {
                    TutorialManager.requestTransfer(player);
                }

                @Override
                public void onDispatchChoice(ServerPlayer player, BlockPos pos, String route) {
                    DispatchController.send(player, pos, route);
                }

                @Override
                public void onDispatchClosed(ServerPlayer player) {
                    DispatchController.close(player);
                }

                @Override
                public void onTutorialPresentationComplete(ServerPlayer player) {
                    TutorialManager.completePresentation(player);
                }
            }
        ));
        modEventBus.addListener((net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) ->
            event.enqueueWork(dev.szx.dimensionworks.transfer.territory.TransferBlockPolicy::initialize));
        modEventBus.addListener(TransferNetwork::register);
        modEventBus.addListener(dev.szx.dimensionworks.transfer.elastic.ElasticNetwork::register);
        modEventBus.addListener(dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryNetwork::register);
        dev.szx.dimensionworks.transfer.elastic.PackagerItems.ITEMS.register(modEventBus);
        DispatchBlocks.BLOCKS.register(modEventBus);
        dev.szx.dimensionworks.transfer.flight.TransitPortalEntityTypes.ENTITY_TYPES.register(modEventBus);
        ModChunkGenerators.CHUNK_GENERATORS.register(modEventBus);
        ModChunkGenerators.FEATURES.register(modEventBus);
        LOGGER.info("DimensionWorks Transfer loaded");
    }
}
