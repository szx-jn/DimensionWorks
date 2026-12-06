package dev.szx.dimensionworks.transfer;

import com.simibubi.create.content.logistics.box.PackageItem;
import de.theidler.create_mobile_packages.index.CMPItems;
import de.theidler.create_mobile_packages.items.mobile_packager.MobilePackagerEditMenu;
import de.theidler.create_mobile_packages.items.mobile_packager.MobilePackagerMenu;
import de.theidler.create_mobile_packages.items.mobile_packager.PackedMobSpawnEgg;
import dev.szx.dimensionworks.transfer.elastic.PackagerItems;
import java.util.List;
import java.util.function.Supplier;
import mekanism.common.registries.MekanismBlocks;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Exercises native client input and integrated-server synchronization for all four tiers. */
@EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class PackagerClientCheck {
    private static final List<Supplier<ItemStack>> TOOLS = List.of(CMPItems.MOBILE_PACKAGER::asStack,
        () -> PackagerItems.PACKAGER.get().getDefaultInstance(),
        () -> PackagerItems.BLOCK_PACKAGER.get().getDefaultInstance(),
        () -> PackagerItems.ADVANCED_PACKAGER.get().getDefaultInstance());
    private static int index;
    private static int stage;
    private static int ticks;
    private static int waitTicks;
    private static long started;
    private static BlockPos targetBlock;
    private static volatile int targetEntity;

    private PackagerClientCheck() {}

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("dimensionworks.packagerClientCheck") || stage == 7) return;
        Minecraft mc = Minecraft.getInstance();
        if (started == 0) started = System.nanoTime();
        if (System.nanoTime() - started > 120_000_000_000L)
            throw new AssertionError("Packager client check timed out at input " + index + ", stage " + stage);
        var server = mc.getSingleplayerServer();
        if (mc.player == null || server == null || mc.getOverlay() != null) return;
        if (index == TOOLS.size() * 4) {
            checkPacking(mc);
            return;
        }
        var stack = TOOLS.get(index / 2 % TOOLS.size()).get();
        boolean offhand = index >= TOOLS.size() * 2;
        var hand = offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean sneak = index % 2 != 0;
        if (stage == 0) {
            if (++ticks < 10 || mc.screen != null) return;
            var uuid = mc.player.getUUID();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                player.setItemInHand(InteractionHand.MAIN_HAND, offhand ? ItemStack.EMPTY : stack);
                player.setItemInHand(InteractionHand.OFF_HAND, offhand ? stack : ItemStack.EMPTY);
                player.inventoryMenu.broadcastChanges();
            });
            mc.options.keyShift.setDown(sneak);
            ticks = 0;
            stage = 1;
        } else if (stage == 1 && mc.player.getItemInHand(hand).is(stack.getItem())
            && (!offhand || mc.player.getMainHandItem().isEmpty())) {
            if (++ticks < 5) return;
            mc.hitResult = BlockHitResult.miss(mc.player.getEyePosition(), Direction.UP, BlockPos.ZERO);
            KeyMapping.click(mc.options.keyUse.getKey());
            ticks = 0;
            stage = 2;
        } else if (stage == 2) {
            boolean open = sneak ? mc.player.containerMenu instanceof MobilePackagerMenu
                : mc.player.containerMenu instanceof MobilePackagerEditMenu;
            if (!open) {
                if (ticks > 0)
                    throw new AssertionError("Menu closed after native use of " + stack + ", hand=" + hand + ", sneak=" + sneak);
                if (++waitTicks >= 40)
                    throw new AssertionError("No persistent menu after native use of " + stack + ", hand=" + hand + ", sneak=" + sneak);
                return;
            }
            if (++ticks < 5) return;
            mc.player.closeContainer();
            mc.options.keyShift.setDown(false);
            index++;
            stage = 0;
            ticks = 0;
            waitTicks = 0;
        }
    }

    private static void checkPacking(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        var uuid = mc.player.getUUID();
        if (stage == 0 && ++ticks >= 10) {
            targetBlock = mc.player.blockPosition().offset(0, 0, 2);
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                player.serverLevel().setBlockAndUpdate(targetBlock, Blocks.DIRT.defaultBlockState());
                player.setItemInHand(InteractionHand.MAIN_HAND, PackagerItems.BLOCK_PACKAGER.get().getDefaultInstance());
                player.inventoryMenu.broadcastChanges();
            });
            stage = 3;
        } else if (stage == 3 && mc.player.getMainHandItem().is(PackagerItems.BLOCK_PACKAGER.get())
            && mc.level.getBlockState(targetBlock).is(Blocks.DIRT)) {
            useOn(mc, new BlockHitResult(Vec3.atCenterOf(targetBlock).add(0, 0, -.5), Direction.NORTH, targetBlock, false));
            ticks = 0;
            stage = 4;
        } else if (stage == 4) {
            if (!mc.level.getBlockState(targetBlock).is(MekanismBlocks.CARDBOARD_BOX.get())) {
                if (++ticks >= 40) throw new AssertionError("Block packing did not reach the integrated server");
                return;
            }
            server.execute(() -> {
                var player = server.getPlayerList().getPlayer(uuid);
                var cow = EntityType.COW.create(player.serverLevel());
                cow.setNoAi(true);
                cow.setPos(player.getX() + 2, player.getY(), player.getZ());
                player.serverLevel().addFreshEntity(cow);
                targetEntity = cow.getId();
                player.setItemInHand(InteractionHand.MAIN_HAND, PackagerItems.PACKAGER.get().getDefaultInstance());
                player.inventoryMenu.broadcastChanges();
            });
            stage = 5;
        } else if (stage == 5 && mc.player.getMainHandItem().is(PackagerItems.PACKAGER.get())
            && mc.level.getEntity(targetEntity) != null) {
            useOn(mc, new EntityHitResult(mc.level.getEntity(targetEntity)));
            ticks = 0;
            stage = 6;
        } else if (stage == 6) {
            boolean packaged = mc.player.getInventory().items.stream().filter(PackageItem::isPackage).anyMatch(box -> {
                var egg = PackageItem.getContents(box).getStackInSlot(0);
                return egg.getItem() instanceof PackedMobSpawnEgg packed && packed.getType(egg) == EntityType.COW;
            });
            if (mc.level.getEntity(targetEntity) != null || !packaged) {
                if (++ticks >= 40) throw new AssertionError("Entity packing did not reach the integrated server");
                return;
            }
            WDTransfer.LOGGER.info("PACKAGER_CLIENT_CHECK_PASS: four tiers, both hands and menus, block packing and entity packing");
            stage = 7;
            mc.stop();
        }
    }

    private static void useOn(Minecraft mc, HitResult target) {
        mc.hitResult = target;
        try {
            var use = Minecraft.class.getDeclaredMethod("startUseItem");
            use.setAccessible(true);
            use.invoke(mc);
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("Cannot invoke the native right-click entry", exception);
        }
    }
}
