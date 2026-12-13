package dev.szx.dimensionworks.transfer.territory;

import dev.szx.dimensionworks.transfer.WDKeys;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.dispatch.DispatchBlocks;
import java.util.HashMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.neoforged.fml.ModList;
import net.minecraft.core.registries.BuiltInRegistries;

public final class TransferBlockPolicy {
    public static final TagKey<Block> FORBIDDEN = TagKey.create(Registries.BLOCK,
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "forbidden_transfer_blocks"));
    private static volatile Set<String> deniedNamespaces = AeBlockNamespaces.PACK_ADDONS;
    private static volatile Set<String> allowedNamespaces = Set.of("minecraft", "create", "mekanism");

    private TransferBlockPolicy() {}

    public static void initialize() {
        var allDependencies = new HashMap<String, Set<String>>();
        for (var mod : ModList.get().getMods()) {
            var dependencies = mod.getDependencies().stream()
                .filter(dependency -> dependency.getType() == net.neoforged.neoforgespi.language.IModInfo.DependencyType.REQUIRED
                    || dependency.getType() == net.neoforged.neoforgespi.language.IModInfo.DependencyType.OPTIONAL)
                .toList();
            allDependencies.put(mod.getModId(), dependencies.stream()
                .map(dependency -> dependency.getModId()).collect(Collectors.toSet()));
        }
        Set<String> denied = AeBlockNamespaces.resolve(allDependencies);
        deniedNamespaces = denied;
        allowedNamespaces = TransferAllowedBlockNamespaces.resolve(allDependencies, denied);
    }

    public static boolean inTransfer(Level level) {
        return level.dimension().equals(WDKeys.TRANSFER_LEVEL);
    }

    public static boolean forbidden(BlockState state) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        return id == null || state.is(BlockTags.BEDS) || state.is(FORBIDDEN)
            || deniedNamespaces.contains(id.getNamespace()) || !allowedNamespaces.contains(id.getNamespace());
    }

    public static boolean denyPlacement(BlockPlaceContext context, BlockState state) {
        if (context.getLevel().isClientSide || !inTransfer(context.getLevel()) || !forbidden(state)) return false;
        boolean bed = state.is(BlockTags.BEDS);
        notifyDenied(context.getPlayer(), bed);
        if (bed && !context.getLevel().isClientSide) context.getItemInHand().shrink(1);
        return true;
    }

    public static boolean deniesWrite(Level level, BlockPos pos, BlockState state) {
        if (level.isClientSide || !inTransfer(level) || level.restoringBlockSnapshots
            || !forbidden(state) || level.getBlockState(pos).is(state.getBlock())) return false;
        return !(state.is(DispatchBlocks.TERMINAL.get())
            && level instanceof net.minecraft.server.level.ServerLevel serverLevel
            && TerritorySavedData.get(serverLevel.getServer().overworld()).hasDispatchTerminalAt(pos));
    }

    /** Read Mekanism's saved original block without mutating or consuming the box. */
    public static boolean forbiddenBoxContents(Level level, BlockPos pos) {
        if (!(level.getBlockEntity(pos) instanceof mekanism.common.tile.TileEntityCardboardBox tile)) return false;
        var data = tile.components().get(mekanism.common.registries.MekanismDataComponents.BLOCK_DATA.get());
        return data != null && forbidden(data.blockState());
    }

    public static void notifyDenied(Player player) {
        notifyDenied(player, false);
    }

    private static void notifyDenied(Player player, boolean bed) {
        if (player != null && !player.level().isClientSide) {
            String message = bed
                ? "中转维度禁止放置床，尝试放置的床已被销毁。"
                : "中转维度只允许放置原版、Mekanism、Create 及其附属方块；AE2 及其附属内容禁止放置。";
            player.displayClientMessage(Component.literal(message)
                .withStyle(ChatFormatting.RED), true);
        }
    }
}
