package com.modpack.linktablet.api;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side handle on ONE tablet (API v2, 1.14.0), from
 * {@link TabletAddonData#resolve}. Read and write your program's
 * <b>pouch</b> — a {@link CompoundTag} the OS stores on the tablet item
 * or block entity, carries across place/pickup, and syncs to clients.
 * The OS never looks inside and never prunes a key it doesn't know.
 *
 * <p>Handles are short-lived: resolve, act, drop. Never cache one
 * across ticks — the tablet can move slots or be picked up.
 */
public interface TabletHandle {

    /** The ref this handle was resolved from. */
    TabletRef ref();

    /** The tablet's display name — its anvil name when it has one, else
     * the generic tablet title. Use it for menu titles and labels. */
    Component name();

    /** A COPY of this program's pouch; empty compound when unset. */
    CompoundTag get(String programKey);

    /** Replaces this program's pouch. Null or empty removes it. Persists
     * (item component / BE NBT) and syncs the block to tracking clients. */
    void set(String programKey, @Nullable CompoundTag data);

    /**
     * The OS's screen-lock rule: a LOCKED wall tablet accepts
     * configuration only from a player holding a wrench; held and
     * inventory tablets always return true. Gate your own "config"
     * actions on it; "use" actions never ask.
     */
    boolean canConfigure(ServerPlayer player);

    /** The tablet block entity (a merged surface's controller) for block
     * refs; null for item refs. */
    @Nullable
    BlockEntity blockEntity();

    /** The live tablet stack for item refs; {@link ItemStack#EMPTY} for
     * block refs. */
    ItemStack stack();
}
