package com.modpack.linktablet.client.browser;

import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.function.IntSupplier;

/**
 * Bridges a browser's GL texture into the texture manager (1.15.0) so GUI
 * blits and {@code RenderType.text} quads can draw it by name. The engine
 * owns the GL id: this NEVER generates or deletes one. Filtering is always
 * linear — {@code RenderType.text} asks for nearest, which would pixel-step
 * page text (spike S1).
 */
public final class BrowserTexture extends AbstractTexture {

    private final IntSupplier glId;

    public BrowserTexture(IntSupplier glId) {
        this.glId = glId;
    }

    @Override
    public int getId() {
        return glId.getAsInt();
    }

    @Override
    public void load(ResourceManager resourceManager) {
        // nothing to load: the engine paints the GL texture itself
    }

    @Override
    public void releaseId() {
        // the engine owns the GL texture
    }

    @Override
    public void close() {
        // the engine owns the GL texture
    }

    @Override
    public void setFilter(boolean blur, boolean mipmap) {
        super.setFilter(true, false);
    }
}
