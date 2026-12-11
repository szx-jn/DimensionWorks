package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.dispatch.AlexCavesDestination;
import dev.szx.dimensionworks.transfer.flight.TransitPortalEntityTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.renderer.ShaderInstance;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.resources.ResourceLocation;
import java.io.IOException;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT,
    bus = net.neoforged.fml.common.EventBusSubscriber.Bus.MOD)
public final class TransferClientSetup {
    private TransferClientSetup() {
    }

    @SubscribeEvent
    public static void registerDimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(WDKeys.TRANSFER_ID, new TransferDimensionEffects());
    }

    @SubscribeEvent
    public static void registerTransitPortalLayer(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TransitPortalModel.LAYER, TransitPortalModel::createBodyLayer);
    }

    @SubscribeEvent
    public static void registerTransitPortalRenderer(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(TransitPortalEntityTypes.PORTAL.get(), TransitPortalRenderer::new);
    }

    @SubscribeEvent
    public static void registerTransitApertureShader(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(),
            ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "transit_aperture"),
            DefaultVertexFormat.POSITION_TEX_COLOR), TransitPortalRenderer::apertureShaderLoaded);
    }

    @SubscribeEvent
    public static void registerTransitScreens(RegisterDimensionTransitionScreenEvent event) {
        net.neoforged.neoforge.client.DimensionTransitionScreenManager.ReceivingLevelScreenFactory factory =
            (ready, reason) -> TransitSequence.flightActive()
                ? new TransitFlightScreen(ready, reason)
                : new ReceivingLevelScreen(ready, reason);
        event.registerIncomingEffect(WDKeys.TRANSFER_LEVEL, factory);
        event.registerOutgoingEffect(WDKeys.TRANSFER_LEVEL, factory);
        for (AlexCavesDestination destination : AlexCavesDestination.values()) {
            if (!event.registerConditionalEffect(destination.key(), WDKeys.TRANSFER_LEVEL, factory)) {
                WDTransfer.LOGGER.warn("A conflicting transition screen is registered for transfer to {}",
                    destination.key().location());
            }
        }
    }
}
