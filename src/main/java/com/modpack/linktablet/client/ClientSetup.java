package com.modpack.linktablet.client;

import com.modpack.linktablet.LinkTabletMod;
import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.client.ponder.LinkTabletPonderPlugin;
import com.modpack.linktablet.client.render.TabletBlockEntityRenderer;
import com.modpack.linktablet.client.render.TabletItemRenderer;
import com.modpack.linktablet.registry.ModBlockEntities;
import com.modpack.linktablet.registry.ModBlocks;
import com.modpack.linktablet.registry.ModDataComponents;
import com.modpack.linktablet.registry.ModItems;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.world.item.DyeColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = LinkTabletMod.MOD_ID, value = Dist.CLIENT)
public class ClientSetup {

    /**
     * Tint applied to the case faces (tintindex 0) when no dye is set.
     * Multiplies the bright grayscale case texture back down to the
     * original dark look, so undyed tablets are pixel-identical to 1.0.
     */
    private static final int DEFAULT_CASE_TINT = 0xFF383C45;

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tintIndex) -> {
            if (tintIndex != 0) return -1;
            DyeColor dye = stack.get(ModDataComponents.CASE_COLOR.get());
            return dye == null ? DEFAULT_CASE_TINT : 0xFF000000 | dye.getTextureDiffuseColor();
        }, ModItems.TABLET.get());
    }

    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, getter, pos, tintIndex) -> {
            if (tintIndex != 0) return -1;
            if (getter != null && pos != null
                    && getter.getBlockEntity(pos) instanceof TabletBlockEntity be
                    && be.getCaseColor() != null) {
                return 0xFF000000 | be.getCaseColor().getTextureDiffuseColor();
            }
            return DEFAULT_CASE_TINT;
        }, ModBlocks.TABLET.get());
    }

    @SubscribeEvent
    public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.TABLET.get(), TabletBlockEntityRenderer::new);
    }

    @SubscribeEvent
    public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
        // Standalone-baked geometry the tablet's custom item renderer
        // draws (the item model JSON itself is a builtin/entity stub).
        event.register(TabletItemRenderer.MODEL_BASE);
        event.register(TabletItemRenderer.MODEL_LIT);
        // Swivel-mount stand (1.8.0), drawn by the BER for mounted tablets
        event.register(TabletBlockEntityRenderer.MODEL_STAND);
    }

    @SubscribeEvent
    public static void onRegisterMenuScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(com.modpack.linktablet.registry.ModMenus.SIGNAL_EDIT.get(),
                com.modpack.linktablet.client.screen.SignalEditScreen::new);
        event.register(com.modpack.linktablet.registry.ModMenus.PROBE_EDIT.get(),
                com.modpack.linktablet.client.screen.ProbeEditScreen::new);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            // Addon API: collect every mod's program CLIENTS (screens,
            // overlays, kiosk faces). Runs after common setup, so the
            // program table is already frozen and keys validate.
            net.neoforged.fml.ModLoader.postEvent(
                    new com.modpack.linktablet.api.client.RegisterTabletProgramClientsEvent());
            PonderIndex.addPlugin(new LinkTabletPonderPlugin());
            // Browser (1.15.0): bind the optional engine now, so its MCEF
            // init listener is in place before MCEF initializes at the
            // title screen (MCEF drops late listeners — a failed init
            // would otherwise read as "starting" forever)
            com.modpack.linktablet.client.browser.BrowserEngines.get();
            // Stage-aware incomplete-tablet art: Create advances the
            // transitional stack's progress component 1/3 per deploy, so
            // >= 0.5 flips the model override to the board+cell texture.
            net.minecraft.client.renderer.item.ItemProperties.register(
                    ModItems.INCOMPLETE_TABLET.get(),
                    net.minecraft.resources.ResourceLocation
                            .fromNamespaceAndPath(LinkTabletMod.MOD_ID, "assembly_progress"),
                    (stack, level, entity, seed) ->
                            ((com.simibubi.create.content.processing.sequenced.SequencedAssemblyItem)
                                    stack.getItem()).getProgress(stack));
        });
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(OverlayKeys.OVERLAY_INTERACT);
        event.register(OverlayKeys.OPEN_TABLET);
    }

    @SubscribeEvent
    public static void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return TabletItemRenderer.instance();
            }
        }, ModItems.TABLET.get());
    }
}
