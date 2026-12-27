package dev.szx.dimensionworks.transfer.worldgen;

import java.util.Random;

/** 各区块独立从世界坐标还原同一条裂谷，不读邻区块。 */
record RiftShape(int x, int z, boolean alongX, int halfLength, double phase, double slope) {
    static final int CELL = 512;

    static RiftShape at(long seed, int x, int z) {
        int cx = Math.floorDiv(x, CELL), cz = Math.floorDiv(z, CELL);
        Random random = new Random(seed ^ (341873128712L * cx + 132897987541L * cz));
        return new RiftShape(cx * CELL + 192 + random.nextInt(128), cz * CELL + 192 + random.nextInt(128),
            random.nextBoolean(), 96 + random.nextInt(64), random.nextDouble() * Math.PI * 2, random.nextDouble() - .5);
    }

    boolean near(int blockX, int blockZ) {
        int u = alongX ? blockX - x : blockZ - z;
        int v = alongX ? blockZ - z : blockX - x;
        return Math.abs(u) <= halfLength + 8 && Math.abs(v - slope * u) <= 48;
    }

    int depth(int blockX, int blockZ) {
        int u = alongX ? blockX - x : blockZ - z;
        int v = alongX ? blockZ - z : blockX - x;
        if (Math.abs(u) >= halfLength) return 0;
        double axis = u * slope + 10 * Math.sin(u * .05 + phase) + 2.3 * Math.sin(u * .21);
        double taper = Math.sin((u + halfLength) * Math.PI / (halfLength * 2));
        double width = (10 + 2.5 * Math.sin(.09 * u + phase) + Math.cos(.47 * u)) * Math.sqrt(taper);
        double edge = Math.abs(v - axis) / width;
        if (edge >= 1) return 0;
        return (int) ((52 + 9 * Math.cos(.08 * u) + 3 * Math.sin(.41 * u))
            * Math.sqrt(taper) * Math.pow(1 - edge * edge, .52));
    }
}
