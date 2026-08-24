package com.modpack.linktablet.api;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * WHICH tablet an addon program is running on (API v2, 1.14.0): held in
 * a hand, sitting in an inventory slot (the pinned overlay's binding),
 * or placed as a block. Addons get one from
 * {@link com.modpack.linktablet.api.client.ProgramHost#tablet()} and put
 * it on their own wire with {@link #STREAM_CODEC}; the server side turns
 * it back into a tablet with {@link TabletAddonData#resolve}.
 *
 * <p>For a merged multi-tablet wall the client may carry a MEMBER's
 * position; server resolution maps it to the surface controller, where
 * the state lives.
 */
public record TabletRef(Kind kind, int slot, @Nullable BlockPos pos) {

    /** Where the tablet is. */
    public enum Kind { MAIN_HAND, OFF_HAND, SLOT, BLOCK }

    /** {@link #slot()} value for the non-SLOT kinds. For MAIN_HAND/
     * OFF_HAND refs the inventory index is resolved server-side
     * ({@code player.getInventory().selected} for MAIN_HAND,
     * {@code Inventory.SLOT_OFFHAND} = 40 for OFF_HAND); addons that
     * need an absolute index should normalize hand refs to
     * {@link #slot(int)} at open time. */
    public static final int NO_SLOT = -1;

    public static TabletRef hand(InteractionHand hand) {
        return new TabletRef(hand == InteractionHand.MAIN_HAND ? Kind.MAIN_HAND : Kind.OFF_HAND,
                NO_SLOT, null);
    }

    public static TabletRef slot(int inventorySlot) {
        return new TabletRef(Kind.SLOT, inventorySlot, null);
    }

    public static TabletRef block(BlockPos pos) {
        return new TabletRef(Kind.BLOCK, NO_SLOT, pos);
    }

    public boolean isBlock() {
        return kind == Kind.BLOCK;
    }

    /** Decoding an out-of-range {@link Kind} ordinal throws (connection
     * drop) — the standard enum-codec failure mode; addons putting refs
     * on their own wire inherit it. */
    public static final StreamCodec<RegistryFriendlyByteBuf, TabletRef> STREAM_CODEC =
            StreamCodec.composite(
                    NeoForgeStreamCodecs.enumCodec(Kind.class), TabletRef::kind,
                    ByteBufCodecs.VAR_INT, TabletRef::slot,
                    ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ref -> Optional.ofNullable(ref.pos()),
                    (kind, slot, pos) -> new TabletRef(kind, slot, pos.orElse(null)));
}
