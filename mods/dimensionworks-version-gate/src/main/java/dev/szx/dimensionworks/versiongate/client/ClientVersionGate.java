package dev.szx.dimensionworks.versiongate.client;

import dev.szx.dimensionworks.versiongate.DimensionWorksVersionGate;
import dev.szx.dimensionworks.versiongate.VersionCheck;
import dev.szx.dimensionworks.versiongate.network.LoginVersionPacket;
import dev.szx.dimensionworks.versiongate.network.VersionAcceptedPacket;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.RegistryManager;

@EventBusSubscriber(modid = "dimensionworks_version_gate", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.GAME)
public final class ClientVersionGate {
    private static volatile VersionCheck pending;

    private ClientVersionGate() {}

    public static Path gameDirectory() {
        return Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath().normalize();
    }

    public static void handleServerVersion(LoginVersionPacket packet, IPayloadContext context) {
        var connection = context.connection();
        if (!connection.isConnected()) return;
        Path directory = gameDirectory();
        VersionCheck check = VersionCheck.evaluate(directory, packet.serverVersion());
        DimensionWorksVersionGate.LOGGER.info("DimensionWorks client VERSION: {} = {}; server = {}",
                directory.resolve("VERSION"), check.localText(), check.serverText());
        if (check.status() == VersionCheck.Status.CURRENT) {
            pending = null;
            context.reply(VersionAcceptedPacket.INSTANCE);
            return;
        }
        DimensionWorksVersionGate.LOGGER.warn("DimensionWorks login rejected: {}; {}",
                check.message(), check.error());
        pending = check;
        connection.disconnect(Component.literal(check.message()));
        if (!connection.isMemoryConnection()) {
            // Configuration rejection never reaches NeoForge's normal play-session cleanup.
            RegistryManager.revertToFrozen();
            ConfigTracker.INSTANCE.unloadConfigs(ModConfig.Type.SERVER);
            DimensionWorksVersionGate.LOGGER.info("Restored local registries and unloaded remote server configs");
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        VersionCheck mismatch = pending;
        if (mismatch == null) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof DisconnectedScreen) {
            pending = null;
            minecraft.setScreen(new VersionMismatchScreen(mismatch));
        }
    }
}
