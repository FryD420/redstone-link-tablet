# Addon API v2 — tablet identity + addon data pouch (2026-08-21)

Link Tablet **1.14.0**, `LinkTabletApi.API_VERSION` 1 → **2**. Driven
by the first external addon, *Link Tablet: Crafting Grid*
(`DEV/linktablet-rsgrid-mod`, spec
`docs/superpowers/specs/2026-08-21-crafting-grid-app-design.md`
there): a Refined Storage grid app that needs per-TABLET state (which
RS network a wall tablet is linked to) and a way to tell its server
side which tablet a tap came from. Neither exists in API v1 — the
host only exposes theme/name/nav/pin, and addon state has nowhere to
live that survives place/pickup.

Append-only, per the `api/` contract: new types, new methods with
defaults, nothing changed or removed. Every existing addon and every
stored tablet keeps working untouched.

## 1. `TabletRef` — which tablet (common, `api/`)

```java
public record TabletRef(Kind kind, int slot, @Nullable BlockPos pos) {
    public enum Kind { MAIN_HAND, OFF_HAND, SLOT, BLOCK }
    public static TabletRef hand(InteractionHand hand);
    public static TabletRef slot(int inventorySlot);
    public static TabletRef block(BlockPos pos);
    public static final StreamCodec<RegistryFriendlyByteBuf, TabletRef> STREAM_CODEC;
    /** Inventory slot index for item refs (selected hotbar slot for
     *  MAIN_HAND is resolved server-side; OFF_HAND = 40), -1 for BLOCK. */
}
```

It is the public twin of `ModNetworking.SignalTarget` (hand / slot /
block) — the same three shapes the OS already routes every payload
by. Addons put it on their own wire; the OS never sees their packets.
`ProgramHostImpl` builds it from its `SignalView` (`Hand` → hand,
`Slot` → slot, `Block` → pos). For merged surfaces the client may
carry a member pos; server resolution maps to the controller (§3).

## 2. `ProgramHost.tablet()` (client, `api/client/`)

```java
/** The tablet this program runs on — pass it to your server side. */
default TabletRef tablet() { return null; }   // the OS always supplies one
```

Default for the append-only rule (nobody else implements
`ProgramHost`, but the contract is the contract). `ProgramHostImpl`
implements it from the live view supplier, so a pinned overlay whose
tablet moved slots reports the current slot.

## 3. `TabletAddonData` + `TabletHandle` — the pouch (common, `api/`)

Every tablet gains an **addon data pouch**: a map `programKey →
CompoundTag`, opaque to the OS, keyed by the addon's program key.

```java
public final class TabletAddonData {
    /** Server: the tablet a ref points at for this player, or empty
     *  when it isn't a reachable tablet (unloaded / too far / not a
     *  tablet / slot out of range). Block refs resolve to the merged
     *  surface's CONTROLLER. */
    public static Optional<TabletHandle> resolve(ServerPlayer player, TabletRef ref);
    /** Client-safe reads for faces/tiles: a COPY of the pouch, empty
     *  compound when unset. */
    public static CompoundTag read(ItemStack tablet, String programKey);
    public static CompoundTag read(BlockEntity tablet, String programKey);
}

public interface TabletHandle {
    TabletRef ref();
    CompoundTag get(String programKey);            // copy; empty when unset
    void set(String programKey, @Nullable CompoundTag data); // null/empty = remove; persists + syncs
    /** The OS's screen-lock rule: wall tablets that are locked accept
     *  config changes only from a wrench-holder; item tablets always
     *  true. Addons gate their own "config" actions on it; "use"
     *  actions never ask. */
    boolean canConfigure(ServerPlayer player);
    @Nullable BlockEntity blockEntity();           // block refs (controller); null for items
    ItemStack stack();                              // item refs (live stack); EMPTY for blocks
}
```

Pouch size: a `CompoundTag` per key, no OS-side cap beyond vanilla's
packet/NBT limits — addons own their sizes. Unknown keys are NEVER
pruned (an uninstalled addon's data survives until it returns).

## 4. Storage (the only OS-internal change)

- New data component `linktablet:addon_data`
  (`Codec.unboundedMap(Codec.STRING, CompoundTag.CODEC)`, stream codec
  via `ByteBufCodecs.map`), registered in `ModDataComponents`;
  `TabletItem` stacks carry it; absent = empty.
- `TabletBlockEntity`: field `Map<String, CompoundTag> addonData`;
  NBT key `"addon_data"` (compound of compounds, written only when
  non-empty) in `saveAdditional`/`loadAdditional`; `loadFromItem`
  (component → field) and `toItemStack` (field → component) complete
  the place/pickup round trip; included in the update tag so faces
  can read it client-side. `set` calls `setChanged()` + the explicit
  per-player sync used elsewhere (bulk `sendBlockUpdated` is the
  ghost-role trap).
- Resolution reuses the one `SignalTarget` resolver in
  `ModNetworking` (distance budget, loaded check, TabletItem check,
  `resolveController()`); `canConfigure` IS `configAllowed`. No
  forks — `TabletAddonData` is a thin public wrapper over both.
- Registrar: no new payloads → string unchanged ("24"). A new
  DataComponentType is a registry-sync change: **1.14.0 pairs only
  with 1.14.0** (note it in the changelog).

## 5. Docs + example

- `docs/API.md`: new section "Per-tablet state" (pouch) and
  "Talking to your server side" (`TabletRef`), dep-pin example →
  1.14.0, `API_VERSION` 2.
- The dev-only `example/` Dice addon gets the regression coverage:
  it stores `lastRoll` in its pouch (`linktablet_example:dice` → `{
  roll: int }`) through a tiny payload carrying `TabletRef`, and the
  kiosk face reads it via `TabletAddonData.read(blockEntity, key)` —
  so rolling on a wall tablet persists across pickup/place and across
  reloads. That exercises every new surface end to end; run with
  `-Dlinktablet.example=true`.

## 6. Test matrix

1. `tablet()` reports MAIN_HAND / OFF_HAND / SLOT(n) (pinned overlay
   tablet in slot 5 → 5; moved to 7 → 7 without re-pinning) /
   BLOCK(pos); member tap on a 2×2 wall → resolve gives the controller.
2. Dice pouch: roll on held → value in item component (`/data get
   entity @s SelectedItem`); place → face shows it; pick up → still
   there; re-place → still there; world reload → still there.
3. Unknown pouch key survives: write `{"foo:bar":{x:1}}` via the
   item component, place/pickup/reload — still present.
4. Locked wall: `canConfigure` false without a wrench, true with;
   held tablet always true.
5. Out-of-range / unloaded / not-a-tablet refs → `resolve` empty,
   nothing thrown; malformed slot index → empty.
6. Existing 1.13.0 worlds/tablets load clean; every API v1 addon
   (Dice as it was) compiles and runs unchanged.
7. `runServer` boot gate (new common classes), dedicated pass of 1–4.

## Out of scope

Per-player addon prefs (addons use `ClientPrefs`-style files of their
own); addon payload transport through the OS (addons register their
own); pouch versioning/migration helpers (addons own their formats).
