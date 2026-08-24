# Making apps for the Link Tablet

Since 1.10.0 the Link Tablet is a little OS: a Home screen of apps, an
App Store, and a public API that lets **your mod add its own app**.
A registered app gets, for free:

- an **App Store row** (name, icon, description, Get/Remove),
- a **Home screen tile** players can add to any tablet,
- its **screen** opening from tiles, from taps on placed tablets, and
  from the pinned overlay,
- optionally a **pinned HUD overlay** pane and a **custom face** drawn
  on placed tablets (walls, merged multi-tablet displays, and swivel
  mounts included).

Everything below compiles against `com.modpack.linktablet.api` — the
only package with a stability guarantee (see [Stability](#stability)).

## Setup

Add the mod as a compile dependency. The easiest source is the
Modrinth maven:

```gradle
repositories {
    maven { url = "https://api.modrinth.com/maven" }
}
dependencies {
    implementation "maven.modrinth:redstone-link-tablet:1.14.0"
}
```

And declare the dependency in your `neoforge.mods.toml`:

```toml
[[dependencies.yourmodid]]
modId = "linktablet"
type = "required"
versionRange = "[1.10.0,)"
ordering = "NONE"
side = "BOTH"
```

Use versionRange = "[1.14.0,)" if you need API v2 (per-tablet state or
TabletRef); "[1.10.0,)" is enough for a pure screen/overlay/face app.

**Your addon must be installed on both server and client.** Programs
persist on tablets server-side; a server that doesn't know your app
quietly drops it from rosters (see [Degradation](#degradation)).

## Step 1 — register the program (common, both sides)

Implement `TabletProgram` and register it during
`RegisterTabletProgramsEvent`, which Link Tablet fires **on your mod's
event bus** during common setup:

```java
public static final TabletProgram DICE = new TabletProgram() {
    @Override public String key() { return "yourmodid:dice"; }
    @Override public Component displayName() {
        return Component.translatable("program.yourmodid.dice");
    }
    @Override public Component storeDescription() {
        return Component.translatable("program.yourmodid.dice.desc");
    }
    @Override public int chipColor() { return 0xFFF5F1E8; }
    @Override public ResourceLocation iconItem() {
        return ResourceLocation.parse("minecraft:bone_block"); // or null
    }
};

// in your mod's constructor:
modEventBus.addListener((RegisterTabletProgramsEvent e) -> e.register(DICE));
```

Rules for `key()`:

- It must be a **namespaced id** (`"yourmodid:name"`); the
  `linktablet` namespace is reserved and registration throws on it,
  on malformed ids, and on duplicates.
- The key is your app's **permanent identity** — tablets store it in
  rosters, kiosk navigation, overlay pins, and the resume preference.
  Renaming it orphans every tablet that stored it. Pick once.

`chipColor` paints the launcher tile chip; `iconItem` (nullable) draws
an item on it. `displayName`/`storeDescription` feed the tile label
and the App Store row.

## Step 2 — register the client half (client only)

Implement `TabletProgramClient` and register it during
`RegisterTabletProgramClientsEvent` (fired on your mod bus during
client setup, after all programs exist):

```java
// client-only registration; guard the listener however you guard
// client code (e.g. only add it when FMLEnvironment.dist.isClient())
modEventBus.addListener((RegisterTabletProgramClientsEvent e) ->
        e.register(DICE.key(), new TabletProgramClient() {
            @Override
            public Screen createScreen(ProgramHost host) {
                return new DiceScreen(host);
            }

            @Override // optional — omit for "can't be pinned"
            public OverlayContent createOverlay(ProgramHost host) {
                return new DiceOverlay();
            }

            @Override // optional — omit for the default label face
            public TabletFacePainter facePainter() {
                return MyMod::paintDiceFace;
            }
        }));
```

A program without a client still shelves in the store but its tile
opens nothing — always register both halves.

### The screen

`createScreen` returns a plain vanilla `Screen`. The `ProgramHost`
you're handed is the tablet it runs on:

- `host.theme()` — the tablet's `ScreenTheme` (public color fields);
  draw with it and your app matches the player's chosen skin.
- `host.tabletName()` — the tablet's (anvil) name for titles.
- `host.goHome()` — call this from your screen's `onClose()` so ESC
  returns to the launcher like the built-in apps (recommended).
- `host.isPinned()` / `host.togglePin()` — offer a pin button if you
  provide overlay content.

The host stays live — read through it per frame rather than caching.

### The pinned overlay (optional)

`OverlayContent` is the body pane of the floating mini-tablet window.
The window owns all chrome (frame, title, drag, close, scroll); you
draw rows and handle clicks in the area it gives you:

- `height(rowWidth)` — your unclipped content height; the window
  sizes and scrolls by it.
- `render(...)` — `top` is already scroll-shifted; use
  `clipTop`/`clipBottom` only to skip fully hidden rows.
- `mouseClicked(...)` — only called while the tablet is reachable.

Right-clicking the overlay opens your full screen automatically.

### The kiosk face (optional)

`facePainter()` returns a `TabletFacePainter` that draws your app on
PLACED tablets every frame — a wall clock, a live readout, whatever.
You paint through a `TabletFaceContext`:

- Coordinates are **glass texels**: `(0,0)` top-left,
  `width() × height()` the extent. A standalone tablet's glass is
  10×12; merged walls and content rotation change it — always lay
  out relative to the reported size. One block face is 16 texels.
- `fill(u, v, w, h, argb)`, `item(stack, centerU, centerV, size)`,
  `text(str, u, top, height, argb, centered, outline)` — calls are
  **buffered** and flushed in the renderer's mandatory pass order, so
  paint in whatever order reads best; you cannot corrupt the render
  batch from here. Within each kind, later calls draw on top.
- `theme()`, `backlit()`, `partialTick()` for style and animation.
  Addons wanting per-tablet face state read it from the tablet's
  pouch — see *Per-tablet state* below
  (`TabletAddonData.read(ctx.blockEntity(), key)`); data attachments
  on the block entity do NOT survive pickup/placement.

Tapping the glass on your app's face opens your screen; tapping the
bezel ring goes Home. You don't implement either — it's OS behavior.

## Step 3 — talk to your server side (API v2, 1.14.0)

Addon screens run on the client; anything that changes the world or
needs authority runs on YOUR mod's server side through YOUR payloads —
the OS doesn't proxy them. What it does give you is the identity of the
tablet: `host.tablet()` returns a `TabletRef` (held in a hand, sitting
in an inventory slot, or placed at a block position) with a
`STREAM_CODEC`, so you can put it on your wire:

```java
// client — in your screen
TabletRef ref = host.tablet();
if (ref != null) PacketDistributor.sendToServer(new MyPayload(ref, ...));

// server — in your payload handler
TabletAddonData.resolve(serverPlayer, payload.ref()).ifPresent(tablet -> {
    // tablet.blockEntity() / tablet.stack(), tablet.canConfigure(player), pouch below
});
```

`tablet()` is nullable only for hosts that predate API v2 — the OS
always supplies one.

`resolve` applies the OS's own reachability rules (loaded, within
interaction distance, is a tablet, merged wall → controller) and returns
empty otherwise — treat empty as "nothing to do", never as an error.

## Per-tablet state: the pouch (API v2, 1.14.0)

Every tablet carries an **addon data pouch**: one opaque `CompoundTag`
per program key, stored by the OS on the item and the block entity,
carried across placing and picking up, synced to clients, and never
inspected or pruned (an uninstalled addon's pouch waits for it).

```java
CompoundTag data = tablet.get(DICE.key());   // a copy; empty when unset
data.putInt("roll", 4);
tablet.set(DICE.key(), data);                // persist + sync; null/empty removes
```

Client side (kiosk faces, tiles), read straight off the synced object:
`TabletAddonData.read(ctx.blockEntity(), DICE.key())` or
`TabletAddonData.read(stack, DICE.key())`.

Gate your own configuration actions on `tablet.canConfigure(player)` —
that is the OS's screen-lock rule (a locked wall tablet takes config
only from a wrench-holder); plain "use" actions don't ask. Keep your
pouch small and own its format — the OS has no opinion about what's
inside.

## Degradation

Stored keys degrade gracefully when your addon is missing (removed,
or never installed server-side):

- Roster entries with unknown keys are silently dropped — they come
  back when the addon returns.
- A placed tablet showing an unknown program falls back to the
  launcher.
- An overlay pin for an unknown program falls back to the signals
  pane.

Nothing crashes and no data is rewritten, so "addon uninstalled for a
session" is safe.

## Stability

`com.modpack.linktablet.api` is **append-only**: interfaces only ever
grow (new methods arrive with default implementations); existing
signatures never change or vanish. `LinkTabletApi.API_VERSION` (an
`int`, currently `2` — see `LinkTabletApi` for what each version added)
bumps once per release that grows the surface —
assert a minimum at runtime if you depend on later additions.
Anything outside `api/` is internal and may change without notice —
if you need something that isn't exposed, open an issue instead of
reaching in.

## Reference example

The repo carries a complete worked example — a Dice app with screen,
overlay, and kiosk face, written against only the API:
[`src/main/java/com/modpack/linktablet/example/`](../src/main/java/com/modpack/linktablet/example/).
It's excluded from the shipped jar; in a dev checkout it registers
when launched with `-Dlinktablet.example=true`. Since 1.14.0 the Dice
example also persists its last roll in a pouch through its own tiny
payload — the end-to-end template for API v2.

Questions, requests for more API surface, or a cool app to show off:
[GitHub issues](https://github.com/FryD420/redstone-link-tablet/issues)
are open.
