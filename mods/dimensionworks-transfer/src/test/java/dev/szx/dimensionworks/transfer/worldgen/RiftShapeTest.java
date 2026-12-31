package dev.szx.dimensionworks.transfer.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RiftShapeTest {
    @Test
    void regionShapeHasWorldScaleLengthWidthAndDepth() {
        for (long seed : new long[]{0, 7, 923_781}) {
            for (int[] region : new int[][]{{0, 0}, {-1, 2}, {3, -4}, {-5, -6}}) {
                RiftShape rift = RiftShape.at(seed, region[0] * RiftShape.CELL, region[1] * RiftShape.CELL);

                assertTrue(2 * rift.halfLength() >= 6_000);
                assertTrue(2 * rift.halfLength() <= 9_000);
                assertTrue(2 * rift.halfWidth() >= 192);
                assertTrue(2 * rift.halfWidth() <= 384);
                assertTrue(rift.peakDepth() >= 224);
                assertTrue(rift.peakDepth() <= 320);
                assertTrue(rift.depth(rift.x(), rift.z()) >= 80);
                assertEquals(rift.peakDepth(), rift.depth(rift.x(), rift.z()));

                int centerX = rift.x() + (rift.alongX() ? 0 : rift.halfWidth() - 1);
                int centerZ = rift.z() + (rift.alongX() ? rift.halfWidth() - 1 : 0);
                assertTrue(rift.depth(centerX, centerZ) > 0);
                centerX = rift.x() + (rift.alongX() ? 0 : rift.halfWidth());
                centerZ = rift.z() + (rift.alongX() ? rift.halfWidth() : 0);
                assertEquals(0, rift.depth(centerX, centerZ));
            }
        }
    }

    @Test
    void everyChunkInOneRegionReconstructsTheSameContinuousPath() {
        for (long seed : new long[]{1, 7, 42}) {
            for (int[] region : new int[][]{{0, 0}, {-1, 0}, {0, -1}, {-3, 2}}) {
                RiftShape rift = RiftShape.at(seed, region[0] * RiftShape.CELL, region[1] * RiftShape.CELL);
                for (int u = -rift.halfLength(); u <= rift.halfLength(); u += 64) {
                    int lateral = (int) Math.round(rift.axisOffset(u));
                    int x = rift.x() + (rift.alongX() ? u : lateral);
                    int z = rift.z() + (rift.alongX() ? lateral : u);
                    assertEquals(rift, RiftShape.at(seed, x, z));
                    assertEquals(region[0], Math.floorDiv(x, RiftShape.CELL));
                    assertEquals(region[1], Math.floorDiv(z, RiftShape.CELL));
                    assertTrue(rift.near((x & ~15) + 8, (z & ~15) + 8));
                }
            }
        }
    }

    @Test
    void stormFadesAtBothEndsAndAtTheEdgeOfItsRegion() {
        assertEquals(0, StormCycle.strength(-1, 70000, 0));
        assertEquals(0, StormCycle.strength(80000, 0, 0));
        assertEquals(1, StormCycle.strength(30000, 50000, 96));
        assertEquals(.5, StormCycle.strength(30000, 50000, 128));
        assertEquals(0, StormCycle.strength(30000, 50000, 160));
        assertEquals(3_620_000, StormCycle.nextHour(20_000, 20_001));
        assertEquals(18_020_000, StormCycle.nextHour(20_000, 17_000_000));
    }
}
