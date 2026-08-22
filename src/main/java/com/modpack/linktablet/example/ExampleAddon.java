package com.modpack.linktablet.example;

import com.modpack.linktablet.api.RegisterTabletProgramsEvent;
import com.modpack.linktablet.api.TabletAddonData;
import com.modpack.linktablet.api.TabletProgram;
import com.modpack.linktablet.api.TabletRef;
import com.modpack.linktablet.api.client.RegisterTabletProgramClientsEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * DEV-ONLY example addon (excluded from the shipped jar, like tools/):
 * a "Dice" program registered through ONLY the public {@code api/}
 * package — living documentation for addon authors, and a regression
 * test for the whole registration → store → screen → overlay → kiosk
 * face path. OPT-IN via {@code -Dlinktablet.example=true} (see
 * LinkTabletMod's constructor) so normal dev runs keep a clean store
 * shelf; flip it on whenever the API changes. A real addon does
 * exactly this from its own mod class on its own mod event bus.
 * User-verified in dev 2026-07-27 ("dice works").
 */
public final class ExampleAddon {

    /** The common half: identity + store metadata. A real addon would
     * use translatable components; literals keep the example lean. */
    public static final TabletProgram DICE = new TabletProgram() {
        @Override
        public String key() {
            return "linktablet_example:dice";
        }

        @Override
        public Component displayName() {
            return Component.literal("Dice");
        }

        @Override
        public Component storeDescription() {
            return Component.literal("Roll a six-sided die.");
        }

        @Override
        public int chipColor() {
            return 0xFFF5F1E8;
        }

        @Override
        public ResourceLocation iconItem() {
            return ResourceLocation.parse("minecraft:bone_block");
        }
    };

    /** Mod-bus listener (both sides). */
    public static void registerPrograms(RegisterTabletProgramsEvent event) {
        event.register(DICE);
    }

    /** Mod-bus listener (client only — the event never fires on a
     * dedicated server; the client classes load lazily from here). */
    public static void registerClients(RegisterTabletProgramClientsEvent event) {
        ExampleAddonClient.register(event);
    }

    /** Pouch key = the program key; pouch layout {@code { roll: int }}. */
    public static final String POUCH_ROLL = "roll";

    /** Client → server: "this tablet rolled N". Persists into the
     * tablet's pouch so a wall tablet's face remembers across pickup,
     * re-place, and reload — the API v2 end-to-end template. */
    public record RollPayload(TabletRef ref, int roll) implements CustomPacketPayload {
        public static final Type<RollPayload> TYPE = new Type<>(
                ResourceLocation.fromNamespaceAndPath("linktablet_example", "roll"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RollPayload> STREAM_CODEC =
                StreamCodec.composite(
                        TabletRef.STREAM_CODEC, RollPayload::ref,
                        ByteBufCodecs.VAR_INT, RollPayload::roll,
                        RollPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Mod-bus listener (both sides): the example's own registrar — a
     * real addon registers its payloads exactly like this. */
    public static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(RollPayload.TYPE, RollPayload.STREAM_CODEC,
                ExampleAddon::handleRoll);
    }

    private static void handleRoll(RollPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        int roll = Math.max(1, Math.min(6, payload.roll()));
        TabletAddonData.resolve(player, payload.ref()).ifPresent(tablet -> {
            CompoundTag data = tablet.get(DICE.key());
            data.putInt(POUCH_ROLL, roll);
            tablet.set(DICE.key(), data);
        });
    }

    private ExampleAddon() {
    }
}
