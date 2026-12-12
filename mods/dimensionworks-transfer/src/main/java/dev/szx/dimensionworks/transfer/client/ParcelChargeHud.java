package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.szx.dimensionworks.transfer.delivery.ParcelThrowRules;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

final class ParcelChargeHud {
    private static final int POWER_CELLS = 6;
    private static final int SURGE_CELLS = 3;
    private static final int HOTBAR_HEIGHT = 22;
    private static final int HOTBAR_GAP = 20;
    private static final int GAUGE_HALF_HEIGHT = 11;
    private static final int RIBBON_STEPS = 8;
    private static final float TAU = 2 * Mth.PI;

    private ParcelChargeHud() {}

    static void render(GuiGraphics graphics, float age, int statusStackHeight) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        // The status cursor is one 10px row past the topmost icon; leave 3px above it.
        int bottomOffset = Math.max(HOTBAR_HEIGHT + HOTBAR_GAP, statusStackHeight - 10 + 3);
        if (width < 120 || height < bottomOffset + 2 * GAUGE_HALF_HEIGHT) return;
        float power = Mth.clamp(age / ParcelThrowRules.FULL, 0, 1);
        float surge = Mth.clamp((age - ParcelThrowRules.FULL)
            / (ParcelThrowRules.OVERCHARGE - ParcelThrowRules.FULL), 0, 1);
        var buffers = graphics.bufferSource();
        RenderType layer = RenderType.guiOverlay();
        VertexConsumer vertices = buffers.getBuffer(layer);
        if (surge > 0) drawOverflow(graphics, vertices, width, height, smooth(surge), age, false);
        drawGauge(new Mesh(vertices, graphics.pose().last().pose()), width, height - bottomOffset - GAUGE_HALF_HEIGHT,
            power, surge, age, false);
        buffers.endBatch(layer);
    }

    static void renderElastic(GuiGraphics graphics, float age, int statusStackHeight) {
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        int bottomOffset = Math.max(HOTBAR_HEIGHT + HOTBAR_GAP, statusStackHeight - 10 + 3);
        if (width < 120 || height < bottomOffset + 2 * GAUGE_HALF_HEIGHT) return;
        float power = Mth.clamp(age / dev.szx.dimensionworks.transfer.elastic.ElasticCharge.POWER_TICKS, 0, 1);
        float surge = Mth.clamp((age - dev.szx.dimensionworks.transfer.elastic.ElasticCharge.POWER_TICKS)
            / (dev.szx.dimensionworks.transfer.elastic.ElasticCharge.FULL_TICKS
                - dev.szx.dimensionworks.transfer.elastic.ElasticCharge.POWER_TICKS), 0, 1);
        var buffers = graphics.bufferSource();
        RenderType layer = RenderType.guiOverlay();
        VertexConsumer vertices = buffers.getBuffer(layer);
        if (surge > 0) drawElasticSurge(graphics, vertices, width,
            height - bottomOffset - GAUGE_HALF_HEIGHT, Math.min(68, width * .23f), surge, age);
        drawGauge(new Mesh(vertices, graphics.pose().last().pose()), width,
            height - bottomOffset - GAUGE_HALF_HEIGHT, power, surge, age, true);
        buffers.endBatch(layer);
    }

    private static void drawGauge(Mesh mesh, int width, float y, float power, float surge, float age,
                                  boolean elastic) {
        float center = width * .5f;
        float half = Math.min(68, width * .23f);
        float left = center - half;
        float right = center + half;
        float first = left + 18;
        float stride = (right - first - 12) / (POWER_CELLS + SURGE_CELLS);
        float joint = first + POWER_CELLS * stride;
        boolean overcharged = surge >= 1;

        mesh.bevel(left - 2, right + 2, y, 9, 8, 0xB0150D13, 0x8010070B);
        if (surge > 0 || elastic && power > 0) {
            float energy = elastic ? Math.max(power * .42f, surge) : surge;
            int glow = tint(elastic ? 0x79CF59 : 0xFF5934,
                energy * (.37f + .08f * Mth.sin(age * .24f)));
            mesh.bevel(left - 5, right + 5, y, GAUGE_HALF_HEIGHT, 11, glow,
                elastic ? 0x0D79CF59 : 0x0DFF361F);
        }
        mesh.bevel(left, right, y, 7, 6,
            elastic ? 0xFFB4D98A : overcharged ? 0xFFFFB38D : 0xFFA78164,
            elastic ? 0xFF456842 : 0xFF4A3542);
        mesh.bevel(left + 1, right - 1, y, 6, 5,
            elastic ? 0xF42D3D31 : 0xF42D252D, elastic ? 0xFA17211B : 0xFA13131C);

        for (int i = 0; i < POWER_CELLS + SURGE_CELLS; i++) {
            boolean hot = i >= POWER_CELLS;
            float filled = Mth.clamp(hot ? surge * SURGE_CELLS - (i - POWER_CELLS) : power * POWER_CELLS - i, 0, 1);
            float x = first + i * stride;
            float length = stride - 2;
            float cellHeight = hot ? 3.5f : 3;
            int emptyTop = elastic ? (i % 2 == 0 ? 0xFF344A34 : 0xFF3C5238)
                : hot ? 0xFF5B3036 : 0xFF4D4140;
            mesh.cell(x, y, length, cellHeight, emptyTop, elastic ? 0xFF19261E : 0xFF29212B);
            if (filled > 0) {
                int top = elastic ? 0xFFE4FFC6 : hot ? overcharged ? 0xFFFFE0AB : 0xFFFF9C79 : 0xFFFFE4A6;
                int bottom = elastic ? 0xFF61B64A : hot ? 0xFFFF5137 : 0xFFC88B4C;
                mesh.cell(x, y, length * filled, cellHeight, top, bottom);
            }
        }

        // The two latches close at distinct thresholds, so progress is legible by silhouette too.
        drawLatch(mesh, joint - 1, y, power >= 1, elastic ? 0xFFDAF6B0 : 0xFFFFDF98);
        drawLatch(mesh, right - 6, y, overcharged,
            elastic ? 0xFF9CF074 : 0xFFFFAE84);
        mesh.diamond(left + 9, y, 5, 4.5f, elastic ? 0xFF9BCB6C : 0xFFF0BB82,
            elastic ? 0xFF365B39 : 0xFF694444);
        mesh.diamond(left + 9, y, 3.5f, 3, elastic ? 0xFF1C2A20 : 0xFF2D242D, 0xFF17131A);
        if (power > 0) mesh.diamond(left + 9, y, 2.8f * power, 2.4f * power,
            elastic ? 0xFFF0FFD9 : overcharged ? 0xFFFFF2CC : 0xFFFFD89C,
            elastic ? 0xFF60BC48 : surge > 0 ? 0xFFFF6544 : 0xFFE0A262);
    }

    private static void drawLatch(Mesh mesh, float x, float y, boolean closed, int color) {
        int tip = closed ? color : 0xFFA58370;
        float inner = closed ? 3.7f : 7f;
        mesh.quad(x - 3, y - 9, x, y - inner, x + 3, y - 9, x, y - 10.5f, tip, tip);
        mesh.quad(x + 3, y + 9, x, y + inner, x - 3, y + 9, x, y + 10.5f, tip, tip);
    }

    private static void drawOverflow(GuiGraphics graphics, VertexConsumer vertices, int width, int height,
                                     float surge, float age, boolean elastic) {
        float depth = Mth.clamp(Math.min(width, height) * .098f, 12, 32);
        float sinceFull = Math.max(0, age - ParcelThrowRules.OVERCHARGE);
        float wave = .84f + .10f * Mth.sin(age * .23f)
            + .14f * Mth.sin(Mth.PI * Mth.clamp(sinceFull / 15, 0, 1));
        var poses = graphics.pose();
        // All four edges share local coordinates: along the edge, then inward into the world view.
        for (int edge = 0; edge < 4; edge++) {
            float span = (edge & 1) == 0 ? width : height;
            poses.pushPose();
            poses.translate(edge == 1 || edge == 2 ? width : 0, edge >= 2 ? height : 0, 0);
            if (edge != 0) poses.mulPose(Axis.ZP.rotationDegrees(edge * 90));
            var mesh = new Mesh(vertices, poses.last().pose());
            if (edge == 2) {
                // Leave the quickbar, hearts, and food region untouched.
                float open = span * .5f - 112;
                if (open >= 8) {
                    drawEdge(mesh, 0, open, depth, surge * wave, age, 4.6f, elastic);
                    drawEdge(mesh, span - open, span, depth, surge * wave, age, 6.5f, elastic);
                }
            } else {
                drawEdge(mesh, 0, span, depth, surge * wave, age, edge * 2.3f, elastic);
            }
            poses.popPose();
        }
    }

    /** Three nested channels sit around the gauge instead of covering the world view. */
    private static void drawElasticSurge(GuiGraphics graphics, VertexConsumer vertices, int width, float centerY,
                                         float halfWidth, float surge, float age) {
        float strength = smooth(surge);
        float pulse = .82f + .18f * Mth.sin(age * .31f);
        float centerX = width * .5f;
        float radiusX = halfWidth + 8 + 3 * Mth.sin(age * .17f);
        float radiusY = 14 + 3 * Mth.sin(age * .21f);
        float length = 6 + 10 * strength;
        var mesh = new Mesh(vertices, graphics.pose().last().pose());
        int points = 32;
        for (int ring = 0; ring < 3; ring++) {
            float rotation = age * (.009f + ring * .004f) * (ring == 1 ? -1 : 1);
            for (int point = 0; point < points; point++) {
                double angle = Math.PI * 2 * point / points + rotation;
                float wobble = Mth.sin((float) angle * 5 + age * .13f + ring) * 2.2f;
                float x = centerX + (float) Math.cos(angle) * (radiusX + wobble - ring * 3);
                float y = centerY + (float) Math.sin(angle) * (radiusY + wobble * .42f - ring * 2);
                float tangentX = (float) -Math.sin(angle);
                float tangentY = (float) Math.cos(angle);
                float normalX = (float) Math.cos(angle);
                float normalY = (float) Math.sin(angle);
                float widthAlong = 1.2f + strength * 1.1f;
                float pulseLength = length * (.54f + .46f * Mth.sin(age * .11f + point * .72f + ring));
                float alpha = strength * pulse * (ring == 0 ? .24f : ring == 1 ? .38f : .56f);
                int core = tint(ring == 1 ? 0xB9F8A1 : 0x79CF59, alpha);
                int rim = tint(0xDFFFCB, alpha * .42f);
                float endX = x + normalX * pulseLength;
                float endY = y + normalY * pulseLength;
                mesh.quad(x - tangentX * widthAlong, y - tangentY * widthAlong,
                    x + tangentX * widthAlong, y + tangentY * widthAlong,
                    endX + tangentX * .12f, endY + tangentY * .12f,
                    endX - tangentX * .12f, endY - tangentY * .12f,
                    rim, core, core, rim);
                if ((point + ring) % 4 == 0) {
                    float spark = Mth.sin(age * .2f + point + ring * 3) * .5f + .5f;
                    mesh.diamond(x + normalX * pulseLength * .58f, y + normalY * pulseLength * .58f,
                        .8f + spark * 1.6f, 2 + spark * 2.4f,
                        tint(0xF0FFD8, alpha * (0.35f + .65f * spark)),
                        tint(0x86E66C, alpha * .4f));
                }
            }
        }
        drawElasticGaugeCorners(mesh, centerX, centerY, halfWidth, strength, age);
    }

    private static void drawElasticGaugeCorners(Mesh mesh, float centerX, float centerY, float halfWidth,
                                                float strength, float age) {
        int color = tint(0xA8EC82, strength * (.34f + .16f * Mth.sin(age * .27f)));
        int bright = tint(0xECFFD4, strength * (.32f + .2f * Mth.sin(age * .27f + 1.2f)));
        for (int corner = 0; corner < 4; corner++) {
            float sx = (corner & 1) == 0 ? -1 : 1;
            float sy = (corner & 2) == 0 ? -1 : 1;
            float x = centerX + sx * (halfWidth + 9);
            float y = centerY + sy * 13;
            mesh.quad(x, y, x - sx * 10, y, x - sx * 10, y + sy * 1.5f, x, y + sy * 1.5f,
                bright, color);
            mesh.quad(x, y, x, y - sy * 7, x - sx * 1.5f, y - sy * 7, x - sx * 1.5f, y,
                bright, color);
            for (int mark = 0; mark < 3; mark++) {
                float phase = age * .1f + mark * 1.6f + corner * 2.1f;
                float offset = 3 + mark * 4;
                float alpha = strength * (.18f + .24f * (.5f + .5f * Mth.sin(phase)));
                mesh.diamond(x + sx * offset, y + sy * offset, 1.2f, 2.4f,
                    tint(0xEDFFD7, alpha), tint(0x74C654, alpha * .55f));
            }
        }
    }

    private static void drawEdge(Mesh mesh, float start, float finish, float depth, float strength,
                                 float age, float seed, boolean elastic) {
        int accent = elastic ? 0x79CF59 : 0xB62532;
        mesh.quad(start, 0, start, depth, finish, depth, finish, 0,
            tint(accent, .53f * strength), elastic ? 0x0079CF59 : 0x00E73D32);
        int count = Mth.clamp(Math.round((finish - start) / 40), 2, 12);
        float spacing = (finish - start) / count;
        for (int i = 0; i < count; i++) {
            float phase = seed + i * 2.4f + age * (.18f + i % 3 * .025f);
            float flow = Mth.sin(phase);
            float origin = start + (i + .47f + flow * .21f) * spacing;
            float length = depth * (.48f + .28f * strength) * (1.02f + .34f * flow);
            float drift = spacing * (.28f + .14f * Mth.sin(phase * .67f));
            float girth = spacing * (.16f + .045f * flow);
            if ((i & 1) == 0) drift = -drift;
            drawRibbon(mesh, origin, length, drift, girth, strength, phase, elastic);

            float travel = phase / TAU - Mth.floor(phase / TAU);
            float glint = Mth.sin(travel * Mth.PI) * strength;
            float sparkX = origin + drift * travel * 1.1f;
            float sparkY = length * (.22f + travel * .96f);
            mesh.diamond(sparkX, sparkY, .8f + .65f * glint, 1.6f + 1.3f * glint,
                tint(elastic ? 0xE8FFD5 : 0xFFDC9D, glint * .8f),
                tint(elastic ? 0x8FD86A : 0xFA4B44, glint * .2f));
        }
    }

    private static void drawRibbon(Mesh mesh, float origin, float length, float drift, float girth,
                                   float strength, float phase, boolean elastic) {
        float previousX = origin;
        float previousWidth = girth;
        int previousCore = tint(elastic ? 0x96E878 : 0xF45043, strength * .58f);
        float previousY = 0;
        int rim = 0x00FF503D;
        for (int step = 1; step <= RIBBON_STEPS; step++) {
            float t = step / (float) RIBBON_STEPS;
            float y = length * t;
            float x = origin + drift * smooth(t) + Mth.sin(phase - t * 4) * girth * 2 * t * (1 - t);
            float width = .12f + girth * (1 - t) * (1 - .7f * t);
            float opacity = strength * (1 - t) * (.58f + .31f * Mth.sin(t * Mth.PI));
            int core = tint(elastic ? (t > .28f ? 0xA4D77A : 0xE5FFD0)
                : (t > .28f ? 0xFFA575 : 0xFF614B), opacity);
            mesh.quad(previousX - previousWidth, previousY, x - width, y, x, y, previousX, previousY,
                rim, rim, core, previousCore);
            mesh.quad(previousX, previousY, x, y, x + width, y, previousX + previousWidth, previousY,
                previousCore, core, rim, rim);
            previousX = x;
            previousY = y;
            previousWidth = width;
            previousCore = core;
        }
    }

    private static float smooth(float t) { return t * t * (3 - 2 * t); }

    private static int tint(int color, float opacity) {
        return Math.round(Mth.clamp(opacity, 0, 1) * 255) << 24 | color;
    }

    private record Mesh(VertexConsumer vertices, Matrix4f pose) {
        private void vertex(float x, float y, int color) {
            vertices.addVertex(pose, x, y, 0).setColor(color);
        }

        private void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                          int a, int b, int c, int d) {
            vertex(ax, ay, a);
            vertex(bx, by, b);
            vertex(cx, cy, c);
            vertex(dx, dy, d);
        }

        private void quad(float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy,
                          int top, int bottom) {
            quad(ax, ay, bx, by, cx, cy, dx, dy, top, bottom, bottom, top);
        }

        private void diamond(float x, float y, float w, float h, int top, int bottom) {
            quad(x, y - h, x - w, y, x, y + h, x + w, y, top, top, bottom, top);
        }

        private void cell(float x, float y, float length, float h, int top, int bottom) {
            quad(x + 2, y - h, x, y + h, x + length, y + h, x + length + 2, y - h, top, bottom);
        }

        private void bevel(float left, float right, float y, float h, float edge, int top, int bottom) {
            quad(left + edge, y - h, left + edge, y + h, right - edge, y + h, right - edge, y - h, top, bottom);
            quad(left + edge, y - h, left, y, left + edge, y + h, left + edge, y - h, top, top, bottom, top);
            quad(right - edge, y - h, right - edge, y + h, right, y, right - edge, y - h, top, bottom, top, top);
        }
    }
}
