package dev.szx.dimensionworks.transfer.worldgen;

import java.util.Random;

/** 每个大区格内固定一条连续裂谷，任意区块都能独立还原形状。 */
record RiftShape(
    int x,
    int z,
    boolean alongX,
    int halfLength,
    int halfWidth,
    int peakDepth,
    double phase,
    double slope
) {
    static final int CELL = 16384;

    static RiftShape at(long seed, int x, int z) {
        int cx = Math.floorDiv(x, CELL);
        int cz = Math.floorDiv(z, CELL);
        Random random = new Random(seed ^ (341873128712L * cx + 132897987541L * cz));
        return new RiftShape(
            cx * CELL + CELL / 2 + random.nextInt(257) - 128,
            cz * CELL + CELL / 2 + random.nextInt(257) - 128,
            random.nextBoolean(),
            3000 + random.nextInt(1501),
            96 + random.nextInt(97),
            224 + random.nextInt(97),
            random.nextDouble() * Math.PI * 2,
            random.nextDouble() * .12 - .06
        );
    }

    boolean near(int blockX, int blockZ) {
        int u = alongX ? blockX - x : blockZ - z;
        int v = alongX ? blockZ - z : blockX - x;
        return Math.abs(u) <= halfLength + 32 && Math.abs(v - axisOffset(u)) <= halfWidth + 32;
    }

    int depth(int blockX, int blockZ) {
        int u = alongX ? blockX - x : blockZ - z;
        int v = alongX ? blockZ - z : blockX - x;
        int absoluteU = Math.abs(u);
        if (absoluteU >= halfLength) return 0;

        double taperStart = halfLength * .82;
        double taper = absoluteU <= taperStart ? 1 : (halfLength - absoluteU) / (halfLength - taperStart);
        double edge = Math.abs(v - axisOffset(u)) / halfWidth;
        if (edge >= 1) return 0;
        return (int) (peakDepth * Math.sqrt(taper) * Math.pow(1 - edge * edge, .55));
    }

    double axisOffset(int u) {
        return u * slope
            + 14 * (Math.sin(u * .005 + phase) - Math.sin(phase))
            + 4 * (Math.sin(u * .021 + phase * 1.7) - Math.sin(phase * 1.7));
    }
}
