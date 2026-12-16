package de.ottoextra.map;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import de.ottoextra.mixin.DrawContextAccessor;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.render.state.SimpleGuiElementRenderState;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.texture.TextureSetup;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

import java.util.Arrays;
import java.util.List;

/** A single screen-space mesh instead of a separate GUI element for every dash. Render thread only. */
final class MapBorderMesh {
    private float[] vertices = new float[2048];
    private float[] snapshot;
    private int size;
    private List<BorderSegment> source;
    private XaeroMapBridge.View lastView;
    private int width, dash, gap;

    void update(List<BorderSegment> segments, XaeroMapBridge.View view, int width, int dash, int gap) {
        if (segments == source && view.equals(lastView) && this.width == width
                && this.dash == dash && this.gap == gap) return;
        this.width = width;
        this.dash = dash;
        this.gap = gap;
        source = segments;
        lastView = view;
        size = 0;
        snapshot = null;
        if (!(view.effScale() > 0) || !Double.isFinite(view.effScale())) return;
        for (BorderSegment edge : segments) {
            add(view.screenX(edge.x1()), view.screenY(edge.z1()),
                    view.screenX(edge.x2()), view.screenY(edge.z2()), view.width(), view.height());
        }
    }

    private void add(double x, double y, double x2, double y2, int w, int h) {
        double dx = x2 - x, dy = y2 - y;
        if (!Double.isFinite(dx) || !Double.isFinite(dy)) return;
        // Clip before subdivision so even a highly zoomed line has bounded cost.
        double start = 0, end = 1;
        for (int k = 0; k < 4; k++) {
            double p = switch (k) { case 0 -> -dx; case 1 -> dx; case 2 -> -dy; default -> dy; };
            double q = switch (k) { case 0 -> x + 8; case 1 -> w + 8 - x; case 2 -> y + 8; default -> h + 8 - y; };
            if (p == 0) {
                if (q < 0) return;
            } else if (p < 0) start = Math.max(start, q / p);
            else end = Math.min(end, q / p);
            if (start >= end) return;
        }
        double length = Math.sqrt(dx * dx + dy * dy);
        double visible = (end - start) * length;
        if (visible < 0.5) return;
        double ux = dx / length, uy = dy / length;
        double sx = x + start * dx + uy * (width / 2);
        double sy = y + start * dy - ux * (width / 2);
        int pixels = (int) Math.round(visible);
        int step = gap > 0 ? dash + gap : pixels + 1;
        for (int pos = 0; pos < pixels; pos += step) {
            int stop = gap > 0 ? Math.min(pos + dash, pixels) : pixels + 1;
            double ax = sx + ux * pos, ay = sy + uy * pos;
            double bx = sx + ux * stop, by = sy + uy * stop;
            if (size + 8 > vertices.length) vertices = Arrays.copyOf(vertices, vertices.length * 2);
            vertex(ax, ay);
            vertex(ax - uy * width, ay + ux * width);
            vertex(bx - uy * width, by + ux * width);
            vertex(bx, by);
        }
    }

    private void vertex(double x, double y) {
        vertices[size++] = (float) x;
        vertices[size++] = (float) y;
    }

    int quadCount() { return size / 8; }

    void draw(DrawContext ctx, int color) {
        if (size == 0) return;
        // Keep the original GUI layer (above menu blur). Queued draws may outlive this view.
        if (snapshot == null) snapshot = Arrays.copyOf(vertices, size);
        var pose = new Matrix3x2f(ctx.getMatrices());
        var bounds = new ScreenRect(0, 0, lastView.width(), lastView.height()).transformEachVertex(pose);
        ((DrawContextAccessor) (Object) ctx).ottoextra$guiState()
                .addSimpleElement(new Borders(snapshot, pose, color, bounds));
    }

    private record Borders(float[] xy, Matrix3x2fc pose, int color, ScreenRect bounds)
            implements SimpleGuiElementRenderState {
        @Override public RenderPipeline pipeline() { return RenderPipelines.GUI; }
        @Override public TextureSetup textureSetup() { return TextureSetup.empty(); }
        @Override public ScreenRect scissorArea() { return null; }

        @Override public void setupVertices(VertexConsumer out) {
            for (int i = 0; i < xy.length; i += 2) {
                out.vertex(pose, xy[i], xy[i + 1]).color(color);
            }
        }
    }
}
