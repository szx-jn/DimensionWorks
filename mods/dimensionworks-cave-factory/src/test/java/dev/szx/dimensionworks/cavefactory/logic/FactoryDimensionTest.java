package dev.szx.dimensionworks.cavefactory.logic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class FactoryDimensionTest {
    @Test
    void eachDimensionHasDistinctIndustrialFluidAndHeartMaterial() {
        var dimensions = FactoryDimension.values();
        assertEquals(6, dimensions.length);
        for (int i = 0; i < dimensions.length; i++) {
            for (int j = i + 1; j < dimensions.length; j++) {
                assertNotEquals(dimensions[i].fluidId(), dimensions[j].fluidId());
                assertNotEquals(dimensions[i].matrixId(), dimensions[j].matrixId());
                assertNotEquals(dimensions[i].residueId(), dimensions[j].residueId());
            }
        }
        assertEquals("abyssal_brine", FactoryDimension.ABYSSAL.fluidId());
        assertEquals("pressure_matrix", FactoryDimension.ABYSSAL.matrixId());
        assertEquals("pressure_residue", FactoryDimension.ABYSSAL.residueId());
    }
}
