package dev.szx.dimensionworks.transfer.worldgen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** 只有新建主世界时才登记，不能通过“文件缺失”推断世界尚未施工。 */
final class RelayWorldData extends SavedData {
    private static final String NAME = "dw_relay_station";
    private static final Factory<RelayWorldData> FACTORY = new Factory<>(RelayWorldData::new,
        (tag, lookup) -> load(tag));
    private BlockPos entry;
    private long nextStorm;
    private long stormStart, stormEnd;
    private boolean opening;
    private boolean firstArrivalClaimed;
    private BlockPos center = BlockPos.ZERO;

    static void plan(ServerLevel level) {
        level.getDataStorage().computeIfAbsent(FACTORY, NAME).setDirty();
    }

    static RelayWorldData get(ServerLevel level) {
        return level.getDataStorage().get(FACTORY, NAME);
    }

    void buildIfPending(ServerLevel level) {
        if (entry != null) return;
        entry = RelayStation.build(level);
        setDirty();
    }

    BlockPos entry() { return entry; }
    BlockPos belt() { return entry.offset(0, 0, 3); }
    BlockPos center() { return center; }
    long stormStart() { return stormStart; }
    long stormEnd() { return stormEnd; }
    boolean active(long now) { return now >= stormStart && now < stormEnd; }
    boolean due(long now) { return nextStorm != 0 && now >= nextStorm; }
    boolean opening() { return opening; }
    boolean firstArrivalClaimed() { return firstArrivalClaimed; }

    boolean claimFirstArrival() {
        if (firstArrivalClaimed) return false;
        firstArrivalClaimed = true;
        setDirty();
        return true;
    }

    // 首次融合在同一服务端线程预订唯一的开场风暴，含光球飞行期间的重启。
    boolean firstFusion(BlockPos station, long now) {
        if (nextStorm != 0) return false;
        long start = now + StormCycle.FLIGHT_MS;
        nextStorm = start + StormCycle.HOUR_MS;
        start(station, start, StormCycle.OPENING_MS);
        opening = true;
        return true;
    }

    void advance(long now) {
        nextStorm = StormCycle.nextHour(nextStorm, now);
        setDirty();
    }

    void start(BlockPos location, long start, int duration) {
        opening = false;
        center = location.immutable();
        stormStart = start;
        stormEnd = start + duration;
        setDirty();
    }

    void stop() {
        opening = false;
        stormStart = stormEnd = 0;
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (entry != null) tag.putLong("Entry", entry.asLong());
        tag.putLong("Next", nextStorm);
        tag.putLong("Start", stormStart);
        tag.putBoolean("OpeningStorm", opening);
        tag.putBoolean("FirstArrival", firstArrivalClaimed);
        tag.putLong("End", stormEnd);
        tag.putLong("Center", center.asLong());
        return tag;
    }

    static RelayWorldData load(CompoundTag tag) {
        var data = new RelayWorldData();
        if (tag.contains("Entry")) data.entry = BlockPos.of(tag.getLong("Entry"));
        data.nextStorm = tag.getLong("Next");
        data.stormStart = tag.getLong("Start");
        data.opening = tag.getBoolean("OpeningStorm");
        data.firstArrivalClaimed = tag.getBoolean("FirstArrival");
        data.stormEnd = tag.getLong("End");
        data.center = BlockPos.of(tag.getLong("Center"));
        return data;
    }
}
