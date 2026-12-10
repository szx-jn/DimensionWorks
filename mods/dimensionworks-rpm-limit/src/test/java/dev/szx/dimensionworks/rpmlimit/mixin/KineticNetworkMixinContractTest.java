package dev.szx.dimensionworks.rpmlimit.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class KineticNetworkMixinContractTest {

    private static final String SOURCE_PATH =
        "src/main/java/dev/szx/dimensionworks/rpmlimit/mixin/KineticNetworkMixin.java";

    @Test
    void calculateCapacityDelegatesToTheOwnerAggregate() throws IOException {
        String source = Files.readString(Path.of(SOURCE_PATH));

        assertEquals(2, occurrences(source, "@Inject(method = \"calculateCapacity\""));
        assertTrue(source.contains("CreateCapacityRegistry.limitNaturalCapacity("));
        assertTrue(source.contains("KineticNetworkOptimizer.cachedCapacity(self)"));
        assertTrue(source.contains("KineticNetworkOptimizer.finishCapacityRebuild(self, naturalCapacity)"));
        assertTrue(source.contains("CallbackInfoReturnable<Float>"));
        assertFalse(source.contains("stressCapacityMultiplier("));
        assertFalse(source.contains(".calculateCapacity())"));
    }

    @Test
    void calculateStressUsesAndRebuildsTheIncrementalContributionCache() throws IOException {
        String source = Files.readString(Path.of(SOURCE_PATH));

        assertTrue(source.contains("method = \"calculateStress\", at = @At(\"HEAD\"), cancellable = true"));
        assertTrue(source.contains("KineticNetworkOptimizer.cachedStress(self)"));
        assertTrue(source.contains("KineticNetworkOptimizer.beginStressRebuild(self)"));
        assertTrue(source.contains("KineticNetworkOptimizer.recordStressContribution(network, member, contribution)"));
        assertTrue(source.contains("KineticNetworkOptimizer.finishStressRebuild("));
    }

    @Test
    void overspeedStressIsAppliedAtTheActualStressBoundary() throws IOException {
        String network = Files.readString(Path.of(SOURCE_PATH));
        String blockEntity = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/mixin/KineticBlockEntityMixin.java"));

        assertTrue(network.contains("OverspeedBonus.stressMultiplier(be)"));
        assertFalse(blockEntity.contains("dimensionworks$overspeedStress"));
    }

    @Test
    void sourcePruningCannotLeaveAStaleNetworkLimitCache() throws IOException {
        String source = Files.readString(Path.of(SOURCE_PATH));
        String optimizer = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/optimizer/KineticNetworkOptimizer.java"));

        assertTrue(source.contains("finishCapacityRebuild(self, naturalCapacity)"));
        assertTrue(optimizer.contains("if (sourceSetChanged) {"));
        assertTrue(optimizer.contains("NetworkRpmLimit.invalidate(network);"));
    }

    @Test
    void stablePublicationChecksCachedOverloadStateBeforeScanningMembers() throws IOException {
        String mixin = Files.readString(Path.of(SOURCE_PATH));
        String optimizer = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/optimizer/KineticNetworkOptimizer.java"));

        assertTrue(mixin.contains("@Inject(method = \"sync\", at = @At(\"TAIL\")"));
        assertTrue(mixin.contains("KineticNetworkOptimizer.onNetworkSynced("));
        int syncObserver = optimizer.indexOf("public static void onNetworkSynced(KineticNetwork network)");
        int followingMethod = optimizer.indexOf("private static Boolean calculatedOverloadState", syncObserver);
        assertTrue(syncObserver >= 0);
        assertTrue(followingMethod > syncObserver);
        assertFalse(optimizer.substring(syncObserver, followingMethod).contains("network.calculate"));
        int cachedCheck = optimizer.indexOf("if (cache.publishedOverloadKnown)");
        int fallbackScan = optimizer.indexOf("for (KineticBlockEntity member : network.members.keySet())", cachedCheck);
        assertTrue(cachedCheck >= 0);
        assertTrue(fallbackScan > cachedCheck);
        assertTrue(optimizer.contains("cache.publishedOverloadKnown = false;"));
    }


    @Test
    void networkSizePenaltyUsesCreateSizeIncludingUnloadedMembers() throws IOException {
        String rpmLimit = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/optimizer/NetworkRpmLimit.java"));
        String capacity = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/quota/CreateCapacityRegistry.java"));

        assertTrue(rpmLimit.contains("int physicalSize = network.getSize();"));
        assertTrue(rpmLimit.contains("physicalSize--"));
        assertTrue(rpmLimit.contains("NetworkSizePenalty.rpmLimit(ownerLimit, cached.physicalSize())"));
        assertTrue(capacity.contains("NetworkSizePenalty.capacityLimit(naturalCapacity, network.getSize())"));
        assertFalse(capacity.contains("GearHeartEffects"));
    }

    @Test
    void networkRpmLimitIsAddedThroughTheCreateGoggleInformationCallback() throws IOException {
        String source = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/mixin/KineticBlockEntityMixin.java"));

        assertTrue(source.contains("@Inject(method = \"addToGoggleTooltip\""));
        assertTrue(source.contains("NetworkRpmLimit.limit(self)"));
        assertTrue(source.contains("gui.stressometer.network_rpm_limit"));
    }


    @Test
    void topologyChangesPublishSizeLimitsEvenWhenCapacityAndStressAreUnchanged() throws IOException {
        String optimizer = Files.readString(Path.of(
            "src/main/java/dev/szx/dimensionworks/rpmlimit/optimizer/KineticNetworkOptimizer.java"));

        int pruned = optimizer.indexOf("public static void onMemberPruned(");
        int loaded = optimizer.indexOf("public static void onMemberLoadedSilently(", pruned);
        int topology = optimizer.indexOf("public static void onTopologyChanged(");
        int following = optimizer.indexOf("public static void onMemberPruned(", topology);
        assertTrue(pruned >= 0 && loaded > pruned);
        assertTrue(topology >= 0 && following > topology);
        assertTrue(optimizer.substring(pruned, loaded).contains("PENDING_PUBLICATIONS.add(network)"));
        assertTrue(optimizer.substring(topology, following).contains("PENDING_PUBLICATIONS.add(network)"));
    }

    private static int occurrences(String source, String needle) {
        int count = 0;
        int offset = 0;
        while ((offset = source.indexOf(needle, offset)) >= 0) {
            count++;
            offset += needle.length();
        }
        return count;
    }
}
