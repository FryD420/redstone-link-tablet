package com.modpack.linktablet.api;

import com.modpack.linktablet.block.TabletBlockEntity;
import com.modpack.linktablet.network.ModNetworking;
import com.modpack.linktablet.registry.ModDataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.Optional;

/**
 * Per-tablet addon state (API v2, 1.14.0). Each addon program keeps an
 * opaque {@link CompoundTag} <b>pouch</b> on every tablet, keyed by its
 * program key. Server side: {@link #resolve} a {@link TabletRef} you
 * received from your client (see
 * {@link com.modpack.linktablet.api.client.ProgramHost#tablet()}) and
 * read/write through the {@link TabletHandle}. Client side (faces,
 * tiles): {@link #read} straight off the synced item or block entity.
 */
public final class TabletAddonData {

    /**
     * The tablet a ref points at for this player, or empty when it isn't
     * a reachable tablet right now: block not loaded or beyond the OS's
     * interaction distance, slot out of range, or the stack isn't a
     * tablet. Block refs resolve to the merged surface's CONTROLLER.
     */
    public static Optional<TabletHandle> resolve(ServerPlayer player, TabletRef ref) {
        return Optional.ofNullable(ModNetworking.addonHandle(player, ref));
    }

    /** Client-safe read: a COPY of the pouch on a tablet stack; empty
     * compound when unset (the component is read off any stack that
     * carries it). */
    public static CompoundTag read(ItemStack tablet, String programKey) {
        if (tablet == null || tablet.isEmpty()) return new CompoundTag();
        Map<String, CompoundTag> pouches = tablet.get(ModDataComponents.ADDON_DATA.get());
        if (pouches == null) return new CompoundTag();
        CompoundTag data = pouches.get(programKey);
        return data == null ? new CompoundTag() : data.copy();
    }

    /** Client-safe read: a COPY of the pouch on a placed tablet (a
     * member of a merged wall reads its controller's); empty compound
     * when unset or not a tablet. */
    public static CompoundTag read(BlockEntity tablet, String programKey) {
        if (!(tablet instanceof TabletBlockEntity be)) return new CompoundTag();
        TabletBlockEntity controller = be.resolveController();
        return (controller != null ? controller : be).getAddonData(programKey);
    }

    private TabletAddonData() {
    }
}
