package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.tutorial.TutorialManager;
import dev.szx.dimensionworks.transfer.tutorial.TutorialInputPolicy;
import dev.szx.dimensionworks.transfer.flight.ParcelFlight;
import dev.szx.dimensionworks.transfer.dispatch.DispatchController;
import net.minecraft.world.InteractionHand;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlaceRecipePacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class TutorialConnectionMixin {
    @Shadow public ServerPlayer player;

    @Unique
    private boolean dimensionworks$inputLocked() {
        return TutorialManager.locked(player) || ParcelFlight.active(player) || DispatchController.docked(player)
            || dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController.locksMovement(player);
    }

    @Unique
    private boolean dimensionworks$useInputLocked(InteractionHand hand) {
        boolean otherActionLocked = ParcelFlight.active(player) || DispatchController.docked(player)
            || dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController.locksMovement(player);
        boolean dimensionKeyInHand = TutorialManager.isKey(player.getItemInHand(hand));
        return !TutorialInputPolicy.allowsInputPacket(
            TutorialManager.locked(player), otherActionLocked, hand, dimensionKeyInHand);
    }

    @Unique
    private boolean dimensionworks$entityInteractionLocked() {
        boolean otherActionLocked = ParcelFlight.active(player) || DispatchController.docked(player)
            || dev.szx.dimensionworks.transfer.delivery.ParcelDeliveryController.locksMovement(player);
        boolean dimensionKeyInMainHand = TutorialManager.isKey(player.getMainHandItem());
        return !TutorialInputPolicy.allowsInputPacket(
            TutorialManager.locked(player), otherActionLocked, InteractionHand.MAIN_HAND, dimensionKeyInMainHand);
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"), cancellable = true)
    private void freezeMovement(ServerboundMovePlayerPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handleContainerClick", at = @At("HEAD"), cancellable = true)
    private void freezeInventory(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) { player.containerMenu.sendAllDataToRemote(); ci.cancel(); }
    }

    @Inject(method = "handleContainerButtonClick", at = @At("HEAD"), cancellable = true)
    private void freezeContainerButtons(ServerboundContainerButtonClickPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handlePlaceRecipe", at = @At("HEAD"), cancellable = true)
    private void freezeRecipePlacement(ServerboundPlaceRecipePacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) { player.containerMenu.sendAllDataToRemote(); ci.cancel(); }
    }

    @Inject(method = "handleSetCreativeModeSlot", at = @At("HEAD"), cancellable = true)
    private void freezeCreativeInventory(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handleChatCommand", at = @At("HEAD"), cancellable = true)
    private void freezeCommands(ServerboundChatCommandPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handleSetCarriedItem", at = @At("HEAD"), cancellable = true)
    private void freezeHotbar(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handlePlayerAction", at = @At("HEAD"), cancellable = true)
    private void freezeActions(ServerboundPlayerActionPacket packet, CallbackInfo ci) {
        if (dimensionworks$inputLocked()) ci.cancel();
    }

    @Inject(method = "handleUseItemOn", at = @At("HEAD"), cancellable = true)
    private void freezeBlockUse(ServerboundUseItemOnPacket packet, CallbackInfo ci) {
        if (dimensionworks$useInputLocked(packet.getHand())) ci.cancel();
    }

    @Inject(method = "handleUseItem", at = @At("HEAD"), cancellable = true)
    private void freezeItemUse(ServerboundUseItemPacket packet, CallbackInfo ci) {
        if (dimensionworks$useInputLocked(packet.getHand())) ci.cancel();
    }

    @Inject(method = "handleInteract", at = @At("HEAD"), cancellable = true)
    private void freezeEntityUse(ServerboundInteractPacket packet, CallbackInfo ci) {
        if (dimensionworks$entityInteractionLocked()) ci.cancel();
    }

    @Inject(method = "handlePlayerCommand", at = @At("HEAD"), cancellable = true)
    private void freezeCommands(ServerboundPlayerCommandPacket packet, CallbackInfo ci) {
        if (TutorialManager.locked(player)) ci.cancel();
    }
}

/** The packer's emergency escape input is also an operation, so the tutorial suppresses it. */
@Mixin(targets = "de.theidler.create_mobile_packages.items.mobile_packager.EscapePackedPlayerPacket", remap = false)
@Pseudo
abstract class TutorialPackedEscapeMixin {
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private void dimensionworks$freezeEscape(ServerPlayer player,
            CallbackInfo callback) {
        if (TutorialManager.locked(player)
            || dev.szx.dimensionworks.transfer.flight.ParcelFlight.active(player)
            || dev.szx.dimensionworks.transfer.dispatch.DispatchController.docked(player)) {
            callback.cancel();
        }
    }
}
