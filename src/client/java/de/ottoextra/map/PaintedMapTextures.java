package de.ottoextra.map;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;
import de.ottoextra.OttoExtra;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.AbstractTexture;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** One decode/upload at a time. Only the decoder thread reads PNGs, only the client owns GPU state. */
final class PaintedMapTextures {
    private static final Executor DECODER = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("ottoextra-map-png").factory());
    private static final int UPLOAD_BYTES = 8 * 1024 * 1024;

    private final Set<Identifier> ready = new HashSet<>();
    private final Set<Identifier> failed = new HashSet<>();
    private Identifier pending;
    private int generation;
    private NativeImage image;
    private Layer texture;
    private int row;

    boolean request(MinecraftClient client, Identifier id) {
        if (ready.contains(id)) return true;
        if (pending != null || failed.contains(id)) return false;
        pending = id;
        int ticket = generation;
        DECODER.execute(() -> {
            String path = "/assets/" + id.getNamespace() + "/" + id.getPath();
            NativeImage decoded = null;
            try (var stream = PaintedMapTextures.class.getResourceAsStream(path)) {
                if (stream == null) throw new IOException("Missing " + path);
                decoded = NativeImage.read(stream);
            } catch (Exception | OutOfMemoryError error) {
                if (decoded != null) decoded.close();
                client.execute(() -> {
                    if (ticket == generation) fail(error);
                });
                return;
            }
            NativeImage result = decoded;
            client.execute(() -> {
                if (ticket != generation) result.close();
                else image = result;
            });
        });
        return false;
    }

    /** Keep a partly uploaded layer private until every row has reached the GPU. */
    void tick(MinecraftClient client) {
        if (image == null) return;
        try {
            int width = image.getWidth();
            int height = image.getHeight();
            if (texture == null) {
                texture = new Layer();
                texture.allocate(pending, width, height);
            }
            int rows = uploadRows(width, height - row);
            RenderSystem.getDevice().createCommandEncoder().writeToTexture(
                    texture.getGlTexture(), image, 0, 0, 0, row, width, rows, 0, row);
            row += rows;
            if (row == height) {
                client.getTextureManager().registerTexture(pending, texture);
                texture = null; // TextureManager owns the complete layer.
                ready.add(pending);
                discardPending();
            }
        } catch (RuntimeException | OutOfMemoryError error) {
            fail(error);
        }
    }

    static int uploadRows(int width, int remaining) {
        return Math.min(remaining, Math.max(1, UPLOAD_BYTES / 4 / width));
    }

    private void fail(Throwable error) {
        failed.add(pending);
        OttoExtra.LOGGER.warn("[map] Kartenebene {} bis zum Ressourcen-Neuladen deaktiviert: {}",
                pending, error.toString());
        discardPending();
    }

    void reset() {
        generation++;
        discardPending();
        ready.clear();
        failed.clear();
    }

    private void discardPending() {
        if (texture != null) texture.close();
        if (image != null) image.close();
        texture = null;
        image = null;
        pending = null;
        row = 0;
    }

    /** Static layers do not need a permanent second copy in native CPU memory. */
    private static final class Layer extends AbstractTexture {
        void allocate(Identifier id, int width, int height) {
            var device = RenderSystem.getDevice();
            glTexture = device.createTexture(id::toString,
                    GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
                    TextureFormat.RGBA8, width, height, 1, 1);
            glTextureView = device.createTextureView(glTexture);
            sampler = RenderSystem.getSamplerCache().getRepeated(FilterMode.NEAREST);
        }
    }
}
