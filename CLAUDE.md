# Create: Redstone Link Tablet

NeoForge 1.21.1 (21.1.233) addon for Create 6.0.10. Adds the "Link Tablet"
(`linktablet:tablet`) — a handheld/placeable device whose "signals"
(app-style toggles, class `Signal`) transmit on Create's Redstone Link
network. Since 1.10.0 the tablet is an "OS": a launcher home screen of
programs (`Program` enum), with the signal grid as the first program —
"app" means launcher program, "signal" means a grid entry. The
apps→signals rename (2026-07-27) covered code, wire ids (registrar
"13"→"14"), and UI; the DISK keys are frozen forever: component
`tablet_apps`, BE NBT `"apps"`.

- Mod id `linktablet`, package `com.modpack.linktablet`. The project folder is
  still named `signaltablet-mod` — old name, intentional, do not rename.
- GitHub: https://github.com/FryD420/redstone-link-tablet (author FryD42; the
  GitHub account is FryD420). License MIT.
- Published on CurseForge (slug `create-redstone-link-tablet`) and Modrinth
  (slug `redstone-link-tablet` — note the slugs differ). Listing text lives in
  `docs/DESCRIPTION.md`, listing images in `docs/images/`.
- Current status and roadmap: `docs/NEXT_SESSION.md`.

## Build and run

- `./gradlew build` → jar at `build/libs/linktablet-<version>.jar`.
  `./gradlew runClient` launches a dev client (offline player "Dev").
- If `java` isn't found in a fresh shell, reload the machine PATH first:
  `$env:Path = [Environment]::GetEnvironmentVariable('Path','Machine') + ';' + [Environment]::GetEnvironmentVariable('Path','User')`
- Dev dedicated server has RCON enabled; player "Dev" is opped. RCON
  credentials are in local Claude memory, not in this repo.
- Version lives only in `gradle.properties` (`mod_version`); mods.toml gets it
  via Gradle expansion.
- `./gradlew test` (also part of `build`) runs the JUnit 5 suite
  (`src/test/java`): PURE logic only — Minecraft value types (Vec3,
  BlockPos, CompoundTag/NbtOps, Codec) are fine; registries, Bootstrap,
  blocks/BEs and client classes are not (no FML boot). Logic worth
  testing lives in classes that extend nothing from Minecraft
  (`SurfaceRules`, `browser/*`, `PaintCanvas.cellPx`).
- MCEF (Browser, 1.15.0) dev convention: the jar
  (`mcef-neoforge-2.1.6-1.21.1.jar`, Modrinth version id `euXLgkSB`)
  lives in `run/mods-off/` and moves into `run/mods/` only for MCEF
  client sessions — `run/` is shared with `runServer`, which must stay
  production-shaped (no MCEF). The first MCEF client run downloads
  Chromium (~119 MB) into `build/mcef-libraries`; `clean` wipes it.
- Two-client test (browser walls): `runServer` (MCEF in `run/mods-off`),
  then `runClientA` (player Dev, op) and `runClientB` (Dev2, not op).
  Both have their own game dirs (`runs/clientA|B`, MCEF jar in each
  `mods/`), share one natives download via `runs/build`, and join
  `localhost:25565` by themselves. NeoForge 21.1 writes server configs
  to `run/config/linktablet-server.toml` (`<world>/serverconfig/` only
  holds per-world overrides).

## Technical gotchas

- Block models with transparent overlay textures NEED `"render_type": "minecraft:cutout"`.
- Tablet textures occupy sprite cols 2–13, rows 1–14; row 0 and cols 0–1 are transparent.
- `StreamCodec.composite` maxes out around 6 fields — `Signal` (pre-1.10
  name `SignalApp`) uses a hand-rolled stream codec; extend that, don't
  switch back to composite.
- GUI vertical budget is 240 units (dev window at GUI scale 2); the edit screen
  already uses all of it.
- Create 6.x import quirk: `Couple` is `net.createmod.catnip.data.Couple`
  (older Create used `com.simibubi.create.foundation.utility.Couple`) — see
  `compat/VirtualTransmitter.java`.
- Live-screen rendering (1.2.0): `client/render/` holds the BER + BEWLR;
  shared geometry/click math in `block/TabletScreenMath.java` (one source of
  truth for renderer AND server hit-test — keep them together). Placed-screen
  chrome (1.5.1) is quad bevel EMULATION of the GUI look — NEVER sample the
  chrome atlas in the world pass (second RenderType kills the shared batch;
  the art aliases at 2-texel tiles). Hairline layers are reserved: frame
  0.5x, plaque bevels 1.5x, grid chip 1.75x, list groove 2.75x, grid
  groove 3.25x (icons 3.5x, text 4x); bevels auto-skip cells under 1.2
  texels, and grid tiles under 2.6 texels keep the classic full-color
  pip instead of the plaque+chip look. Screen quads
  must bleed ~0.5 texel under the bezel ring or the baked art shimmers
  through the seam. The chunk mesh bakes the case tint, so the BE forces a
  client re-render in `onDataPacket` (tint arrives after the placement
  rebuild). The item model is a `builtin/entity` stub; real geometry is
  standalone-baked `tablet_base(_lit).json` via `ModelEvent.RegisterAdditional`.
- NEVER interleave custom-RenderType quads with nested item rendering in one
  loop: an item model needing a non-fixed render type ends the shared buffer
  batch, killing the cached VertexConsumer ("Not building!" crash — only
  surfaces with modded icons, not vanilla ones). Draw all quads, then all
  icons, then all text (see TabletScreenRenderer.render; font rendering has
  its own render types, so labels are a third pass — 1.3.0 extension of the
  1.2.1 rule).
- Dynamic screen grid (1.3.0): `TabletScreenMath.gridLayout(appCount)` is the
  ONLY count→cols×rows table; renderer and server hit-test both call it —
  never duplicate the breakpoints.
- Multiblock surfaces (1.7.0): the merged screen is ONE CONTINUOUS
  panel — content space runs unbroken across members
  (`surfaceGlassW/H`, tiles/rows flow over block seams), drawn by the
  controller at `MERGED_SCREEN_HEIGHT` (above the bezel lips) covering
  the FULL block faces, with a case-tint bezel band + skirt walls.
  `TabletScreenMath.surfaceLayout` is the only density table; hit-test
  converts member UV → continuous coords (`+16·dx` BEFORE the rotation
  swizzle — `logicalSurfaceUFromRay` for drags, never add offsets
  after). Formation runs ONLY from scheduled block ticks
  (`TabletSurfaceScanner`): `TabletBlock.onPlace` must keep skipping
  LIT-only state changes or `updateLit`'s setBlock recurses (stack
  overflow). Role changes MUST sync via the explicit per-player BE
  packet in `setSurfaceRole` — bulk same-tick `sendBlockUpdated`s hit
  vanilla's batched path, which DROPS BE data (ghost-role bug).
  `onLoad` self-heals stale parts AND controllers (`surfaceIntact`).
  Solo screens (1.7.0): `solo_screen` BE flag (GUI chain-link button,
  `SurfaceLinkPayload` → `TabletSurfaceScanner.setLinked`) — the
  scanner flood SKIPS solo BEs and a solo origin sheds stale roles;
  unlinking a merged surface marks EVERY member solo (no auto
  re-merge). Block-only, never on the item.
- Swivel mount (1.8.0): `MOUNTED` blockstate + BE pitch/yaw floats —
  mounted tablets use the VECTOR-basis path in `TabletScreenMath`
  (`mountBasis` is the one derivation feeding renderer AND both hit
  paths; taps/drags re-intersect the EYE RAY with the glass plane
  because hit locations sit on the coarse voxel box). Mounted never
  merges (scanner skips like solo). Mounted wrench map: glass = re-aim
  at the clicker's eyes, bezel ring = landscape flip (ANY face — the
  basis honors LANDSCAPE everywhere), sneak-wrench glass = content
  rotate, sneak-wrench elsewhere = pickup. Chunk model goes EMPTY
  (`tablet_empty`), the BER draws stand + hand-tinted case model +
  screen, and SurfaceHighlight hides the coarse selection box. Mount
  angles are block-only (never on the item); the mount drops as its
  own item.
  Rotation on merged: square = quarter turns, oblong = half turns
  (`effectiveRotation` clamps); wrench ANYWHERE on a merged face
  rotates (bezel clicks are hidden traps under the panel) — sneak-
  wrench/break to restructure. Parts render/transmit nothing; roles
  never travel on the item; placement auto-adopts a coplanar
  neighbor's FACING/LANDSCAPE. TEMP debug logging ("linktablet-
  surface" logger, scanner + BE loadAdditional) MUST be stripped
  before release.
- Themes (1.3.0): `theme/ScreenTheme` — DARK must stay byte-identical to the
  pre-1.3.0 hardcoded colors and is never persisted (no component, no NBT),
  so 1.2.x tablets stay untouched. The theme STREAM_CODEC is ordinal-based:
  append-only, and every appended constant needs a registrar bump (CREATE/
  "Parchment" drove "7"→"8"). `textShadow` is derived from the id — light
  surfaces (LIGHT, CREATE) opt out in the ctor.
- GUI chrome (1.5.0): all screen SURFACES blit `textures/gui/chrome.png`
  through `client/screen/chrome/Chrome`; region coords live ONLY in
  `ChromeAtlas` (shared with the generator — regen the atlas with
  `./gradlew chromeTool`, F3+T reloads it in a running client). Tinting is
  shader-color multiply (`GuiGraphics.setColor`): surfaces are authored
  near-white so theme/signal colors multiply in; wood rails are full-color and
  NEVER tinted. Mechanisms (switches, pips, glyphs, value bars, swatches)
  stay procedural `fill()` on purpose. NineSlice TILES edges/centers (never
  stretches). ChromeEditBox callers construct inset by (4,5)/(w-8,h-10) so
  the painted ink-well matches the old bordered-EditBox rect.
- Ponder 1.0.82 API is builder-style: `overlay().showControls(vec, Pointing,
  ticks).rightClick()` (no InputWindowElement); `Pointing` lives in
  `net.createmod.catnip.math`. Plugin registered via `PonderIndex.addPlugin`
  in `FMLClientSetupEvent`. The scene schematic
  `assets/linktablet/ponder/tablet.nbt` is regenerated with
  `./gradlew nbtTool --args="gen <path>"` (space-free path — Gradle splits
  args on spaces; the tools/ class is excluded from the shipped jar).
- Ponder text is LANG-KEY based at runtime: the inline strings in scene code
  only feed datagen (which this project doesn't run). Every `scene.title` and
  `.text(...)` needs a manual en_us.json entry —
  `linktablet.ponder.<sceneId>.header` and `.text_<n>`, where n follows the
  program order of `.text()` calls. Reordering scene text beats means
  renumbering the lang keys.
- Frequencies (1.4.0): `Frequency` stores two full ItemStacks (count forced
  to 1); channel identity DELEGATES to Create's
  `RedstoneLinkNetworkHandler.Frequency` (item + dyed_color component only —
  other components are ignored, matching Create's network exactly). Pre-1.4.0
  NBT (`item1`/`item2` item IDs) decodes forever via the LEGACY_CODEC
  alternative in `Frequency.CODEC` — never remove it. The ponder schematic
  still carries legacy-format NBT on purpose (free regression test).
- Create fan processing picks ONE type per position by priority (descending;
  SPLASHING=400). `compat/TabletWashingType` (500) shadows splashing in water
  and therefore MUST delegate everything that isn't a dyed tablet back to
  `AllFanProcessingTypes.SPLASHING` — a water-valid type that doesn't
  delegate silently kills sand→clay etc.
- Screen content rotation (1.4.0): quarter-turn count lives on the BE
  (`screen_rotation`, 0 never persisted, SCREEN_ROTATION component for the
  item round-trip). `TabletScreenMath` owns the transform — `glassW/H(rot)`,
  `gridLayout(count, rot)`, and the inverse swizzle inside `hitPip` — and the
  renderer's center-pivot pose rotation must stay in lockstep with it. Held
  items always render rotation 0.
- Slider signals (1.4.0): `active` is DERIVED from `strength > 0` and never
  user-toggled — that's what keeps the transmitter collectors'
  `active && !momentary` rule working unchanged. `sanitized()` enforces it.
  1.5.0 adds `sliderMin`/`sliderMax` (defaults 0/15, optionalFieldOf so old
  NBT and untouched sliders serialize unchanged): `Signal.
  valueFromFraction`/`fillFraction` are the ONLY drag→value and
  value→bar-position mapping sites — every consumer (GUI drags,
  BlockSliderDrag, TabletBlock click-to-set, both renderers) goes through
  them. min > 0 means always transmitting (no off notch, user decision);
  numerals always show ABSOLUTE strength while bars/knobs are
  range-relative. `withSliderValue` clamps into the range server-side.
- `TabletScreenMath` also owns the screen LAYOUT constants (SPACE, tile
  helpers, `sliderInset`, `sliderBarU`): the renderer draws through them and
  the slider drag maps the crosshair against them — three consumers, one
  source; never fork the numbers.
- Placed-tablet slider drags are CLIENT-driven: `client/BlockSliderDrag`
  projects the look-ray onto the screen's infinite plane each tick
  (`TabletScreenMath.logicalUFromRay`) and sends `SetSliderPayload`s; it also
  cancels the repeating use-key while dragging so neighbors can't be clicked.
  The server only ever sees validated payloads.

- Addon API (1.10.0): `api/` is a PUBLIC COMMITMENT — append-only
  (new interface methods need defaults; never change/remove
  signatures), `LinkTabletApi.API_VERSION` bumps per released growth.
  Programs persist by STRING KEY everywhere (roster component/BE NBT,
  kiosk `screen_program`, both nav payloads, prefs, pin descriptors);
  the pre-API int forms decode forever via type-sniffs in
  `TabletBlockEntity.loadAdditional` and the HOME_APPS Either-codec —
  never write ids again. `Programs` is the one unified table (enum +
  addons, frozen after `RegisterTabletProgramsEvent` in common setup);
  built-in dispatch stays `instanceof Program` switches, addons go
  through `ProgramClients`. Addon kiosk faces draw ONLY through the
  buffered `TabletFaceContext` (renderAddonFace flushes fills→items→
  text, structurally enforcing the three-pass rule). The dev-only
  example addon (`example/`, jar-excluded like tools/) must import
  ONLY `api/` + vanilla — it's the API's regression test, OPT-IN via
  `-Dlinktablet.example=true` (user decision: keep the dev store
  shelf clean; enable it whenever the api/ surface changes).

- Addon API v2 (1.14.0): `api/TabletRef` (hand/slot/block — the public
  twin of `ModNetworking.SignalTarget`) + `ProgramHost.tablet()`, and
  the addon data POUCH: component `addon_data` / BE NBT `"addon_data"`
  (`Map<String programKey, CompoundTag>`, frozen disk form, absent =
  empty, unknown KEYS never pruned (malformed non-compound values are
  dropped on load)), round-tripped in
  `loadFromItem`/`toItemStack` like `twitch_channel`, synced via the
  normal update tag. `TabletAddonData.resolve` is a thin wrapper over
  `ModNetworking.addonHandle`, which reuses the ONE SignalTarget
  resolver + `holdingWrench` (now package-private) — never fork those
  rules. A new DataComponentType is a registry-sync change: 1.14.0
  pairs only with 1.14.0 even though the registrar stays "24". The Dice
  example's pouch-backed roll is the API v2 regression test
  (`-Dlinktablet.example=true`).

- Signal links (1.10.0): `Signal.linkId` is minted ONLY in
  handleUpsert's ensure-ids pass (clients always send 0; the server
  restores the stored id BEFORE `sanitized()` so self-link pruning
  sees it). `SignalLinks.propagate` is the ONE traversal — both
  mutation sites (handleToggle + TabletBlock's tap branch) call it,
  never fork it. Targets resolve by id; id 0 never matches. v1 scope:
  toggle sources only; toggle targets chain, timer targets fire and
  are terminal, momentary/slider skipped. Signals may have EMPTY
  frequencies when they carry links (scene masters — the upsert gate
  is freqs-OR-links; empty-freq rendering is safe, the launcher's
  synthetic tiles prove it). Registrar "18".
- Follow mode (1.10.0): `followPowered` is TRANSIENT (neighborChanged
  + onLoad re-derive, never NBT); the BE ticker is gated on the
  MOUNTED blockstate in `TabletBlock.getTicker` (chunks rebuild
  tickers on state change — unmounted tablets never tick). The
  2° threshold in followTick is the packet-spam guard (aimAt syncs
  the FULL BE NBT). Renderer glides via `renderPitch/renderYaw`
  (client fields on the BE) but hit tests keep `mountBasis()` from
  the synced angles — pixels may trail clicks mid-glide BY DESIGN;
  never lerp the hit basis.

- Sable/Create-Aeronautics compat (1.10.1): a physicalized tablet's
  `worldPosition` is a Sable PLOT coordinate (~20.5M blocks out) while
  players stay in world space — every mounted ray path, payload
  range check, and sound position must localize through
  `compat/SableCompat` (reflection soft-dep, jar-in-jar `Pose3dc`, no
  compile dep — the shim self-disables on any bind failure).
  BIND RULE (1.10.2): `findStatic`/`findVirtual` with explicit
  MethodTypes, NEVER `getMethod` — reflection's method enumeration
  resolves every overload's parameter types, and `getContainer
  (ClientLevel)` kills NeoForge's dist cleaner on DEDICATED servers
  (1.10.1 shipped broken there; singleplayer masked it — always
  boot-check compat via `runServer` too, run/ is shared).
  `localizeNear` is the one auto-detect rule (points near the block
  pass through free); look VECTORS can't self-detect — transform them
  iff the paired eye moved (`==` check). `computeAim`'s 32-block guard
  is the backstop: never let a frame-mismatched aim be stored. Sable's
  interaction dispatch itself works — only coordinates mix. Dev repro:
  CA + Sable jars live in `run/mods`; physics assembler on a block,
  activate.

- Create link receivers (1.10.2): Create's `addToNetwork` evaluation
  pushes the current power into the new member ONLY if it's a
  `LinkBehaviour` (bytecode-checked, 6.0.10 `updateNetworkOf` — the
  general loop skips the actor), so `VirtualReceiver.readInitial()`
  must follow every `addToNetwork` or a receiver joining a static
  channel reads 0 until the next change (the "frozen placed gauge").
  Also: a tablet ITEM in any inventory transmits its toggled-ON
  signals from the player every tick — in creative, placing keeps the
  item, and the phantom copy pins receivers at max (three
  "bug" reports in one day were this; it's stacked-transmitter
  behavior working as designed). Since 1.13.0, dropping the spare
  copy does NOT silence it — see the dropped-tablet bullet below.

- Frequency Monitor (1.11.0): `MonitorChannels.channelsOf` is the ONE
  channel table (probes in stored order, then signal freqs, then
  gauge freqs, deduped by Create identity) — the server scanner
  (`compat/MonitorScanner`), BE summaries, kiosk face renderer, and
  GUI all index against the same derived list; index-mapped wire
  forms depend on that ordering, never fork it. Probes are a LIST
  (cap `MonitorChannels.MAX_PROBES` 8, `SetProbePayload` replaces the
  whole list; the single-Frequency dev format decodes as a one-entry
  list). Range math runs on RAW positions (Create's own
  `RedstoneLinkNetworkHandler.withinRange` — same Sable-transparent
  rule as the 1.10.1/1.10.2 network math); only the DISPLAYED
  distance/coords localize, through `SableCompat.localizeNear`.
  Member `ownerName` classification (inventory-tablet attribution —
  the phantom-copy diagnosis) lives on both `TabletTransmitterHandler`
  and `TabletReceiverHandler`, not duplicated elsewhere. New payloads
  bumped the registrar "18"→"21" — a pairing break. Probe adding goes
  through `ProbeEditScreen` — a REAL container menu (`SignalEditMenu`
  reused under the PROBE_EDIT type): JEI and EMI only attach their
  ingredient panels to `AbstractContainerScreen` (verified against
  EMI 1.1.24's ScreenMixin bytecode — plain screens can NEVER host
  them), so any future screen wanting viewer drag must be a container
  menu, not a plain Screen with drag accessors. The gauge editor's
  plain-screen drag targets work on JEI-only installs (JEI's
  addGuiScreenHandler shows the panel); under EMI they're inert.

- Twitch Chat (1.11.0): `client/TwitchChatService` is CLIENT-ONLY and
  READ-ONLY — anonymous `justinfan` guest link to Twitch's chat relay,
  never grow a PRIVMSG writer or any auth flow; the product is "no
  accounts, no tokens, nothing stored." The socket exists ONLY while
  something displays chat (screens/overlay acquire-release the channel
  ref-count; kiosk faces don't have a lifecycle to hook, so they
  heartbeat via `touchFace` every render, with a 100-tick expiry
  standing in for release) — no consumer means the socket closes, full
  stop. Channel names are validated to `[a-z0-9_]{1,25}` in TWO places
  that must stay in sync: `TwitchChatService` (client input) and
  `ModNetworking` (server-side, since the client class never loads on
  a dedicated server — copy the pattern, don't share the class).
  Logout clears every ref and drops the connection; `NoteWindows` now
  defocuses windows before clearing as part of that fix (a general fix,
  not Twitch-specific). Chat is unfiltered live internet content —
  channel choice on a placed tablet carries the same trust model as
  editing its signals (whoever can open the GUI controls the wall).
  Emotes (1.11.0-beta.6): `client/TwitchEmotes`, `EmoteTextures`, and
  `EmoteText` are CLIENT-ONLY, same as the socket — anonymous CDN GETs
  only (native `static-cdn.jtvnw.net` + the 7TV/BTTV/FFZ public APIs),
  never a token or write call. `EmoteText` is the ONE tokenizer —
  GUI, overlay, and wall faces all lay out through it; never fork
  matching/wrapping into a renderer. Wall emote quads ride
  `RenderType.text` ONLY, inside the existing text pass (never a
  custom RenderType near the cached quad consumer — see the fills→
  items→text rule above). Caps keep it defensive: 1x source images,
  40 decoded frames, ~256 KB download, LRU cache of 128 textures
  (evicted ones closed). Toggle is `ClientPrefs` boolean
  `twitch.emotes` (default on); off = pure text everywhere, the
  potato-GPU valve.

- Paint on walls (1.11.0, idea: Tommy): `PaintCanvas` (root package)
  is the ONE geometry/mapping home — GUI, stroke handler, and renderer
  all go through it; never fork the layout/index math into a second
  copy. Disk form is FROZEN once shipped: `paint_canvas` component +
  BE NBT byte array, 280 cells (20×14), 0 = blank, never written
  all-blank. Slice rule: there is NO merged-canvas object — every
  tablet always owns its own 20×14 slice; a merged wall's picture is
  derived by stitching member slices at edit/render time (merge,
  split, pickup, break all Just Work, no crop/discard/orphan). Strokes
  are wire-encoded in CONTINUOUS surface space for block targets (the
  server maps continuous index → member BE + local cell via
  `TabletScreenMath.screenRight/screenDown`, the surfaceLayout
  precedent) and in local 20×14 space for held/1×1 targets — don't
  conflate the two spaces. `renderPaintFace` does NO index remap at
  any rotation — the per-axis rescale on quarter turns is the correct,
  exact-fill behavior on non-square glass (settled after a 3-round
  review derivation); if a painting looks "off" after a rotation,
  suspect the caller, not the renderer, and don't re-add a remap.
  Registrar "18"→"23".

- Screen lock (1.12.0, idea: Fluid Valve): `locked` is BLOCK-ONLY
  (BE NBT `locked`, never written false, never an item component —
  re-placed tablets start unlocked). ONE server choke point:
  `ModNetworking.configAllowed(player, target)` — every config-payload
  handler's first line; use payloads (toggle/momentary/slider/timed)
  are NEVER gated. Wrench-in-either-hand is the only key, ASYMMETRIC
  (re-decided 2026-08-11): locking is free — the open GUI is the
  permission, and a main-hand wrench can't reach an unlocked GUI at
  all (wrench-click rotates) — while SetLockPayload demands the
  wrench for UNLOCK, and configAllowed demands it for config on a
  locked target. Members MIRROR the controller's
  flag (`lockSurface` walks, scanner ORs on formation) so splits stay
  locked and merging into a locked wall can't promote an unlocked
  controller. While locked, the ENTIRE wrench map becomes "open the
  GUI" and all pickup-by-hand paths deny. Program faces still open
  their screens (viewers; config bounces) — the mural test encodes
  this. Registrar "23"→"24".

- Dropped-tablet transmission (1.13.0): `compat/DroppedTabletHandler`
  is the THIRD transmitter anchor, joining the player-inventory scan
  and the placed-block BE — dropped item entities and framed tablets
  broadcast their toggled-ON signals from where they lie. This
  supersedes the old 1.10.2 phantom-copy remedy: a dropped spare copy
  no longer goes silent for its despawn window (or ever, in a frame),
  so the Monitor now NAMES it explicitly ("Dropped tablet (player)" /
  "Framed tablet") — the fix for a phantom-pinned receiver is to pick
  the copy up or destroy it, not drop it. Absence from the sweep is
  the ONLY POLLED cleanup mechanism (pickup, despawn, frame-emptied,
  chunk unload, all covered by simply not appearing next sweep) —
  never add entity-removal events for that purpose; `onLevelUnload`
  is a separate, deliberate event-driven safety net (unload can race
  the next sweep) and is not a violation of that rule. `MonitorScanner`
  classifies dropped BEFORE placed (dropped transmitters ARE
  `VirtualTransmitter`s, so the placed-BE branch would otherwise
  swallow them); momentary/timer pulses finish from the THROWER by
  design (the hold system is player-keyed, untouched). The sweep is a
  linear visible-entity scan via `getEntities(EntityTypeTest, ...)`,
  not type-indexed — the class comment says so; keep it that way. The
  4-tick sweep period used to mean a throw had a 1-4 tick gap before
  the dropped copy re-appeared; a player TOSS (Q-drop or inventory
  drag-out) now registers instantly through an add-only `ItemTossEvent`
  fast path in the same class (`onItemToss`, extracted per-entity
  registration shared with the sweep via `syncTransmitters` — never
  forked), closing that gap for deliberate throws. Cleanup is
  untouched: still sweep-only, add-only fast path never removes. Other
  spawn paths (death drops, dispensers, block drops, frame pops) keep
  the ≤4-tick gap. A pickup can still double-transmit for up to 4
  ticks — harmless for power (Create max-wins) but a Monitor snapshot
  can briefly show two rows for one tablet; this remains inherent to
  the sweep cadence, not a bug.

- Browser (1.15.0): MCEF is OPTIONAL and client-only. Only
  `client/browser/mcef/` (`McefEngine`, `McefPageView`) may name
  `com.cinemamod.*`/`org.cef.*` types (fields, signatures, lambdas,
  catches); everything else talks to `BrowserEngine`/`PageView`.
  `BrowserEngines` binds `McefEngine` BY NAME (`findConstructor`,
  explicit MethodType — the 1.10.2 BIND RULE), self-disables to
  MISSING/FAILED notices on any Throwable, and is touched in client
  setup so its `MCEF.scheduleForInit` listener exists before MCEF
  initializes (late listeners are dropped). MCEF links LAZILY, so the
  bound engine is wrapped in `GuardedEngine`: every engine and page
  call (and MCEF's load/console callbacks, via `BrowserEngines.broken`)
  turns a `LinkageError` into FAILED, pages go inert and `WallBrowsers`
  closes them all. The mods.toml range `[2.1.6,)` stays OPEN on purpose:
  NeoForge refuses to start when an optional mod is present but out of
  range, so a cap would lock out anyone who updates MCEF. A new
  `PageView` method must go through `GuardedEngine.Page` too (the
  compiler enforces it). MCEF's jar is inert on
  servers but `ModList.isLoaded("mcef")` is true there — never a common
  signal; dedicated servers never load `client/browser/**`. JCEF hooks
  are single-slot and first-wins: we claim NONE. Never the audio hook
  (its a78e832 packet handler mallocs per packet and never frees —
  wall sound goes through the page's own Web Audio instead, D1), and
  not the life-span (popup) slot: JCEF cancels every popup of an
  off-screen browser natively before Java sees it (spike S8; claiming
  the slot would also route every browser's `doClose` through us). So
  handheld popups open IN PLACE via `PageScripts.HANDHELD_POPUPS`
  (injected on each main-frame load; `linktablet:open:<url>` over the
  console channel, honoured only through `BrowserUrls.popupTarget`),
  and walls drop those lines. CLOSE RULE: swap in a no-op cursor
  listener before `close()` — MCEF's default answers close with
  `glfwSetInputMode(NORMAL)`, releasing a captured mouse (spike S7).
  `BrowserTexture` wraps MCEF's GL id (never generates or deletes it)
  and forces LINEAR in `setFilter` (RenderType.text asks for nearest);
  page and still texture NAMES are reused slots — register and release
  only through `BrowserTextures` (RenderType.text memoizes one render
  type per name forever, so a fresh name per view leaked all session);
  a wall page is ONE quad on `RenderType.text(texture)` inside the text
  pass, inset `BrowserViewport.INSET_TEXELS`. `BrowserViewport` derives
  the page's pixel size from the surface (same for every viewer, so
  scroll positions agree). `PageView.snapshot()` reads the REAL GL
  texture size before `downloadTexture` (MCEF reallocates after a
  resize). Wall lifecycle is `WallBrowsers` + `LiveBudget`: live <= 48
  blocks, frozen > 52, at most 4 live (nearest; the open panel's wall
  pinned — by key match, packed BlockPos is negative west of x=0),
  released after 100 ticks unseen, <= 16 half-size frozen stills;
  candidates come from a chunk scan (walls behind you stay live) plus
  renderer touches (Sable plots). The page agent (`agent.js`, main
  frame) and the sound guard (`guard.js`, EVERY frame), both in
  `assets/linktablet/browser/`, are read from the CLASSPATH only
  (`PageScripts.classpathScript`), never the ResourceManager (no
  resource pack can swap them). The agent scrolls, follows the timeline
  (drift > 1 s re-seeks, 2 s cooldown, skipped while `.ad-showing`,
  live streams play/pause only) and reports media + max scroll; its
  sync hands this viewer's mix (`WallAudioMix`: linear fade to 0 at 48,
  pan x0.8, Master x Jukebox sliders, 0 while a singleplayer game is
  paused) to the guard. SOUND GUARD (review fix): `McefEngine` routes
  EVERY frame's load start/end to the view, which injects
  `PageScripts.WALL_GUARD` into that frame (cross-site iframes and
  frames loading later included), and each sync sends
  `WallSync.frameScript` (guard + mix) to every non-main frame through
  `PageView.runScriptInSubframes`. Each frame starts SILENT: media
  elements (document, any shadow root via `attachShadow`, never-attached
  ones via `play`/`load`/`src`/`srcObject`/`autoplay`/`new Audio`) stay
  really muted until wired through a gain -> pan chain once they play
  (wired late, so a page's own `createMediaElementSource` wins; such
  page-routed elements and every live `AudioContext` that reaches its
  speakers play through a per-context chain; no Web Audio = the
  element's volume carries the gain). `volume`/`muted` are VIRTUAL:
  pages read back their own values, the real ones are the guard's.
  Speech synthesis is off; an empty same-origin child frame gets its
  guard from the parent. NOT covered (CHANGELOG says so too): a page
  deliberately working around it (injected scripts share the page's JS
  world); sound a frame starts before its guard lands — Web Audio
  connected then keeps its direct path; media that autoplays from markup
  parsed outside the page without ever calling `play()`; closed
  declarative shadow roots. Backstop: no wall browser exists past 52
  blocks. After any `guard.js`/`agent.js` change re-run the page
  checks kept with the plan's SDD notes (`tools/wall-audio/run.py`,
  headless Chrome, and `tools/agent_sim.js`). YouTube: walls load the
  WATCH page (embeds sat at 0:00 without a referrer, spike S3); the
  agent makes the player fill the wall and `WallBrowsers` sends a wall
  that YouTube auto-advanced back to its video
  (`BrowserUrls.leftTargetVideo`).
  Timeline clock rule (`BrowserPlayback`): positions are written AT
  SEND/SAVE TIME and every reader anchors them to its own monotonic
  clock — never send clock values. `ModNetworking.mayEditBrowserWall`
  is the ONE choke point (both page payloads, the playback payload,
  program switches to/from Browser incl. launcher tiles and bezel Home
  taps, page-carrying placements): the `wallPages` server config
  (OPERATORS default; the singleplayer owner always counts), then the
  lock + wrench rule. The panel's sends go through `PanelView` (pending
  zoom/scroll laid over the synced page, so a zoom click and a wheel
  scroll in flight never undo each other). Frozen disk forms:
  component + BE NBT `browser_page` `{url, zoom, scroll_x, scroll_y}`
  (url capped at `BrowserUrls.MAX_URL` in the saved AND network codecs,
  and `normalize` caps the URL it BUILDS — keep all three in step),
  BE NBT `browser_playback` `{playing, pos_ms}` (block-only), both
  never written empty/idle. Client pref `browser.wallPages` (default
  on) hides AND silences wall pages. Registrar "24" -> "25" -> "26":
  1.15.0 pairs only with 1.15.0.
- Merged walls up to 16×9 (1.15.0): `SurfaceRules` owns the cap
  (16×9), the scanner walk guard (576) and the wall signal cap (384,
  the old 4×3 maximum); reach is measured to the NEAREST member
  (`TabletBlockEntity.reachDistSqr`, used by every payload range check,
  the Monitor and pinned windows). Oversized pre-1.15.0 grids merge on
  their next place/break, never on load (D3). Paint cells may shrink to
  1 px (`PaintCanvas.cellPx`) so a 16-wide canvas fits the GUI.

## Release process

1. Move CHANGELOG "Unreleased" → new version + date; bump `mod_version` in
   `gradle.properties`.
2. `./gradlew build`; the user tests the jar in their real modpack.
3. Commit, tag `v<version>`, push, then the user uploads to CurseForge and
   Modrinth (game 1.21.1, NeoForge, Java 21, Create required). Platform updates
   are near-instant after first approval.
