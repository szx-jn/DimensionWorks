package dev.szx.dimensionworks.rpmlimit;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotResult;

/** Operator command for inspecting Gear Heart reconstruction progress. */
public final class GearHeartCommands {
    private GearHeartCommands() {}

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dw")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("gearheart")
                .then(Commands.literal("status")
                    .then(Commands.argument("player", EntityArgument.player())
                        .executes(context -> showProgress(
                            context.getSource(), EntityArgument.getPlayer(context, "player")))))));
    }

    private static int showProgress(net.minecraft.commands.CommandSourceStack source, ServerPlayer target) {
        ItemStack heart = findHeart(target);
        if (heart.isEmpty()) {
            source.sendFailure(Component.literal(target.getGameProfile().getName() + " 没有装备齿轮之心。"));
            return 0;
        }

        int stage = GearHeartState.repairStage(GearHeartState.getRepairedMask(heart));
        source.sendSuccess(() -> Component.literal("玩家 " + target.getGameProfile().getName()
            + " 的齿轮之心重构进度：" + stage + "/" + GearHeartState.REPAIR_STAGES), false);
        return 1;
    }

    private static ItemStack findHeart(ServerPlayer player) {
        var maybeInventory = CuriosApi.getCuriosInventory(player);
        if (maybeInventory.isEmpty()) {
            return ItemStack.EMPTY;
        }
        for (SlotResult result : maybeInventory.get().findCurios(GearHeartState.SLOT_ID)) {
            if (GearHeartState.isGearHeart(result.stack())) {
                return result.stack();
            }
        }
        return ItemStack.EMPTY;
    }
}
