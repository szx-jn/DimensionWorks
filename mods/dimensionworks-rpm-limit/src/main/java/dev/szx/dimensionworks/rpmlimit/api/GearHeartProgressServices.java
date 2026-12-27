package dev.szx.dimensionworks.rpmlimit.api;

import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/** Public, immutable service binding for Gear Heart progression consumers. */
public final class GearHeartProgressServices {
    private static final AtomicReference<IGearHeartProgressService> INSTALLED = new AtomicReference<>();

    private GearHeartProgressServices() {
    }

    /** Called once by the RPM Limit composition root during mod construction. */
    public static void install(IGearHeartProgressService service) {
        Objects.requireNonNull(service, "service");
        if (!INSTALLED.compareAndSet(null, service)) {
            throw new IllegalStateException("Gear Heart progress service is already installed");
        }
    }

    public static int equippedStage(Player player) {
        return service().equippedStage(Objects.requireNonNull(player));
    }

    public static IGearHeartProgressService.Fusion fuse(ServerPlayer player) {
        return service().fuse(Objects.requireNonNull(player));
    }

    private static IGearHeartProgressService service() {
        IGearHeartProgressService service = INSTALLED.get();
        if (service == null) {
            throw new IllegalStateException("Gear Heart progress service was used before initialization");
        }
        return service;
    }
}
