package dev.szx.dimensionworks.rpmlimit.api;

import net.minecraft.world.entity.player.Player;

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
        Objects.requireNonNull(player, "player");
        IGearHeartProgressService service = INSTALLED.get();
        if (service == null) {
            throw new IllegalStateException("Gear Heart progress service was used before initialization");
        }
        return service.equippedStage(player);
    }
}
