package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.WDTransfer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

@net.neoforged.fml.common.EventBusSubscriber(modid = WDTransfer.MOD_ID, value = Dist.CLIENT)
public final class TutorialOverlay {
    private static final Component TITLE =
        Component.translatable("message.dimensionworks_transfer.tutorial_title").withStyle(ChatFormatting.WHITE);
    private static final Component ACTION =
        Component.translatable("message.dimensionworks_transfer.tutorial_action").withStyle(ChatFormatting.WHITE);
    private static boolean locked;
    private TutorialOverlay() {}
    public static void setLocked(boolean value) { locked = value; }
    public static boolean isLocked() { return locked; }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        if (!locked || Minecraft.getInstance().player == null) return;
        GuiGraphics g = event.getGuiGraphics();
        int width = g.guiWidth(), height = g.guiHeight();
        g.fill(width/2-126,height/2-33,width/2+126,height/2+38,0xD0142535);
        g.fill(width/2-127,height/2-34,width/2+127,height/2-31,0xFF55D7F0);
        g.fill(width/2-127,height/2+37,width/2+127,height/2+39,0xFF55D7F0);
        g.drawCenteredString(Minecraft.getInstance().font, TITLE, width/2, height/2-18, 0xFFFFFFFF);
        g.drawCenteredString(Minecraft.getInstance().font, ACTION, width/2, height/2+7, 0xFFBFFFEF);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        setLocked(false);
        dev.szx.dimensionworks.transfer.dispatch.DispatchScreen.tutorial(false);
    }
}
