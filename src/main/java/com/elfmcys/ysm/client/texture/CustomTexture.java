package com.elfmcys.ysm.client.texture;

import com.elfmcys.ysm.YesSteveModel;
import com.elfmcys.ysm.client.model.ModelResourceFailureGate;
import com.elfmcys.ysm.natives.image.ImageSource;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

public class CustomTexture implements AutoCloseable, TextureHandle, TextureProvider<CustomTexture.ProviderState, CustomTexture> {
    private final ImageSource source;
    private final Executor workers;
    private final ModelResourceFailureGate failureGate;
    private final TextureLoadState loadState = new TextureLoadState();
    private GpuTexture texture;
    private GpuTextureView textureView;
    private GpuSampler sampler;

    public CustomTexture(ImageSource source, Executor workers) {
        this(source, workers, ModelResourceFailureGate.none());
    }

    public CustomTexture(ImageSource source, Executor workers,
                         ModelResourceFailureGate failureGate) {
        this.source = Objects.requireNonNull(source, "source");
        this.workers = Objects.requireNonNull(workers, "workers");
        this.failureGate = Objects.requireNonNull(failureGate, "failureGate");
    }

    // 26.1.2 的 TextureHandle 不再有 load 回调；由 YSM 自身逻辑调用
    public void load(ResourceManager resourceManager) {
        if (failureGate.failure().isPresent()) {
            return;
        }
        var start = loadState.begin();
        if (start == null) {
            return;
        }
        if (start.previous() != null) {
            start.previous().cancel(true);
        }

        final CompletableFuture<Void> task;
        try {
            task = CompletableFuture.runAsync(() -> readAndDispatch(start.generation()), workers);
        } catch (RuntimeException error) {
            if (fail(start.generation(), error)) {
                YesSteveModel.LOGGER.debug("Failed to schedule model texture load from {}", source, error);
            }
            return;
        }
        if (!loadState.attach(start.generation(), task)) {
            task.cancel(true);
        }
        task.whenComplete((ignored, error) -> {
            if (error != null && !(unwrap(error) instanceof CancellationException)) {
                var cause = unwrap(error);
                if (fail(start.generation(), cause)) {
                    YesSteveModel.LOGGER.debug("Failed to load model texture from {}", source, cause);
                }
            } else {
                loadState.complete(start.generation(), task);
            }
        });
    }

    private void readAndDispatch(long generation) {
        if (!isCurrent(generation)) {
            return;
        }
        final NativeImage pixels;
        try (var image = source.open()) {
            pixels = image.decode();
        } catch (Exception error) {
            throw new CompletionException(error);
        }
        if (!isCurrent(generation)) {
            pixels.close();
            return;
        }
        // 26.1.2 的 queueFencedTask 会立即创建 GL fence，必须在渲染线程调用；
        // 此处还在 worker 线程，先跳到渲染线程再入队（RenderSystem 已无 recordRenderCall）
        try {
            if (RenderSystem.isOnRenderThread()) {
                RenderSystem.queueFencedTask(() -> upload(generation, pixels));
            } else {
                Minecraft.getInstance().execute(() -> {
                    if (isCurrent(generation)) {
                        RenderSystem.queueFencedTask(() -> upload(generation, pixels));
                    } else {
                        pixels.close();
                    }
                });
            }
        } catch (RuntimeException error) {
            pixels.close();
            throw error;
        }
    }

    private void upload(long generation, NativeImage pixels) {
        try (pixels) {
            if (isCurrent(generation)) {
                try {
                    doUpload(pixels);
                } catch (RuntimeException error) {
                    if (fail(generation, error)) {
                        YesSteveModel.LOGGER.debug("Failed to upload model texture from {}", source, error);
                    }
                }
            }
        }
    }

    private boolean nearestSampler;

    private void doUpload(NativeImage img) {
        if (this.texture != null) {
            this.texture.close();
        }
        if (this.textureView != null) {
            this.textureView.close();
        }
        var resources = TextureResources.from2dImage(() -> "YSM Custom Texture", img,
                RenderSystem.getSamplerCache().getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                        FilterMode.NEAREST, FilterMode.NEAREST, false));
        this.texture = resources.texture();
        this.textureView = resources.textureView();
        this.sampler = resources.sampler();
    }

    // Provide a placeholder until the asynchronous image upload completes.
    @Override
    public GpuTextureView textureView() {
        ensureInitialized();
        return textureView;
    }

    @Override
    public GpuSampler sampler() {
        ensureInitialized();
        return sampler;
    }

    private void ensureInitialized() {
        if (sampler == null || !nearestSampler) {
            this.sampler = RenderSystem.getSamplerCache()
                    .getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                            FilterMode.NEAREST, FilterMode.NEAREST, false);
            this.nearestSampler = true;
        }
        if (this.textureView == null) {
            var placeholder = new NativeImage(1, 1, false);
            try {
                placeholder.setPixel(0, 0, 0xFFFFFFFF);
                var resources = TextureResources.from2dImage(() -> "YSM Custom Texture Placeholder", placeholder,
                        this.sampler);
                this.texture = resources.texture();
                this.textureView = resources.textureView();
                this.sampler = resources.sampler();
            } finally {
                placeholder.close();
            }
        }
    }

    public Optional<Throwable> failure() {
        return loadState.failure().or(failureGate::failure);
    }

    private boolean isCurrent(long generation) {
        return loadState.isCurrent(generation) && failureGate.failure().isEmpty();
    }

    private boolean fail(long generation, Throwable cause) {
        if (!loadState.fail(generation, cause)) {
            return false;
        }
        failureGate.fail(cause);
        return true;
    }

    public void close() {
        var task = loadState.deactivate();
        if (task != null) {
            task.cancel(true);
        }
        if (textureView != null) {
            textureView.close();
            textureView = null;
        }
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }

    @Override
    public ProviderState prepareState(ResourceManager resourceManager, Identifier identifier) {
        return new ProviderState();
    }

    @Override
    public ProviderState missingState() {
        return new ProviderState();
    }

    @Override
    public CustomTexture createTexture(ProviderState state, Identifier identifier) {
        return this;
    }

    @Override
    public void dumpContents(Identifier identifier, Path outputDirectory, CustomTexture texture) {
    }

    @Override
    public void releaseTexture(CustomTexture texture) {
        // CustomTextureManager owns the shared handle and closes it after its final registration expires.
    }

    public record ProviderState() implements TextureProvider.IntermediaryResources {
        @Override
        public void close() {
        }
    }

    private static Throwable unwrap(Throwable error) {
        while ((error instanceof CompletionException || error instanceof java.util.concurrent.ExecutionException)
                && error.getCause() != null) {
            error = error.getCause();
        }
        return error;
    }
}
