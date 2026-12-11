package dev.szx.dimensionworks.airtightheart.compat.ccb;

import dev.szx.dimensionworks.airtightheart.logic.AirtightUpgradePolicy;
import dev.szx.dimensionworks.rpmlimit.api.GearHeartProgressServices;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.ty.createcraftedbeginning.api.canister.CanisterCapabilities;
import net.ty.createcraftedbeginning.api.canister.GasCanisterContainer;
import net.ty.createcraftedbeginning.api.gas.Gas;
import net.ty.createcraftedbeginning.api.gas.GasAction;
import net.ty.createcraftedbeginning.api.gas.GasPressure;
import net.ty.createcraftedbeginning.api.gas.GasStack;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.List;

/** Non-storage natural-air source exposed through CCB's player-wide gas-supply API. */
public final class HeartAirSupply implements GasCanisterContainer {
    public static final ResourceLocation NATURAL_AIR =
        ResourceLocation.fromNamespaceAndPath("createcraftedbeginning", "natural_air");
    private static final HeartAirSupply INSTANCE = new HeartAirSupply();

    private HeartAirSupply() {
    }

    public static List<GasCanisterContainer> forPlayer(Player player) {
        if (GearHeartProgressServices.equippedStage(player) < AirtightUpgradePolicy.HEART_STAGE_FOR_GAS
            || hasUsableGasSource(player)) {
            return List.of();
        }
        return List.of(INSTANCE);
    }

    private static boolean hasUsableGasSource(Player player) {
        // 玩家身上已有可供装备使用的气体时，让真实气罐独占供气。
        if (hasUsableGasSource(player.getOffhandItem())) return true;
        for (ItemStack armor : player.getArmorSlots()) {
            if (hasUsableGasSource(armor)) return true;
        }

        var curios = CuriosApi.getCuriosInventory(player).orElse(null);
        if (curios != null) {
            for (var slotHandler : curios.getCurios().values()) {
                var stacks = slotHandler.getStacks();
                var activeSlots = slotHandler.getActiveStates();
                for (int slot = 0; slot < stacks.getSlots(); slot++) {
                    if (slot < activeSlots.size() && activeSlots.get(slot)
                        && hasUsableGasSource(stacks.getStackInSlot(slot))) {
                        return true;
                    }
                }
            }
        }

        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (hasUsableGasSource(inventory.getItem(slot))) return true;
        }
        return false;
    }

    private static boolean hasUsableGasSource(ItemStack stack) {
        if (stack.isEmpty()) return false;
        GasCanisterContainer container = stack.getCapability(CanisterCapabilities.ITEM);
        if (container == null) return false;

        for (int tank = 0; tank < container.getTanks(); tank++) {
            GasStack gas = container.getGasInTank(tank);
            if (!gas.isEmpty() && gas.getGasType().isUsableInEquipment()) return true;
        }
        return false;
    }

    @Override
    public boolean isEmpty() {
        return false;
    }

    @Override
    public boolean isFull() {
        return true;
    }

    @Override
    public boolean isGasValid(int tank, GasStack stack) {
        return tank == 0 && !stack.isEmpty()
            && NATURAL_AIR.equals(stack.getGasType().getResourceLocation());
    }

    @Override
    public GasStack drain(int tank, GasStack resource, GasAction action) {
        return isGasValid(tank, resource) ? gas(resource.getAmount()) : GasStack.EMPTY;
    }

    @Override
    public GasStack drain(int tank, long maxDrain, GasAction action) {
        return tank == 0 && maxDrain > 0 ? gas(maxDrain) : GasStack.EMPTY;
    }

    @Override
    public GasStack getGasInTank(int tank) {
        return tank == 0 ? gas(Long.MAX_VALUE) : GasStack.EMPTY;
    }

    @Override
    public int getPriority() {
        return Integer.MIN_VALUE;
    }

    @Override
    public int getTanks() {
        return 1;
    }

    @Override
    public ItemStack getContainer() {
        return ItemStack.EMPTY;
    }

    @Override
    public List<ItemStack> createVirtualItems() {
        return List.of();
    }

    @Override
    public InjectionMode getInjectionMode() {
        return InjectionMode.DENY;
    }

    @Override
    public long fill(int tank, GasStack resource, GasAction action) {
        return 0;
    }

    @Override
    public long getTankVolume(int tank) {
        return Long.MAX_VALUE;
    }

    @Override
    public long getTankMaxPressurePa(int tank) {
        return GasPressure.REFERENCE_PRESSURE_PA;
    }

    @Override
    public long getTankPressurePa(int tank) {
        return GasPressure.REFERENCE_PRESSURE_PA;
    }

    @Override
    public long getTankMaxAmount(int tank) {
        return Long.MAX_VALUE;
    }

    @Override
    public void save() {
        // Virtual supply has no mutable inventory, tank, or world data to save.
    }

    private GasStack gas(long amount) {
        Gas air = Gas.findById(NATURAL_AIR);
        if (air.isEmpty()) {
            throw new IllegalStateException("CCB natural_air is not registered");
        }
        return new GasStack(air, amount);
    }
}
