package dev.szx.dimensionworks.transfer.dispatch;

import dev.szx.dimensionworks.transfer.compat.PlayerParcel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

public final class DispatchTerminalBlock extends Block {
    private static final VoxelShape BASE = box(0, 0, 0, 16, 2, 16);
    private static final VoxelShape BODY = Shapes.or(
        BASE,
        box(1, 2, 1, 3, 14, 15),
        box(13, 2, 1, 15, 14, 15),
        box(3, 2, 13, 13, 14, 15),
        box(1, 12, 1, 15, 14, 15),
        box(5, 14, 5, 11, 24, 11));

    public DispatchTerminalBlock(Properties properties) {
        super(properties);
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BODY;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return context instanceof EntityCollisionContext entity && entity.getEntity() instanceof Player player
            && PlayerParcel.isPacked(player) ? Shapes.empty() : BODY;
    }

    @Override
    public void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (entity instanceof ServerPlayer player) DispatchController.touch(player, pos);
    }
}
