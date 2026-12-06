package dev.szx.dimensionworks.transfer.delivery;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Receiver-relative entry and server-side swept contact, independent of terrain. */
final class ParcelApproach {
    private static final double ENTRY_DISTANCE = 10;
    private static final double BLOCKS_PER_TICK = 0.5;

    private ParcelApproach() {}

    static Vec3 entry(Vec3 targetCenter, Vec3 forward) {
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        return targetCenter.add(forward.add(right).normalize().scale(ENTRY_DISTANCE));
    }

    static Step advance(Vec3 position, AABB contact) {
        if (contact.contains(position)) return new Step(position, true);
        Vec3 delta = contact.getCenter().subtract(position);
        Vec3 next = position.add(delta.scale(Math.min(1, BLOCKS_PER_TICK / delta.length())));
        return contact.clip(position, next).map(hit -> new Step(hit, true))
            .orElseGet(() -> new Step(next, contact.contains(next)));
    }

    record Step(Vec3 position, boolean hit) {}
}
