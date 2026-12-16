package de.ottoextra.map;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.ProjectionType;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import de.ottoextra.OttoExtra;
import de.ottoextra.logging.DebugLog;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.ProjectionMatrix2;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.TextureManager;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.OptionalDouble;
import java.util.OptionalInt;

public final class PaintedMapRenderer {

    private static final double MAP_MIN_X = -10525.0;
    private static final double MAP_MAX_X = 13559.0;
    private static final double MAP_MIN_Z = -7394.0;
    private static final double MAP_MAX_Z = 7108.0;

    private static final Identifier TEX_LOWER = OttoExtra.id("textures/map/otto-large_map_lower_layer.png");
    private static final Identifier TEX_NODETAILS = OttoExtra.id("textures/map/otto-large_map_lower_layer_nodetails.png");
    private static final Identifier TEX_UPPER = OttoExtra.id("textures/map/otto-large_map_upper_layer.png");
    private static final Identifier TEX_UPPER_HIRES = OttoExtra.id("textures/map/otto-large_map_upper_layer_high_res.png");

    private static volatile boolean worldmapFailed = false;
    private static int worldmapRetryCooldown = 0;

    private static volatile boolean minimapFailed = false;
    private static int minimapRetryCooldown = 0;

    private static final int RETRY_COOLDOWN_FRAMES = 40;

    private static volatile double userOffsetX = 0;
    private static volatile double userOffsetZ = 0;

    public static void setUserOffset(double x, double z) {
        userOffsetX = x;
        userOffsetZ = z;
    }

    private static RenderPipeline pipeline;
    private static GpuBuffer paramsBuffer;
    private static GpuTexture copyTexture;
    private static GpuTextureView copyView;
    private static GpuSampler copySampler;
    private static GpuSampler mapSampler;
    private static ProjectionMatrix2 guiOrtho;
    private static int copyW = -1;
    private static int copyH = -1;
    private static final PaintedMapTextures TEXTURES = new PaintedMapTextures();

    private PaintedMapRenderer() {
    }

    public static boolean isDisabled() {
        return false;
    }

    private static boolean worldmapSkipFrame() {
        if (worldmapFailed) {
            if (worldmapRetryCooldown > 0) {
                worldmapRetryCooldown--;
                return true;
            }
            invalidateGpu();
        }
        return false;
    }

    private static void worldmapRecovered() {
        if (worldmapFailed) {
            worldmapFailed = false;
            OttoExtra.LOGGER.info("[map] Gemalte Karte wieder aktiv.");
        }
    }

    private static void worldmapFailure(Throwable t) {
        invalidateGpu();
        worldmapRetryCooldown = RETRY_COOLDOWN_FRAMES;
        if (!worldmapFailed) {
            worldmapFailed = true;
            OttoExtra.LOGGER.warn("[map] Gemalte Karte Renderfehler — pausiert, Selbstheilung "
                    + "in Kuerze (z. B. nach Shader-Wechsel): {}", t.toString());
        }
    }

    private static boolean minimapSkipFrame() {
        if (minimapFailed) {
            if (minimapRetryCooldown > 0) {
                minimapRetryCooldown--;
                return true;
            }
            invalidateGpu();
        }
        return false;
    }

    private static void minimapRecovered() {
        if (minimapFailed) {
            minimapFailed = false;
            OttoExtra.LOGGER.info("[map] Minimap-Karte wieder aktiv.");
        }
    }

    private static void minimapFailure(Throwable t) {
        invalidateGpu();
        minimapRetryCooldown = RETRY_COOLDOWN_FRAMES;
        if (!minimapFailed) {
            minimapFailed = true;
            OttoExtra.LOGGER.warn("[map] Minimap-Karte Renderfehler — pausiert, "
                    + "Selbstheilung in Kuerze: {}", t.toString());
        }
    }

    private static void invalidateGpu() {
        pipeline = null;
        try {
            releaseCopyTexture();
        } catch (Throwable ignored) {

        }
    }

    private static void releaseCopyTexture() {
        var oldView = copyView;
        var oldTexture = copyTexture;
        copyView = null;
        copyTexture = null;
        copyW = -1;
        copyH = -1;
        try {
            if (oldView != null) {
                oldView.close();
            }
        } finally {
            if (oldTexture != null) {
                oldTexture.close();
            }
        }
    }

    private static final boolean DEBUG_SIMPLE_DRAW = false;

    public static void render(XaeroMapBridge.View view, int screenW, int screenH) {
        render(view, screenW, screenH, view == null ? 0.0 : view.effScale(), false);
    }

    /** Geometry follows the active target; fades keep the final on-screen zoom. */
    static void render(XaeroMapBridge.View view, int screenW, int screenH,
                       double appearanceScale, boolean flippedFramebuffer) {
        if (view == null || worldmapSkipFrame()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            if (appearanceScale >= 5.8 || !ensureResources(client)) return;
            worldmapRecovered();

            if (DEBUG_SIMPLE_DRAW
                    || de.ottoextra.config.OttoExtraConfig.active().map.paintedMapSimple) {
                renderBackground(view, screenW, screenH, appearanceScale, flippedFramebuffer);
                return;
            }

            double eff = view.effScale();
            double adjCamX = (view.cameraX() - 65.0) / 0.98;
            double adjCamZ = (view.cameraZ() + 50.0) / 1.01;
            double adjScaleX = eff * 0.98;
            double adjScaleZ = eff * 1.01;

            double cx = (MAP_MIN_X + MAP_MAX_X) / 2.0 - 650.0 + userOffsetX;
            double cz = (MAP_MIN_Z + MAP_MAX_Z) / 2.0 + 150.0 + userOffsetZ;
            double hw = (MAP_MAX_X - MAP_MIN_X) / 2.0 * 0.99;
            double hz = (MAP_MAX_Z - MAP_MIN_Z) / 2.0 * 0.98;
            float x1 = (float) ((cx - hw - adjCamX) * adjScaleX + screenW / 2.0);
            float y1 = (float) ((cz - hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            float x2 = (float) ((cx + hw - adjCamX) * adjScaleX + screenW / 2.0);
            float y2 = (float) ((cz + hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            if (x2 - x1 < 1 || y2 - y1 < 1) {
                return;
            }
            float uLeft = (0.0f - x1) / (x2 - x1);
            float uRight = (screenW - x1) / (x2 - x1);
            // Xaero's intermediate framebuffer has a negative world-Z axis.
            // Swap UV endpoints, not vertex winding (also safe with culling).
            float vTop = ((flippedFramebuffer ? screenH : 0.0f) - y1) / (y2 - y1);
            float vBottom = ((flippedFramebuffer ? 0.0f : screenH) - y1) / (y2 - y1);

            float skyBrightness = client.world != null
                    ? clamp01(1.0f - client.world.getAmbientDarkness() / 11.0f) : 1.0f;
            float night = 0.7f * (0.3f + 0.7f * skyBrightness);
            float detailBlend = clamp01(1.0f - (float) ((appearanceScale - 0.05) / 0.1));
            float upperAlpha = clamp01(1.0f - (float) ((appearanceScale - 0.3) / 0.2));
            float lowerAlpha = clamp01(1.0f - (float) ((appearanceScale - 0.5) / 0.2));
            float overallAlpha = clamp01(1.0f - (float) ((appearanceScale - 5.4) / 0.4));
            if (overallAlpha <= 0.0f) {
                return;
            }

            // HUD/coordinates have not been drawn yet in Xaero's framebuffer.
            float hudGuard = flippedFramebuffer ? 0f : (float) (14.0 * client.getWindow().getScaleFactor());
            float fullCover = fullCoverBlend(appearanceScale);
            if (fullCover < 1f) {
                Framebuffer fb = client.getFramebuffer();
                ensureCopyTexture(fb.textureWidth, fb.textureHeight);
                RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(
                        fb.getColorAttachment(), copyTexture, 0, 0, 0, 0, 0, fb.textureWidth, fb.textureHeight);
            }
            Identifier base = lowerFor(client, detailBlend, false);
            Identifier upperTex = upperFor(client, appearanceScale, upperAlpha);
            writeParams((float) adjScaleX, hudGuard, night, detailBlend, upperTex == null ? 0f : upperAlpha,
                    lowerAlpha, overallAlpha, fullCover);
            withGuiOrtho(client, () ->
                    drawQuad(client, base, upperTex, fullCover >= 1f, screenW, screenH, uLeft, uRight, vTop, vBottom));
        } catch (Throwable t) {
            worldmapFailure(t);
        }
    }

    static void uploadPendingLayer(MinecraftClient client) {
        TEXTURES.tick(client);
    }

    public static void onResourceReload() {
        TEXTURES.reset();
        invalidateGpu();
        worldmapFailed = false;
        worldmapRetryCooldown = 0;
        minimapFailed = false;
        minimapRetryCooldown = 0;
    }

    private static boolean ensureResources(MinecraftClient client) {
        if (!TEXTURES.request(client, TEX_LOWER)) return false;
        if (pipeline == null) {
            pipeline = RenderPipeline.builder()
                    .withLocation(OttoExtra.id("pipeline/map_composite"))
                    .withVertexShader(OttoExtra.id("core/map_composite"))
                    .withFragmentShader(OttoExtra.id("core/map_composite"))
                    .withSampler("Sampler0")
                    .withSampler("Sampler1")
                    .withSampler("Sampler2")
                    .withSampler("Sampler3")
                    .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
                    .withUniform("Projection", UniformType.UNIFORM_BUFFER)
                    .withUniform("MapParams", UniformType.UNIFORM_BUFFER)
                    .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
                    .withBlend(BlendFunction.TRANSLUCENT)
                    .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                    .withCull(false)
                    .build();
        }
        if (paramsBuffer == null) {
            paramsBuffer = RenderSystem.getDevice().createBuffer(
                    () -> "ottoextra map params",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 32L);
        }
        if (mapSampler == null) {
            mapSampler = RenderSystem.getDevice().createSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
        }
        return true;
    }

    private static Identifier lowerFor(MinecraftClient client, float detail, boolean simple) {
        if ((simple ? detail <= 0.5f : detail < 1f) && TEXTURES.request(client, TEX_NODETAILS)) {
            return TEX_NODETAILS;
        }
        return TEX_LOWER;
    }

    private static Identifier upperFor(MinecraftClient client, double scale, float alpha) {
        if (alpha <= 0f) return null;
        if (scale > 0.15 && RenderSystem.getDevice().getMaxTextureSize() >= 8000
                && TEXTURES.request(client, TEX_UPPER_HIRES)) return TEX_UPPER_HIRES;
        return TEXTURES.request(client, TEX_UPPER) ? TEX_UPPER : null;
    }

    private static void ensureCopyTexture(int w, int h) {
        if (copyTexture != null && w == copyW && h == copyH) {
            return;
        }
        releaseCopyTexture();
        copyTexture = RenderSystem.getDevice().createTexture(
                () -> "ottoextra map screen copy",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                TextureFormat.RGBA8, w, h, 1, 1);
        copyView = RenderSystem.getDevice().createTextureView(copyTexture);
        if (copySampler == null) {
            copySampler = RenderSystem.getDevice().createSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.NEAREST, FilterMode.NEAREST, 1, OptionalDouble.empty());
        }
        copyW = w;
        copyH = h;
    }

    private static final ByteBuffer PARAMS_STAGING =
            ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder());

    private static void writeParams(float fadeScale, float hudGuard, float night,
                                    float detail, float upper, float lower, float overall,
                                    float fullCover) {
        PARAMS_STAGING.clear();
        PARAMS_STAGING.putFloat(fadeScale).putFloat(hudGuard).putFloat(night).putFloat(detail)
                .putFloat(upper).putFloat(lower).putFloat(overall).putFloat(fullCover);
        PARAMS_STAGING.flip();
        RenderSystem.getDevice().createCommandEncoder()
                .writeToBuffer(paramsBuffer.slice(0, 32), PARAMS_STAGING);
    }

    private static float fullCoverBlend(double eff) {
        var map = de.ottoextra.config.OttoExtraConfig.active().map;
        if (!map.paintedFullCoverZoomOut || !map.politicalFill) {
            return 0f;
        }
        double min = map.nameMinScale;
        if (min <= 0) {
            return 0f;
        }
        float t = clamp01((float) ((eff - min) / (min * 0.6)));
        return 1f - t * t * (3f - 2f * t);
    }

    private static void drawQuad(MinecraftClient client, Identifier base, Identifier upperTexId,
                                 boolean fullCover, int screenW, int screenH,
                                 float uL, float uR, float vT, float vB) {
        BufferBuilder buffer = Tessellator.getInstance()
                .begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);
        buffer.vertex(0, 0, 0).texture(uL, vT);
        buffer.vertex(0, screenH, 0).texture(uL, vB);
        buffer.vertex(screenW, screenH, 0).texture(uR, vB);
        buffer.vertex(screenW, 0, 0).texture(uR, vT);

        TextureManager tm = client.getTextureManager();
        AbstractTexture lower = tm.getTexture(TEX_LOWER);
        AbstractTexture nodetails = tm.getTexture(base);
        AbstractTexture upper = upperTexId == null ? lower : tm.getTexture(upperTexId);

        Framebuffer target = client.getFramebuffer();
        GpuTextureView colorTarget = RenderSystem.outputColorTextureOverride != null
                ? RenderSystem.outputColorTextureOverride : target.getColorAttachmentView();
        GpuTextureView depthTarget = target.useDepthAttachment
                ? (RenderSystem.outputDepthTextureOverride != null
                ? RenderSystem.outputDepthTextureOverride : target.getDepthAttachmentView())
                : null;

        try (BuiltBuffer mesh = buffer.end()) {
            RenderSystem.ShapeIndexBuffer shapeIndex =
                    RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
            GpuBuffer indexBuffer = shapeIndex.getIndexBuffer(mesh.getDrawParameters().indexCount());
            GpuBuffer vertexBuffer = pipeline.getVertexFormat()
                    .uploadImmediateVertexBuffer(mesh.getBuffer());

            GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().write(
                    RenderSystem.getModelViewMatrix(),
                    new Vector4f(1f, 1f, 1f, 1f),
                    new Vector3f(),
                    new Matrix4f());

            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                    .createRenderPass(() -> "ottoextra painted map", colorTarget,
                            OptionalInt.empty(), depthTarget, OptionalDouble.empty())) {
                pass.setPipeline(pipeline);
                pass.setUniform("DynamicTransforms", dynamicTransforms);
                RenderSystem.bindDefaultUniforms(pass);
                pass.setUniform("MapParams", paramsBuffer.slice(0, 32));
                pass.bindTexture("Sampler0", lower.getGlTextureView(), mapSampler);
                // Full cover does not sample the terrain. Bind a valid fallback without copying a framebuffer.
                pass.bindTexture("Sampler1", fullCover ? lower.getGlTextureView() : copyView,
                        fullCover ? mapSampler : copySampler);
                pass.bindTexture("Sampler2", upper.getGlTextureView(), mapSampler);
                pass.bindTexture("Sampler3", nodetails.getGlTextureView(), mapSampler);
                pass.setIndexBuffer(indexBuffer, shapeIndex.getIndexType());
                pass.setVertexBuffer(0, vertexBuffer);
                pass.drawIndexed(0, 0, mesh.getDrawParameters().indexCount(), 1);
            }
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    public static void renderMinimap(Matrix4f poseMatrix, double camX, double camZ,
                                     double ps, double pc, double zoom,
                                     int halfView, boolean circle,
                                     java.util.function.BiPredicate<Integer, Integer> explored) {
        if (zoom <= 0 || halfView <= 0 || minimapSkipFrame()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            if (!ensureResources(client)) return;
            minimapRecovered();
            double cx = (MAP_MIN_X + MAP_MAX_X) / 2.0 - 650.0 + userOffsetX;
            double cz = (MAP_MIN_Z + MAP_MAX_Z) / 2.0 + 150.0 + userOffsetZ;
            double hw = (MAP_MAX_X - MAP_MIN_X) / 2.0 * 0.99;
            double hz = (MAP_MAX_Z - MAP_MIN_Z) / 2.0 * 0.98;

            float skyBrightness = client.world != null
                    ? clamp01(1.0f - client.world.getAmbientDarkness() / 11.0f) : 1.0f;
            float night = 0.7f * (0.3f + 0.7f * skyBrightness);

            int camChunkX = (int) Math.floor(camX / 16.0);
            int camChunkZ = (int) Math.floor(camZ / 16.0);
            int range = (int) Math.ceil(halfView / zoom / 16.0) + 1;
            double clipR = circle ? halfView + 16 * zoom : halfView * Math.sqrt(2) + 16 * zoom;

            BufferBuilder buf = null;
            for (int dcx = -range; dcx <= range; dcx++) {
                for (int dcz = -range; dcz <= range; dcz++) {
                    int ccx = camChunkX + dcx;
                    int ccz = camChunkZ + dcz;
                    if (explored.test(ccx, ccz)) {
                        continue;
                    }

                    double mx = ccx * 16 + 8 - camX;
                    double mz = ccz * 16 + 8 - camZ;
                    double ex = (ps * mx - pc * mz) * zoom;
                    double ey = (pc * mx + ps * mz) * zoom;
                    if (ex * ex + ey * ey > clipR * clipR) {
                        continue;
                    }

                    int exploredNeighbors = 0;
                    if (explored.test(ccx + 1, ccz)) exploredNeighbors++;
                    if (explored.test(ccx - 1, ccz)) exploredNeighbors++;
                    if (explored.test(ccx, ccz + 1)) exploredNeighbors++;
                    if (explored.test(ccx, ccz - 1)) exploredNeighbors++;
                    float alpha = exploredNeighbors == 0 ? 1.0f
                            : Math.max(0.35f, 1.0f - 0.25f * exploredNeighbors);
                    if (buf == null) {
                        buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS,
                                net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED.getVertexFormat());
                    }
                    emitClippedChunkQuad(buf, poseMatrix, ccx, ccz, camX, camZ, ps, pc, zoom,
                            cx, cz, hw, hz, night, alpha, halfView, circle);
                }
            }
            if (buf == null) {
                return;
            }
            TextureManager tm = client.getTextureManager();
            AbstractTexture lower = tm.getTexture(TEX_LOWER);

            drawImmediate(client, buf,
                    net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                    lower.getGlTextureView(), mapSampler);
        } catch (Throwable t) {
            minimapFailure(t);
        }
    }

    private static final int CIRCLE_CLIP_SIDES = 32;

    private static void emitClippedChunkQuad(BufferBuilder buf, Matrix4f pose,
                                             int ccx, int ccz,
                                             double camX, double camZ, double ps, double pc, double zoom,
                                             double cx, double cz, double hw, double hz,
                                             float night, float alpha, int halfView, boolean circle) {
        double wx0 = ccx * 16;
        double wz0 = ccz * 16;

        double[] xs = new double[40];
        double[] ys = new double[40];
        int n = 0;
        for (int corner = 0; corner < 4; corner++) {
            double wx = wx0 + ((corner == 2 || corner == 3) ? 16 : 0);
            double wz = wz0 + ((corner == 1 || corner == 2) ? 16 : 0);
            double ox = wx - camX;
            double oy = wz - camZ;
            xs[n] = (ps * ox - pc * oy) * zoom;
            ys[n] = (pc * ox + ps * oy) * zoom;
            n++;
        }

        boolean inside = true;
        for (int i = 0; i < 4 && inside; i++) {
            if (circle) {
                inside = xs[i] * xs[i] + ys[i] * ys[i] <= (double) halfView * halfView;
            } else {
                inside = Math.abs(xs[i]) <= halfView && Math.abs(ys[i]) <= halfView;
            }
        }
        if (!inside) {
            double[] tx = new double[40];
            double[] ty = new double[40];
            if (circle) {
                for (int s = 0; s < CIRCLE_CLIP_SIDES && n > 2; s++) {
                    double ang = 2 * Math.PI * s / CIRCLE_CLIP_SIDES;
                    n = clipHalfPlane(xs, ys, n, Math.cos(ang), Math.sin(ang), halfView, tx, ty);
                    double[] swap = xs; xs = tx; tx = swap;
                    swap = ys; ys = ty; ty = swap;
                }
            } else {
                double[][] planes = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
                for (double[] p : planes) {
                    if (n <= 2) break;
                    n = clipHalfPlane(xs, ys, n, p[0], p[1], halfView, tx, ty);
                    double[] swap = xs; xs = tx; tx = swap;
                    swap = ys; ys = ty; ty = swap;
                }
            }
            if (n < 3) {
                return;
            }
        }

        for (int i = 1; i + 1 < n; i++) {
            emitElementVertex(buf, pose, xs[0], ys[0], camX, camZ, ps, pc, zoom, cx, cz, hw, hz, night, alpha);
            emitElementVertex(buf, pose, xs[i], ys[i], camX, camZ, ps, pc, zoom, cx, cz, hw, hz, night, alpha);
            emitElementVertex(buf, pose, xs[i + 1], ys[i + 1], camX, camZ, ps, pc, zoom, cx, cz, hw, hz, night, alpha);
            emitElementVertex(buf, pose, xs[i + 1], ys[i + 1], camX, camZ, ps, pc, zoom, cx, cz, hw, hz, night, alpha);
        }
    }

    private static int clipHalfPlane(double[] xs, double[] ys, int n,
                                     double a, double b, double c,
                                     double[] tx, double[] ty) {
        int out = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double di = a * xs[i] + b * ys[i] - c;
            double dj = a * xs[j] + b * ys[j] - c;
            if (di <= 0) {
                tx[out] = xs[i];
                ty[out] = ys[i];
                out++;
            }
            if ((di < 0) != (dj < 0) && di != dj) {
                double t = di / (di - dj);
                tx[out] = xs[i] + t * (xs[j] - xs[i]);
                ty[out] = ys[i] + t * (ys[j] - ys[i]);
                out++;
            }
        }
        return out;
    }

    private static void emitElementVertex(BufferBuilder buf, Matrix4f pose,
                                          double ex, double ey,
                                          double camX, double camZ, double ps, double pc, double zoom,
                                          double cx, double cz, double hw, double hz,
                                          float night, float alpha) {
        double ox = (ps * ex + pc * ey) / zoom;
        double oy = (-pc * ex + ps * ey) / zoom;

        double kx = (camX + ox - 65.0) / 0.98;
        double kz = (camZ + oy + 50.0) / 1.01;
        float u = (float) ((kx - (cx - hw)) / (2 * hw));
        float v = (float) ((kz - (cz - hz)) / (2 * hz));
        buf.vertex(pose, (float) ex, (float) ey, 0f).texture(u, v).color(night, night, night, alpha);
    }

    static void withGuiOrtho(MinecraftClient client, Runnable draw) {
        com.mojang.blaze3d.buffers.GpuBufferSlice projBackup = RenderSystem.getProjectionMatrixBuffer();
        ProjectionType projTypeBackup = RenderSystem.getProjectionType();
        if (guiOrtho == null) {
            guiOrtho = new ProjectionMatrix2("ottoextra map ortho", 1000.0f, 11000.0f, true);
        }
        var window = client.getWindow();
        float orthoW = (float) (window.getFramebufferWidth() / window.getScaleFactor());
        float orthoH = (float) (window.getFramebufferHeight() / window.getScaleFactor());
        RenderSystem.setProjectionMatrix(guiOrtho.set(orthoW, orthoH), ProjectionType.ORTHOGRAPHIC);
        Matrix4fStack modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        modelView.translate(0.0f, 0.0f, -11000.0f);
        try {
            draw.run();
        } finally {
            modelView.popMatrix();
            RenderSystem.setProjectionMatrix(projBackup, projTypeBackup);
        }
    }

    public static void renderBackground(XaeroMapBridge.View view, int screenW, int screenH) {
        renderBackground(view, screenW, screenH, view == null ? 0.0 : view.effScale(), false);
    }

    private static void renderBackground(XaeroMapBridge.View view, int screenW, int screenH,
                                         double appearanceScale, boolean flippedFramebuffer) {
        if (view == null || worldmapSkipFrame()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            if (appearanceScale >= 5.8 || !ensureResources(client)) return;
            worldmapRecovered();

            double eff = view.effScale();
            double adjCamX = (view.cameraX() - 65.0) / 0.98;
            double adjCamZ = (view.cameraZ() + 50.0) / 1.01;
            double adjScaleX = eff * 0.98;
            double adjScaleZ = eff * 1.01;

            double cx = (MAP_MIN_X + MAP_MAX_X) / 2.0 - 650.0 + userOffsetX;
            double cz = (MAP_MIN_Z + MAP_MAX_Z) / 2.0 + 150.0 + userOffsetZ;
            double hw = (MAP_MAX_X - MAP_MIN_X) / 2.0 * 0.99;
            double hz = (MAP_MAX_Z - MAP_MIN_Z) / 2.0 * 0.98;
            float x1 = (float) ((cx - hw - adjCamX) * adjScaleX + screenW / 2.0);
            float y1 = (float) ((cz - hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            float x2 = (float) ((cx + hw - adjCamX) * adjScaleX + screenW / 2.0);
            float y2 = (float) ((cz + hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            if (x2 - x1 < 1 || y2 - y1 < 1) {
                return;
            }

            float detailBlend = clamp01(1.0f - (float) ((appearanceScale - 0.05) / 0.1));
            float upperAlpha = clamp01(1.0f - (float) ((appearanceScale - 0.3) / 0.2));
            float overallAlpha = clamp01(1.0f - (float) ((appearanceScale - 5.4) / 0.4));
            if (overallAlpha <= 0f) {
                return;
            }

            TextureManager tm = client.getTextureManager();
            AbstractTexture lowerTex = tm.getTexture(lowerFor(client, detailBlend, true));
            Identifier upperTex = upperFor(client, appearanceScale, upperAlpha);
            float top = flippedFramebuffer ? screenH - y2 : y1;
            float bottom = flippedFramebuffer ? screenH - y1 : y2;

            withGuiOrtho(client, () -> {

                drawImmediateColorQuad(client, 0, 0, screenW, screenH,
                        packColor(0x6E, 0x7B, 0x8B, overallAlpha));

                drawImmediateTexturedQuad(client, lowerTex, x1, top, x2, bottom,
                        packColor(0xFF, 0xFF, 0xFF, overallAlpha), flippedFramebuffer);

                if (upperTex != null && upperAlpha > 0.02f) {
                    drawImmediateTexturedQuad(client, tm.getTexture(upperTex), x1, top, x2, bottom,
                            packColor(0xFF, 0xFF, 0xFF, upperAlpha * overallAlpha), flippedFramebuffer);
                }
            });
        } catch (Throwable t) {
            worldmapFailure(t);
        }
    }

    private static int packColor(int r, int g, int b, float a) {
        int ai = Math.max(0, Math.min(255, Math.round(a * 255)));
        return (ai << 24) | (r << 16) | (g << 8) | b;
    }

    private static void drawImmediateTexturedQuad(MinecraftClient client, AbstractTexture tex,
                                                  float x1, float y1, float x2, float y2, int color,
                                                  boolean flippedFramebuffer) {
        float a = ((color >>> 24) & 0xFF) / 255f;
        float r = ((color >>> 16) & 0xFF) / 255f;
        float g = ((color >>> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        RenderPipeline pl = net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED;
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, pl.getVertexFormat());
        float vTop = flippedFramebuffer ? 1f : 0f;
        float vBottom = flippedFramebuffer ? 0f : 1f;
        buf.vertex(x1, y1, 0).texture(0f, vTop).color(r, g, b, a);
        buf.vertex(x1, y2, 0).texture(0f, vBottom).color(r, g, b, a);
        buf.vertex(x2, y2, 0).texture(1f, vBottom).color(r, g, b, a);
        buf.vertex(x2, y1, 0).texture(1f, vTop).color(r, g, b, a);
        drawImmediate(client, buf, pl, tex.getGlTextureView(), mapSampler);
    }

    private static void drawImmediateColorQuad(MinecraftClient client,
                                               float x1, float y1, float x2, float y2, int color) {
        float a = ((color >>> 24) & 0xFF) / 255f;
        float r = ((color >>> 16) & 0xFF) / 255f;
        float g = ((color >>> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        RenderPipeline pl = net.minecraft.client.gl.RenderPipelines.GUI;
        BufferBuilder buf = Tessellator.getInstance().begin(VertexFormat.DrawMode.QUADS, pl.getVertexFormat());
        buf.vertex(x1, y1, 0).color(r, g, b, a);
        buf.vertex(x1, y2, 0).color(r, g, b, a);
        buf.vertex(x2, y2, 0).color(r, g, b, a);
        buf.vertex(x2, y1, 0).color(r, g, b, a);
        drawImmediate(client, buf, pl, null, null);
    }

    static void drawImmediate(MinecraftClient client, BufferBuilder buffer,
                              RenderPipeline pl, GpuTextureView texView, GpuSampler sampler) {
        Framebuffer target = client.getFramebuffer();
        GpuTextureView colorTarget = RenderSystem.outputColorTextureOverride != null
                ? RenderSystem.outputColorTextureOverride : target.getColorAttachmentView();
        GpuTextureView depthTarget = target.useDepthAttachment
                ? (RenderSystem.outputDepthTextureOverride != null
                ? RenderSystem.outputDepthTextureOverride : target.getDepthAttachmentView())
                : null;

        try (BuiltBuffer mesh = buffer.end()) {
            RenderSystem.ShapeIndexBuffer shapeIndex =
                    RenderSystem.getSequentialBuffer(VertexFormat.DrawMode.QUADS);
            GpuBuffer indexBuffer = shapeIndex.getIndexBuffer(mesh.getDrawParameters().indexCount());
            GpuBuffer vertexBuffer = pl.getVertexFormat().uploadImmediateVertexBuffer(mesh.getBuffer());

            GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms().write(
                    RenderSystem.getModelViewMatrix(),
                    new Vector4f(1f, 1f, 1f, 1f),
                    new Vector3f(),
                    new Matrix4f());

            try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                    .createRenderPass(() -> "ottoextra painted bg", colorTarget,
                            OptionalInt.empty(), depthTarget, OptionalDouble.empty())) {
                pass.setPipeline(pl);
                pass.setUniform("DynamicTransforms", dynamicTransforms);
                RenderSystem.bindDefaultUniforms(pass);
                if (texView != null) {
                    pass.bindTexture("Sampler0", texView, sampler);
                }
                pass.setIndexBuffer(indexBuffer, shapeIndex.getIndexType());
                pass.setVertexBuffer(0, vertexBuffer);
                pass.drawIndexed(0, 0, mesh.getDrawParameters().indexCount(), 1);
            }
        }
    }

    public static void renderSimple(net.minecraft.client.gui.DrawContext ctx,
                                    XaeroMapBridge.View view, int screenW, int screenH) {
        if (view == null || worldmapSkipFrame()) {
            return;
        }
        MinecraftClient client = MinecraftClient.getInstance();
        try {
            if (view.effScale() >= 5.8 || !ensureResources(client)) return;
            worldmapRecovered();

            double eff = view.effScale();
            double adjCamX = (view.cameraX() - 65.0) / 0.98;
            double adjCamZ = (view.cameraZ() + 50.0) / 1.01;
            double adjScaleX = eff * 0.98;
            double adjScaleZ = eff * 1.01;

            double cx = (MAP_MIN_X + MAP_MAX_X) / 2.0 - 650.0 + userOffsetX;
            double cz = (MAP_MIN_Z + MAP_MAX_Z) / 2.0 + 150.0 + userOffsetZ;
            double hw = (MAP_MAX_X - MAP_MIN_X) / 2.0 * 0.99;
            double hz = (MAP_MIN_Z - MAP_MAX_Z) / -2.0 * 0.98;
            int x1 = (int) Math.floor((cx - hw - adjCamX) * adjScaleX + screenW / 2.0);
            int y1 = (int) Math.floor((cz - hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            int x2 = (int) Math.ceil((cx + hw - adjCamX) * adjScaleX + screenW / 2.0);
            int y2 = (int) Math.ceil((cz + hz - adjCamZ) * adjScaleZ + screenH / 2.0);
            int w = x2 - x1;
            int h = y2 - y1;
            if (w < 1 || h < 1) {
                return;
            }

            float skyBrightness = client.world != null
                    ? clamp01(1.0f - client.world.getAmbientDarkness() / 11.0f) : 1.0f;
            float night = 0.7f * (0.3f + 0.7f * skyBrightness);
            float detailBlend = clamp01(1.0f - (float) ((eff - 0.05) / 0.1));
            float upperAlpha = clamp01(1.0f - (float) ((eff - 0.3) / 0.2));
            float overallAlpha = clamp01(1.0f - (float) ((eff - 5.4) / 0.4));
            if (overallAlpha <= 0f) {
                return;
            }

            int nb = (int) (255 * night);
            int fill = 0xFF000000 | (tint(0x6E, night) << 16) | (tint(0x7B, night) << 8) | tint(0x8B, night);
            ctx.fill(0, 0, screenW, screenH, withOverall(fill, overallAlpha));

            Identifier lowerTex = lowerFor(client, detailBlend, true);
            Identifier upperTex = upperFor(client, eff, upperAlpha);
            int tintCol = tintColor(night, overallAlpha);
            ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED, lowerTex,
                    x1, y1, 0f, 0f, w, h, w, h, tintCol);

            if (upperTex != null && upperAlpha > 0.02f) {
                ctx.drawTexture(net.minecraft.client.gl.RenderPipelines.GUI_TEXTURED,
                        upperTex,
                        x1, y1, 0f, 0f, w, h, w, h, tintColor(night, upperAlpha * overallAlpha));
            }
        } catch (Throwable t) {
            worldmapFailure(t);
        }
    }

    private static int tint(int channel, float f) {
        return Math.max(0, Math.min(255, Math.round(channel * f)));
    }

    private static int tintColor(float night, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255)));
        int c = Math.max(0, Math.min(255, Math.round(night * 255)));
        return (a << 24) | (c << 16) | (c << 8) | c;
    }

    private static int withOverall(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * alpha);
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
