package dev.szx.dimensionworks.transfer;

import com.mojang.authlib.GameProfile;
import dev.szx.dimensionworks.transfer.access.TransferAccess;
import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import dev.szx.dimensionworks.transfer.dispatch.AlexCavesDestination;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import dev.szx.dimensionworks.transfer.dispatch.DispatchItems;
import dev.szx.dimensionworks.transfer.dispatch.DispatchLevel;
import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPoint;
import dev.szx.dimensionworks.transfer.returnpoint.ReturnPointSavedData;
import dev.szx.dimensionworks.transfer.territory.SafeLanding;
import dev.szx.dimensionworks.transfer.territory.TerritorySavedData;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.registries.BuiltInRegistries;

/** Opt-in checks with the actual Twilight, Alex cave, Cave Factory and KubeJS release dependencies. */
@GameTestHolder("dimensionworks_alex_dispatch")
@PrefixGameTestTemplate(false)
public final class AlexDispatchGameTests {
    private static final String TEMPLATE = "empty";

    private static ItemStack item(String id) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
        if (stack.isEmpty()) throw new AssertionError("Missing item " + id);
        return stack;
    }

    private static ServerPlayer player(GameTestHelper helper) throws java.io.IOException {
        var server = helper.getLevel().getServer();
        var level = DispatchLevel.getOrLoad(server, WDKeys.TRANSFER_LEVEL);
        var player = new ServerPlayer(server, level, new GameProfile(UUID.randomUUID(), "AlexDispatchTest"), net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new ServerGamePacketListenerImpl(server, new dev.szx.dimensionworks.transfer.FixtureConnection(), player, net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false));
        player.addTag(TransferAccess.UNLOCK_TAG);
        var territory = TerritorySavedData.get(server.overworld()).getOrAssign(player.getUUID());
        DispatchController.ensure(level, territory);
        BlockPos terminal = DispatchController.terminal(territory);
        player.setPos(terminal.getX() + .5, terminal.getY(), terminal.getZ() + .5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(DispatchItems.TWILIGHT_UPGRADE.get(), 2));
        return player;
    }

    private static BlockPos terminal(ServerPlayer player) {
        return DispatchController.terminal(TerritorySavedData.get(player.server.overworld()).get(player.getUUID()));
    }

    private static InteractionResult install(ServerPlayer player, BlockPos pos) {
        return DispatchItems.TWILIGHT_UPGRADE.get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    private static void close(ServerPlayer player) {
        DispatchController.forget(player);
        ReturnPointSavedData.get(player.server.overworld()).remove(player.getUUID());
        PlayerParcel.unpack(player);
        player.discard();
    }

    @GameTest(template = TEMPLATE)
    public static void retiredUpgradeCardIsInertAndNotConsumed(GameTestHelper helper) throws Exception {
        var owner = player(helper);
        try {
            helper.assertTrue(install(owner, terminal(owner)) == InteractionResult.FAIL,
                "Retired card cannot alter terminal access");
            helper.assertTrue(owner.getMainHandItem().getCount() == 2,
                "Retired card remains unconsumed");
        } finally { close(owner); }
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void unregisteredRequestsPreserveParcelAndReturnPoint(GameTestHelper helper) throws Exception {
        var player = player(helper);
        var source = new ReturnPoint(Level.OVERWORLD.location(), 0, 64, 0, 0, 0);
        var returns = ReturnPointSavedData.get(player.server.overworld());
        returns.put(player.getUUID(), source);
        DispatchController.touch(player, terminal(player));
        helper.assertTrue(PlayerParcel.isPacked(player), "Approaching the intake must turn the player into a CMP parcel");
        helper.runAfterDelay(FlightMotion.DOCK + 3, () -> {
            try {
                DispatchController.tick(player);
                helper.assertTrue(DispatchController.docked(player), "Docking must finish before selecting a destination");
                helper.assertTrue(DispatchController.readyToDispatch(player),
                    "Destination screen must be ready by server tick " + player.server.getTickCount());
                helper.assertTrue(!DispatchController.send(player, terminal(player), "missing:dimension"),
                    "An unregistered dimension ID must be rejected");
                helper.assertTrue(player.level().dimension().equals(WDKeys.TRANSFER_LEVEL) && PlayerParcel.isPacked(player)
                    && returns.get(player.getUUID()).orElseThrow().equals(source), "Rejected dispatch must preserve traveller and source");
                var blocked = new EntityTravelToDimensionEvent(player, AlexCavesDestination.MAGNETIC.key());
                NeoForge.EVENT_BUS.post(blocked);
                helper.assertTrue(blocked.isCanceled(), "Cave Factory must still reject unauthorized cave travel");
                player.getPersistentData().putBoolean(AlexCavesDestination.AUTHORIZATION, true);
                player.getPersistentData().remove(AlexCavesDestination.AUTHORIZATION);
            } finally {
                player.getPersistentData().remove(AlexCavesDestination.AUTHORIZATION);
                close(player);
            }
            helper.succeed();
        });
    }

    private static void arrive(GameTestHelper helper, AlexCavesDestination cave) throws Exception {
        var player = player(helper);
        ReturnPointSavedData.get(player.server.overworld()).put(player.getUUID(),
            new ReturnPoint(Level.OVERWORLD.location(), 0, 64, 0, 0, 0));
        DispatchController.touch(player, terminal(player));
        helper.assertTrue(PlayerParcel.isPacked(player), "Approaching the intake must turn the player into a CMP parcel");
        helper.runAfterDelay(FlightMotion.DOCK + 3, () -> {
            DispatchController.tick(player);
            helper.assertTrue(DispatchController.docked(player), "Docking must finish before selecting a destination");
            helper.assertTrue(DispatchController.readyToDispatch(player),
                "Destination screen must be ready by server tick " + player.server.getTickCount());
            helper.assertTrue(player.isAlive() && !player.isSpectator() && !ParcelFlight.active(player),
                "Traveller must be alive and idle before starting the flight");
            helper.assertTrue(DispatchLevel.availableDimensions(player.server).contains(cave.key().location()),
                "Selected Alex cave dimension must be present in the server dimension directory");
            helper.assertTrue(DispatchController.send(player, terminal(player), cave.key().location().toString()),
                "Actual dispatch must reach " + cave.key().location());
            helper.runAfterDelay(FlightMotion.DEPARTURE + 3, () -> {
                try {
                    ParcelFlight.tick(player);
                    helper.assertTrue(player.level().dimension().equals(cave.key()),
                        "Traveller must arrive in " + cave.key().location() + " but was "
                            + player.level().dimension().location() + "; flightActive=" + ParcelFlight.active(player));
                    helper.assertTrue(SafeLanding.safe(player.serverLevel(), player.blockPosition()), "Arrival must have safe support and full player clearance");
                    helper.assertTrue(!PlayerParcel.isPacked(player) && !player.getPersistentData().getBoolean(AlexCavesDestination.AUTHORIZATION)
                        && ReturnPointSavedData.get(player.server.overworld()).get(player.getUUID()).isEmpty(),
                        "Successful dispatch must unpack, clear temporary authorization and consume the source point");
                    ParcelFlight.arrivedClient(player);
                    helper.assertTrue(!ParcelFlight.active(player), "Arrival acknowledgement must clear in-flight state");
                    WDTransfer.LOGGER.info("ALEX_DISPATCH_ARRIVAL: {} at {}", cave.key().location(), player.blockPosition());
                } finally {
                    close(player);
                }
                helper.succeed();
            });
        });
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void magneticArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.MAGNETIC); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void primordialArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.PRIMORDIAL); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void toxicArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.TOXIC); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void abyssalArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.ABYSSAL); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void forlornArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.FORLORN); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void candyArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.CANDY); }
    @GameTest(template = TEMPLATE, timeoutTicks = 600) public static void prismaticArrival(GameTestHelper h) throws Exception { arrive(h, AlexCavesDestination.PRISMATIC); }
}
