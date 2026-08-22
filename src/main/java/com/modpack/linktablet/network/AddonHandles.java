package com.modpack.linktablet.network;

import com.modpack.linktablet.api.TabletHandle;
import com.modpack.linktablet.api.TabletRef;
import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.registry.ModDataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * The two {@link TabletHandle} shapes behind
 * {@link ModNetworking#addonHandle} (API v2, 1.14.0). Resolution rules
 * live in ModNetworking; these only read/write the pouch and answer the
 * lock question through {@link ModNetworking#holdingWrench}.
 */
final class AddonHandles {

    static TabletHandle forBlock(TabletRef ref, TabletBlockEntity controller) {
        return new TabletHandle() {
            @Override
            public TabletRef ref() {
                return ref;
            }

            @Override
            public Component name() {
                // Mirrors SignalView.Block#displayName() (the client's
                // placed-tablet title rule) on the server side.
                Component custom = controller.getCustomName();
                return custom != null ? custom
                        : Component.translatable("gui.linktablet.tablet.title");
            }

            @Override
            public CompoundTag get(String programKey) {
                return controller.getAddonData(programKey);
            }

            @Override
            public void set(String programKey, @Nullable CompoundTag data) {
                controller.setAddonData(programKey, data);
            }

            @Override
            public boolean canConfigure(ServerPlayer player) {
                // The 1.12.0 screen-lock rule, verbatim: locked = wrench only
                return !controller.isLocked() || ModNetworking.holdingWrench(player);
            }

            @Override
            public BlockEntity blockEntity() {
                return controller;
            }

            @Override
            public ItemStack stack() {
                return ItemStack.EMPTY;
            }
        };
    }

    static TabletHandle forItem(TabletRef ref, ItemStack stack) {
        return new TabletHandle() {
            @Override
            public TabletRef ref() {
                return ref;
            }

            @Override
            public Component name() {
                return stack.getHoverName();
            }

            @Override
            public CompoundTag get(String programKey) {
                Map<String, CompoundTag> pouches = stack.get(ModDataComponents.ADDON_DATA.get());
                CompoundTag data = pouches == null ? null : pouches.get(programKey);
                return data == null ? new CompoundTag() : data.copy();
            }

            @Override
            public void set(String programKey, @Nullable CompoundTag data) {
                Map<String, CompoundTag> next = new HashMap<>(
                        stack.getOrDefault(ModDataComponents.ADDON_DATA.get(), Map.of()));
                if (data == null || data.isEmpty()) {
                    if (next.remove(programKey) == null) return;
                } else {
                    CompoundTag copy = data.copy();
                    if (copy.equals(next.put(programKey, copy))) return;
                }
                if (next.isEmpty()) {
                    stack.remove(ModDataComponents.ADDON_DATA.get());
                } else {
                    stack.set(ModDataComponents.ADDON_DATA.get(), Map.copyOf(next));
                }
            }

            @Override
            public boolean canConfigure(ServerPlayer player) {
                return true; // held/slot tablets can't lock (1.12.0)
            }

            @Override
            public @Nullable BlockEntity blockEntity() {
                return null;
            }

            @Override
            public ItemStack stack() {
                return stack;
            }
        };
    }

    private AddonHandles() {
    }
}
