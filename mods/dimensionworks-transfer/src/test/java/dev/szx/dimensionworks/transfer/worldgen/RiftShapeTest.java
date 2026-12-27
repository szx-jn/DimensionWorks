package dev.szx.dimensionworks.transfer.worldgen;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class RiftShapeTest {
    @Test
    void independentChunksAgreeOnTheSameCutIncludingNegativeCoordinates() {
        for (int x : new int[]{-513, -1, 0, 512}) {
            RiftShape rift = RiftShape.at(7, x, -75);
            int deepest = 0;
            for (int i = -170; i <= 170; i++) for (int j = -170; j <= 170; j++) {
                int a = rift.x() + i, b = rift.z() + j;
                int depth = rift.depth(a, b);
                if (depth == 0) continue;
                assertEquals(rift, RiftShape.at(7, a, b));
                assertTrue(rift.near((a & ~15) + 8, (b & ~15) + 8));
                deepest = Math.max(deepest, depth);
            }
            assertTrue(deepest >= 50);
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
