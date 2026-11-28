package dev.szx.dimensionworks.transfer.client;

import dev.szx.dimensionworks.transfer.flight.FlightMotion;
import dev.szx.dimensionworks.transfer.network.TransferNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import dev.szx.dimensionworks.transfer.dispatch.DispatchScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;

/** Client-only camera and beam animation; authoritative player movement stays server-side. */
@EventBusSubscriber(modid = "dimensionworks_transfer", value = Dist.CLIENT)
public final class TransitSequence {
    private enum Phase { IDLE, CABIN, FLIGHT, LANDING }
    private static Phase phase = Phase.IDLE;
    private static int ticks;
    private static int color = 0x59C9FF;
    private static Vec3 emitter = Vec3.ZERO;
    private static Vec3 arrival;

    private TransitSequence() {}

    public static void cabin(BlockPos terminal, Vec3 start) {
        phase = Phase.CABIN;
        ticks = 0;
        arrival = null;
    }

    public static void flight(int rgb, Vec3 origin) {
        phase = Phase.FLIGHT;
        ticks = 0;
        color = rgb & 0xFFFFFF;
        emitter = origin;
        arrival = null;
        DispatchScreen.beginCinematicClose();
    }

    public static void markArrival(Vec3 position) {
        arrival = position;
    }

    public static void beginLanding(Vec3 position) {
        if (phase == Phase.FLIGHT) {
            phase = Phase.LANDING;
            ticks = 0;
            arrival = position;
        }
    }

    public static boolean flightActive() {
        return phase == Phase.FLIGHT;
    }

    public static boolean landingActive() {
        return phase == Phase.LANDING;
    }

    public static int landingTicks() {
        return ticks;
    }

    public static Vec3 arrival() {
        return arrival;
    }

    public static CameraFrame cameraFrame(float partialTick) {
        if (phase == Phase.FLIGHT) {
            double fraction = FlightMotion.progress(ticks + partialTick - FlightMotion.CHARGE, FlightMotion.ASCENT);
            double height = FlightMotion.HEIGHT * FlightMotion.accelerate(fraction);
            float pitch = (float) (-78 * FlightMotion.smooth(fraction)
                - 18 * FlightMotion.progress(ticks + partialTick, FlightMotion.CHARGE));
            return new CameraFrame(new Vec3(emitter.x, emitter.y + height, emitter.z), pitch, true);
        }
        if (phase == Phase.LANDING && arrival != null) {
            double fraction = FlightMotion.progress(ticks + partialTick, FlightMotion.DESCENT);
            double height = FlightMotion.HEIGHT * (1 - FlightMotion.accelerate(fraction));
            float pitch = (float) (78 * FlightMotion.smooth(1 - fraction));
            return new CameraFrame(null, pitch, false, height);
        }
        if (phase == Phase.CABIN) {
            float fraction = (float) FlightMotion.progress(ticks + partialTick, FlightMotion.DOCK);
            return new CameraFrame(null, -5 * (float) FlightMotion.smooth(fraction), false, 0);
        }
        return null;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (phase == Phase.CABIN && ++ticks >= FlightMotion.DOCK + 2) {
            phase = Phase.IDLE;
            ticks = 0;
        } else if (phase == Phase.FLIGHT) {
            ticks = Math.min(ticks + 1, FlightMotion.DEPARTURE + 1);
        } else if (phase == Phase.LANDING) {
            ticks++;
        }
    }

    @SubscribeEvent
    public static void render(RenderGuiEvent.Post event) {
        if (phase == Phase.FLIGHT) {
            int black = (int) (255 * FlightMotion.fadeToBlack(ticks));
            renderBeam(event.getGuiGraphics(), black);
        }
    }

    @SubscribeEvent
    public static void hidePackedPlayer(RenderPlayerEvent.Pre event) {
        if ((phase == Phase.FLIGHT || phase == Phase.LANDING)
            && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true);
        }
    }

    public static void renderBeam(GuiGraphics graphics, int overlayAlpha) {
        if (phase != Phase.FLIGHT && phase != Phase.LANDING) return;
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int x = width / 2;
        double progress = phase == Phase.FLIGHT
            ? FlightMotion.progress(ticks - FlightMotion.CHARGE, FlightMotion.ASCENT)
            : FlightMotion.progress(ticks, FlightMotion.DESCENT);
        double fade = phase == Phase.FLIGHT
            ? 1 - FlightMotion.progress(ticks - FlightMotion.DEPARTURE + 8, 8)
            : 1 - FlightMotion.progress(ticks - FlightMotion.DESCENT, FlightMotion.SETTLE);
        int orbY = height / 2;
        int tailLength = Math.max(4, (int) ((phase == Phase.FLIGHT ? progress : 1 - progress) * height * .72));
        int direction = phase == Phase.FLIGHT ? 1 : -1;
        for (int segment = 0; segment < 20; segment++) {
            double portion = segment / 20.0;
            int y1 = orbY + direction * (int) (tailLength * portion);
            int y2 = orbY + direction * (int) (tailLength * (portion + .05));
            int alpha = (int) (175 * (1 - portion) * fade);
            graphics.fill(x - 2, Math.min(y1, y2), x + 3, Math.max(y1, y2) + 1, alpha << 24 | color);
        }
        int orbAlpha = (int) (255 * fade);
        int glowAlpha = Math.min(110, orbAlpha / 2);
        graphics.fill(x - 8, orbY - 8, x + 9, orbY + 9, glowAlpha << 24 | color);
        graphics.fill(x - 4, orbY - 4, x + 5, orbY + 5, orbAlpha << 24 | color);
        graphics.fill(x - 2, orbY - 2, x + 3, orbY + 3, 0xFFFFFFFF);
        if (overlayAlpha > 0) {
            graphics.fill(0, 0, width, height, overlayAlpha << 24);
        }
    }

    public static void finish() {
        if (phase == Phase.LANDING) TransferNetwork.flightFinished();
        phase = Phase.IDLE;
        ticks = 0;
        arrival = null;
        emitter = Vec3.ZERO;
    }

    public static void cancel() {
        phase = Phase.IDLE;
        ticks = 0;
        arrival = null;
        emitter = Vec3.ZERO;
    }

    public record CameraFrame(Vec3 absolutePosition, float pitch, boolean absolute, double verticalOffset) {
        public CameraFrame(Vec3 position, float pitch, boolean absolute) {
            this(position, pitch, absolute, 0);
        }
    }
}
