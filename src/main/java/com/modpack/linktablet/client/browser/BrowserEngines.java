package com.modpack.linktablet.client.browser;

import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Binds the optional MCEF engine (1.15.0), the {@code SableCompat}
 * precedent: {@code client/browser/mcef/} is the ONLY code that names
 * MCEF or JCEF types, and it is loaded here BY NAME. Without MCEF, or on
 * any bind failure, the engine self-disables to a notice — the rest of
 * the tablet never notices. BIND RULE (1.10.2): an explicit
 * {@link MethodType}, never reflective enumeration. After binding, every
 * call goes through {@link GuardedEngine}: MCEF links lazily, so a newer
 * MCEF with a changed API turns the Browser off instead of crashing.
 */
public final class BrowserEngines {

    private static final Logger LOG = LoggerFactory.getLogger("linktablet-browser");
    private static final String MCEF_ENGINE = "com.modpack.linktablet.client.browser.mcef.McefEngine";

    private BrowserEngines() {}

    public static BrowserEngine get() {
        return Holder.ENGINE;
    }

    /** MCEF's callbacks into us report a broken link here (the engine turns itself off). */
    public static void broken(LinkageError e) {
        if (Holder.ENGINE instanceof GuardedEngine guarded) guarded.fail(e);
    }

    private static final class Holder {
        static final BrowserEngine ENGINE = bind();
    }

    private static BrowserEngine bind() {
        if (!ModList.get().isLoaded("mcef")) return fixed(BrowserStatus.MISSING);
        try {
            Class<?> cls = Class.forName(MCEF_ENGINE, true, BrowserEngines.class.getClassLoader());
            MethodHandle ctor = MethodHandles.lookup().findConstructor(cls, MethodType.methodType(void.class));
            return new GuardedEngine((BrowserEngine) ctor.invoke());
        } catch (Throwable t) {
            LOG.warn("MCEF present but the browser couldn't bind — Browser shows a notice", t);
            return fixed(BrowserStatus.FAILED);
        }
    }

    private static BrowserEngine fixed(BrowserStatus status) {
        return new BrowserEngine() {
            @Override
            public BrowserStatus status() {
                return status;
            }

            @Override
            @Nullable
            public PageView open(String url, int widthPx, int heightPx, PageView.Kind kind) {
                return null;
            }
        };
    }
}
