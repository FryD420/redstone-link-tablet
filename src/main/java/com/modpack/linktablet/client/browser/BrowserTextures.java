package com.modpack.linktablet.client.browser;

import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.browser.SlotPool;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Texture names for browser pages and frozen stills (1.15.0).
 * {@code RenderType.text} memoizes one render type per texture NAME and
 * never forgets it, so live pages ({@code browser/page_<slot>}) and stills
 * ({@code browser/frozen_<slot>}) reuse names from {@link SlotPool}s
 * instead of minting one per live view or freeze. Always release through
 * {@link #release} so the name goes back to its pool. Client thread only.
 */
public final class BrowserTextures {

    private static final String PAGE = "browser/page_";
    private static final String STILL = "browser/frozen_";
    private static final SlotPool PAGES = new SlotPool();
    private static final SlotPool STILLS = new SlotPool();

    private BrowserTextures() {}

    /** Registers a live page texture under a reused page name. */
    public static ResourceLocation registerPage(AbstractTexture texture) {
        return register(PAGE, PAGES, texture);
    }

    /** Registers a frozen still under a reused still name. */
    public static ResourceLocation registerStill(AbstractTexture texture) {
        return register(STILL, STILLS, texture);
    }

    /** Releases the texture (closing it) and hands its name back. */
    public static void release(ResourceLocation name) {
        Minecraft.getInstance().getTextureManager().release(name);
        String path = name.getPath();
        if (path.startsWith(PAGE)) {
            PAGES.release(slot(path, PAGE));
        } else if (path.startsWith(STILL)) {
            STILLS.release(slot(path, STILL));
        }
    }

    private static ResourceLocation register(String prefix, SlotPool pool, AbstractTexture texture) {
        ResourceLocation name = ResourceLocation.fromNamespaceAndPath(LinkTabletMod.MOD_ID, prefix + pool.acquire());
        Minecraft.getInstance().getTextureManager().register(name, texture);
        return name;
    }

    private static int slot(String path, String prefix) {
        try {
            return Integer.parseInt(path.substring(prefix.length()));
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
