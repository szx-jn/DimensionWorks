package dev.szx.dimensionworks.transfer.delivery;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.items.mobile_packager.PackagedSableShip;
import dev.ryanhcode.sable.api.SubLevelAssemblyHelper;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.szx.dimensionworks.transfer.FixtureConnection;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.elastic.PackagerItems;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WDTransfer.MOD_ID)
@PrefixGameTestTemplate(false)
public class ParcelShipGameTests {
    @GameTest(template = "empty")
    public static void realBottledShipIsRestoredAndOnlyFailedCargoReturns(GameTestHelper helper) {
        assertShipDelivery(helper, false);
    }

    @GameTest(template = "empty")
    public static void realBottledShipCanBeReleasedOverheadWithoutALandingSite(GameTestHelper helper) {
        assertShipDelivery(helper, true);
    }

    private static void assertShipDelivery(GameTestHelper helper, boolean overhead) {
        var level = helper.getLevel();
        var container = SubLevelContainer.getContainer(level);
        helper.assertTrue(container != null, "Sable must be loaded in the server fixture");
        List<String> bottleMessages = new ArrayList<>();
        var target = new ServerPlayer(level.getServer(), level,
            new GameProfile(UUID.randomUUID(), "ShipParcelTarget"), ClientInformation.createDefault()) {
            @Override
            public void sendSystemMessage(Component message) {
                bottleMessages.add(message.getString());
            }
        };
        target.connection = new ServerGamePacketListenerImpl(level.getServer(), new FixtureConnection(), target,
            CommonListenerCookie.createInitial(target.getGameProfile(), false));
        target.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 2))));
        helper.setBlock(new BlockPos(2, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(4, 1, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 2, 4), Blocks.OAK_PLANKS);
        BlockPos source = helper.absolutePos(new BlockPos(1, 2, 4));
        var original = SubLevelAssemblyHelper.assembleBlocks(level, source, List.of(source),
            new BoundingBox3i(source.getX(), source.getY(), source.getZ(), source.getX(), source.getY(), source.getZ()));
        original.updateBoundingBox();
        UUID shipId = original.getUniqueId();
        try {
            BlockPos plotCenter = original.getPlot().getCenterBlock();
            var tool = new ItemStack(PackagerItems.ADVANCED_PACKAGER.get());
            target.setItemInHand(InteractionHand.MAIN_HAND, tool);
            var hit = new BlockHitResult(Vec3.atCenterOf(plotCenter), Direction.UP, plotCenter, false);
            helper.assertTrue(tool.getItem().onItemUseFirst(tool, new UseOnContext(target, InteractionHand.MAIN_HAND, hit))
                    .consumesAction(),
                "The real all-capabilities packager must capture the Sable sub-level");
            container.processSubLevelRemovals();
            helper.assertTrue(container.getSubLevel(shipId) == null, "Only the packed bottle may hold the original ship");

            int packedSlot = -1;
            for (int slot = 0; slot < target.getInventory().items.size(); slot++) {
                if (PackageItem.isPackage(target.getInventory().items.get(slot))) {
                    packedSlot = slot;
                    break;
                }
            }
            helper.assertTrue(packedSlot >= 0, "Capture must produce a package");
            var packed = target.getInventory().removeItemNoUpdate(packedSlot);
            ItemStack bottle = PackageItem.getContents(packed).getStackInSlot(0);
            helper.assertTrue(PackagedSableShip.isPackagerBottle(bottle), "Use the actual CMP-produced bottled ship");
            helper.assertTrue(ParcelContentsDelivery.containsLiveCargo(packed)
                && !ParcelContentsDelivery.containsLiveCargo(PackageItem.containing(List.of(new ItemStack(bottle.getItem())))),
                "Only a filled ship bottle should trigger special delivery protection");
            var snapshot = bottle.get(DataComponents.CUSTOM_DATA).copyTag().getCompound("ship");
            helper.assertTrue(!ParcelContentsDelivery.overloaded(PackageItem.containing(List.of(bottle, bottle, bottle)))
                    && ParcelContentsDelivery.overloaded(PackageItem.containing(List.of(bottle, bottle, bottle, bottle))),
                "Three filled ship bottles must be allowed, and four must overload the parcel");

            ItemStack malformed = new ItemStack(bottle.getItem());
            CompoundTag incomplete = new CompoundTag();
            incomplete.put("ship", new CompoundTag());
            malformed.set(DataComponents.CUSTOM_DATA, CustomData.of(incomplete));
            ItemStack box = PackageItem.containing(List.of(bottle, malformed, new ItemStack(Items.DIAMOND, 2)));
            PackageItem.addAddress(box, "@ShipParcelTarget");
            box.set(DataComponents.CUSTOM_NAME, Component.literal("Ship parcel"));

            if (overhead) target.setPos(target.position().add(0, 10, 0));
            ItemStack remainder = ParcelContentsDelivery.deliver(target, box);
            var restored = container.getSubLevel(shipId);
            helper.assertTrue(restored != null && !restored.isRemoved() && restored != original,
                "The bottled ship must reappear as a live Sable sub-level with its original identity, placement "
                    + snapshot.getCompound("pose").getCompound("position") + " / " + snapshot.getCompound("world_bounds")
                    + ", bottle messages " + bottleMessages);
            helper.assertTrue(level.getBlockState(restored.getPlot().getCenterBlock()).is(Blocks.OAK_PLANKS),
                "Ship blocks must survive capture and delivery");
            var location = restored.logicalPose().position();
            var offset = new Vec3(location.x, location.y, location.z).subtract(target.position());
            if (overhead) {
                double expectedY = BlockPos.containing(target.getX(), target.getBoundingBox().maxY + 20, target.getZ()).getY();
                helper.assertTrue(offset.horizontalDistanceSqr() < .001 && Math.abs(restored.boundingBox().minY() - expectedY) < .01,
                    "Without a landing site the ship hull must be restored directly 20 blocks above the recipient's head");
            } else {
                helper.assertTrue(offset.horizontalDistanceSqr() <= 25 && Math.abs(offset.y) <= 1,
                    "The ship must prefer an available site at the recipient's feet");
            }
            helper.assertTrue(target.getInventory().countItem(Items.DIAMOND) == 2
                    && target.getInventory().countItem(bottle.getItem()) == 0,
                "Successful and ordinary cargo must commit without inventory copies of bottles");
            var leftover = PackageItem.getContents(remainder);
            helper.assertTrue(PackageItem.isPackage(remainder)
                    && PackageItem.getAddress(remainder).equals("@ShipParcelTarget")
                    && Component.literal("Ship parcel").equals(remainder.get(DataComponents.CUSTOM_NAME))
                    && ItemStack.matches(leftover.getStackInSlot(0), malformed),
                "Only the invalid bottle returns, with the package address and components intact");
            for (int slot = 1; slot < leftover.getSlots(); slot++) {
                helper.assertTrue(leftover.getStackInSlot(slot).isEmpty(), "Delivered cargo must not reappear in the remainder");
            }
            helper.succeed();
        } finally {
            var active = container.getSubLevel(shipId);
            if (active != null) {
                container.removeSubLevel(active, SubLevelRemovalReason.REMOVED);
                container.processSubLevelRemovals();
            }
            target.discard();
        }
    }
}
