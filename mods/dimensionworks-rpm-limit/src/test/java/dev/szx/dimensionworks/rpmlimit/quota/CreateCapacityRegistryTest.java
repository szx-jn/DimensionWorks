package dev.szx.dimensionworks.rpmlimit.quota;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CreateCapacityRegistryTest {
    @Test
    void capacityBridgeRetainsOnlyIndependentNetworkSizePolicy() throws Exception {
        String source = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/quota/CreateCapacityRegistry.java"));

        assertTrue(source.contains("NetworkSizePenalty.capacityLimit(naturalCapacity, network.getSize())"));
        assertFalse(source.contains("GearHeartEffects"));
        assertFalse(source.contains("scaleBucket"));
        assertFalse(source.contains("GEAR_HEART_CREATE_CAPACITY"));
    }
}
