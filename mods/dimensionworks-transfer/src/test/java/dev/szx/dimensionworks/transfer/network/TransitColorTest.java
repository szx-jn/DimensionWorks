package dev.szx.dimensionworks.transfer.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TransitColorTest {
    @Test
    void alexCavesDestinationsUseDistinctTravelColors() {
        var colors = Arrays.stream(new String[] {
            "magnetic_caves", "primordial_caves", "toxic_caves",
            "abyssal_chasm", "forlorn_hollows", "candy_cavity"
        }).map(path -> TransitColor.forDimension(ResourceLocation.fromNamespaceAndPath("alex_caves_dimensions", path)))
            .collect(Collectors.toSet());

        assertEquals(6, colors.size());
    }
}
