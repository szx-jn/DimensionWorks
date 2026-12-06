package dev.szx.dimensionworks.transfer.elastic;

import de.theidler.create_mobile_packages.items.mobile_packager.MobilePackager;
import de.theidler.create_mobile_packages.items.mobile_packager.PackagerCapabilityProvider;
import de.theidler.create_mobile_packages.items.mobile_packager.ability.PackagerCapability;
import java.util.List;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

public final class TieredPackager extends MobilePackager implements PackagerCapabilityProvider {
    private final PackagerProfile profile;

    public TieredPackager(Properties properties, PackagerProfile profile) {
        super(properties);
        this.profile = profile;
    }

    @Override
    public Set<PackagerCapability> getPackagerCapabilities() {
        return profile.capabilities();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        if (profile == PackagerProfiles.PURPLE) {
            lines.add(Component.translatable("tooltip.dimensionworks_transfer.advanced_packager.1").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("tooltip.dimensionworks_transfer.advanced_packager.2").withStyle(ChatFormatting.GRAY));
        }
    }
}
