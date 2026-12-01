# Code Review — Baseline

**Scope:** full `src/main` tree, build scripts, mod metadata, resources.
**Baseline version:** `1.21.1-1.9.2` (`gradle.properties` `mod_version`)
**Target stack:** Minecraft 1.21.1 / NeoForge 21.1.1 / Create 6.0.10-280
**Size:** 45 Java files, 5,789 lines; 11 network payloads; 4 menu types; 4 screens.
**Status:** record of findings. Live work derived from this is tracked in [`ROADMAP.md`](ROADMAP.md).

> This document is a snapshot. Do not rewrite it as the code improves — the roadmap is the
> thing that moves. If a finding here turns out to be wrong, add an *Amendment* at the bottom.

---

## Overall assessment

**6 / 10.** Shippable hobby addon with correct modern-NeoForge mechanics, undermined by
absent permission checks, a preset panel that cannot see server-side data, reflection used
where a hard dependency already exposes public API, and substantial copy-paste / dead code.

| Area | Score | Summary |
|---|---|---|
| Packaging & client/server separation | 8/10 | Clean `client` / `common` / `compat` split; dist-gated config and screens |
| NeoForge API usage | 7/10 | `enqueueWork`, `StreamCodec.composite`, records, attachments, `DeferredRegister` |
| Security & authority | 3/10 | No `mayInteract` / `mayBuild` / `isSpectator` / protection-mod hook anywhere |
| Robustness | 4/10 | 44 swallowed exceptions; reflection failures are invisible; one likely crash path |
| DRY / duplication | 5/10 | Symbol table ×3, toggle widget ×2, ghost handlers ×4, layout constants ×2 |
| Dead code | 5/10 | ~150 lines of unused members, including one whole unused class |
| Tests / verification | 5/10 | Strong manual procedure, CI build only, no unit or gametest coverage |
| Performance | 7/10 | Per-frame reflection in slot getters; otherwise acceptable |

---

## Strengths (keep these)

- **Networking mechanics are correct.** Every handler wraps work in `context.enqueueWork(...)`,
  payloads are records with `StreamCodec.composite`, and every payload validates distance
  before touching the world.
- **Lifecycle wiring is right.** `CreateRedstoneLinkGUI` registers attachments, four
  `DeferredRegister<MenuType<?>>`, and registers the client config only behind
  `FMLEnvironment.dist == Dist.CLIENT`; the config screen lives in a separate
  `@Mod(value = MODID, dist = Dist.CLIENT)` class.
- **Preset storage uses a player attachment** with `serialize` + `copyOnDeath` — the correct
  primitive, not a hand-rolled file format.
- **Preset copy/paste goes through Create's public `ClipboardCloneable`** rather than reaching
  into fields. This is the pattern the rest of the reflection should follow.
- **Client rendering reuses Create's own `GuiGameElement` / `CachedBuffers` / `Outliner`**
  instead of reinventing block previews; `PoseStack` push/pop discipline is sound.
- **i18n is real**, not an afterthought: `en_us` + `zh_cn`, all user-facing strings
  translatable, tooltips included.
- **The TinyCreate reflection constraint is documented and respected.** The "never access
  `TinyRedstoneLink`'s method table on a dedicated server or you load `PoseStack` and crash"
  rule is genuine hard-won knowledge, correctly recorded in a class comment.

---

## Findings

Severity: **P0** = breaks a promise or a feature, fix first. **P1** = real defect or
maintenance trap. **P2** = quality drag. **P3** = hygiene.

### P0 — No permission or protection checks on any payload

`mayInteract`, `mayBuild`, `isSpectator`, `GameType`, `BlockEvent` — **zero occurrences in
the entire source tree.** All 11 payload handlers perform only a distance check
(`distanceToSqr(...) > 64.0`).

Most severe instance: `RedstoneLinkMovePayload` sets a block, copies block-entity NBT, and
clears the source to air — with no permission gate, so a **spectator or adventure-mode player
can relocate links**, and region-protection mods (FTB Chunks, GriefPrevention, …) get no say
because no vanilla block interaction ever occurs.

Affects: frequency edits, sender/receiver toggles, void-link claiming, menu opening, moving,
preset writes.

Verified signatures available in this exact NeoForge artifact:
`Level#mayInteract(Player, BlockPos)`, `Player#mayBuild()`, `Player#isSpectator()`.

### P0 — Preset panel cannot observe server-side data

All 11 registrations in `CreateRedstoneLinkGUI#registerPackets` are `playToServer`. **The mod
has no server→client packet at all.** Meanwhile:

- The panel renders from the **client** player's attachment, and the attachment is registered
  with `serialize(...)` only — no `.sync(...)`.
- The Copy button writes **only on the server** (payload → `FrequencyPresetHelper.copyFromLink`).
- `FrequencyPresetData#toTagList` / `#fromTagList` exist "for network sync" and are **never
  called**.

Result: after Copy, the client row stays empty, `refreshPasteCache()` keeps it empty, and the
Paste button stays disabled — Copy→Paste cannot round-trip within a session.

*Amend note:* worth confirming on a dev-client run before/after the fix; the code path is
unambiguous but a live repro strengthens the changelog entry.

### P1 — Reflection over a hard dependency, with a semantically wrong fallback

Create is a `required` dependency. Verified against Create 6.0.10-280 sources:
`LinkBehaviour#setFrequency(boolean, ItemStack)` is **public**, as are `notifySignalChange()`
and `Frequency#getStack()`. `FrequencyHelper` reflects on all of it anyway.

1. **The field fallback is not equivalent to `setFrequency`.** Create's implementation does
   `removeFromNetwork` → assign → `sendData()` → `addToNetwork`. The fallback only assigns the
   field and calls `notifySignalChange()`. If `setFrequency` is ever renamed, links keep firing
   on the **old** frequency until chunk reload — silently.
2. **Double network churn.** The success path calls `setFrequency` *and* `notifySignalIfLink`,
   so `updateNetworkOf` runs twice per change; the payload handler then adds `be.setChanged()`
   and `sendBlockUpdated(...)` although `setFrequency` already called `sendData()`.

### P1 — 44 silently swallowed exceptions

`catch (Exception ignored) {}` / `catch (Throwable ignored) {}` appears 44 times, plus a bare
`System.err.println` in `FrequencyHelper` where a proper `LOGGER` already exists on the mod
class. When TinyCreate, Create Utilities, CPS, or Sable ships a breaking update, every
integration degrades to "nothing happens" with **no log line at all**.

### P1 — Unguarded block-state property read

`sourceState.getValue(BlockStateProperties.FACING)` is read inside the
`hasGaugeConnection` branch in both `RedstoneLinkMovePayload` and `RedstoneLinkMoveHandler`.
Void-link / vector-thruster blocks are not guaranteed to carry `FACING` →
`IllegalArgumentException` thrown inside the enqueued payload task. The same file guards its
other property reads with `hasProperty` 60 lines earlier.

### P2 — Duplication

- Symbol-name list (71 entries) duplicated three times: `SymbolPickerScreen`,
  `AddonJEIPlugin`, `AddonEMIPlugin`.
- The S/R toggle widget implemented twice, ~110 lines each: `RedstoneLinkToggleWidget` and a
  private copy inside `TinyRedstoneLinkConfigScreen`.
- Four anonymous `IGuiContainerHandler<…>` bodies in JEI and four near-identical
  `addExclusionArea` lambdas in EMI.
- Preset layout constants duplicated across the common/client boundary with a
  "MUST MATCH" comment (`AbstractLinkMenu` restating `FrequencyPresetPanel` values).
- Four near-identical recursive reflection helpers in `TinyLinkScreenHandler`.
- Magic `row < 4` instead of `FrequencyPresetData.PRESET_COUNT` in the JEI and EMI handlers.

### P2 — Dead code

`ClientHooks` is an **entirely unused class** (client-side menu open, superseded by the payload
path). Also unused: `VoidLinkMenu#getBehaviourRaw`, `FrequencyPresetPanel#isTextureAvailable`
(hardcoded `return true`), `#drawSlotBackground`, `#drawButton`, `#getBounds`, `#getBgOffsetX`,
`#getPanelX`, `#getPanelY`, `#getLinkPos`, `TinyRedstoneCreateCompatibility#isTransmitter`.
The unused drawing helpers are the most misleading of these — they imply a rendering fallback
path that does not exist.

### P2 — Smaller defects and smells

- **Symbol picker fires its close callback twice**: `mouseClicked` calls `onClose()` but never
  closes the screen, then `removed()` calls it again → two open-menu packets, and the picker
  stays visible until the server responds.
- **Event-order race in relocate mode**: `ClientClickHandler` does not check
  `RedstoneLinkMoveHandler.isActive()`, unlike the handler in `CreateRedstoneLinkGUIClient`.
  Both subscribe to `InputEvent.InteractionKeyMappingTriggered` at default priority, so with
  the other registration order one right-click can open a GUI *and* move a link.
- **`OpenLinkMenuPayload` marks the block entity dirty and pushes a block update purely for
  opening a GUI** — pure cost, no visual effect.
- **`AbstractLinkMenu#stillValid` always returns `true`** — menus survive teleport/death; the
  payload distance checks are the only backstop.
- **Preset panel position is not clamped** (`leftPos - 71`) — clips off-screen at narrow
  window widths / GUI scale 1.
- **Painting over a baked-in icon** in `TinyRedstoneLinkConfigScreen#renderBg` — that is a
  texture bug being patched at runtime; ship a texture variant without the Move glyph.
- **Template logging ships in release builds**: "HELLO FROM CLIENT SETUP" plus the player name.
- **No rate limiting** on `PresetSlotUpdatePayload` (correctly scoped to the sender's own
  attachment, but it is the one payload with no distance gate).

### P3 — Engineering hygiene

- `neo_version = 21.1.1` is the first 1.21.1 NeoForge build; the line is at 21.1.249.
- JEI is `compileOnly` with no `localRuntime`, while EMI gets `runtimeOnly` — the JEI plugin
  cannot be exercised in dev, which plausibly explains why JEI and EMI preset-drop code was
  written twice.
- `gameTestServer` run config exists but there are no tests; the 171-line manual procedure is
  fully un-automated even though payload validation is pure and trivially testable.
- `CHANGELOG.md` has **two** `1.21.1-1.9.1` headings and no `1.21.1-1.9.2` entry.
- Four `DeferredRegister.create(Registries.MENU, "createredstonelinkgui")` instances each with
  the modid as a hardcoded string literal.
- `zh_cn` is missing `container.createredstonelinkgui.vector_thruster_link_menu`.

---

## Amendments

*(append-only — add a dated entry if a finding above is later found to be inaccurate)*

### A-01 — Epistemic status of the findings above

This review was written against a codebase that predates the author's Minecraft-modding
experience and the current generation of tooling. Two consequences follow, and they cut in
opposite directions.

**Some findings rest on the project's own inherited assumptions, not on independent evidence.**
Where a claim above repeats a rule from `AGENTS.md` — notably that `TinyRedstoneLink`'s
method table is unsafe to touch, and that reflection is the correct approach for optional mods —
the reasoning is only as good as that rule. Those rules were never systematically verified.
Roadmap **Phase 0.5** (`AUD-01` … `AUD-05`) re-derives them; findings here that depend on them
should be re-read after those audits land.

**Most findings, however, were verified directly** and do not depend on inheritance: the absence
of `mayInteract` / `mayBuild` / `isSpectator` anywhere in the tree (exhaustive grep), the
`playToServer`-only payload registration (read from the registrar calls), the never-called
`toTagList` / `fromTagList`, the 44 swallowed exceptions, the `FREQUENCY` property reads, and
the duplication counts are all direct observations of the source as it stands.

**One finding is explicitly unconfirmed at runtime:** the P0 preset-synchronisation defect
(`BUG-01`) is inferred from static reading. It is very likely correct, but "likely" is not
"verified" — `AUD-05` owns reproducing it, and the review should be amended if it does not
reproduce. **Follow-up:** it has now been re-read; see A-02 for the correction.

### A-02 — BUG-01's mechanism was wrong, its conclusion was right

*Added 1.21.1-1.9.2, replacing the "unconfirmed at runtime" note in A-01 for this item.*

The P0 finding said: *"Copy writes only on the server; `toTagList`/`fromTagList` are never
called. Copy→Paste cannot round-trip in a session."* The second sentence is **false**.

Traced: `CopyToPresetPayload#handleServer` → `FrequencyPresetHelper#copyFromLink` writes
`FrequencyPresetData.get(player)` on the server, and `PasteFromPresetPayload#handleServer` →
`FrequencyPresetHelper#pasteToLink` reads the same server-side attachment through
`ClipboardCloneable`. The data path is intact; a Copy followed by a Paste does move the
frequencies.

The actual defect is the **client's replica**:

- the attachment is registered with `.serialize(...).copyOnDeath()` and no `.sync(...)`, so the
  client holds an independent, empty copy;
- `FrequencyPresetPanel#refreshPasteCache` derives each Paste button's enabled state from
  `presetData.getStack(row, …)` — the client copy.

So after a server-side Copy the client still sees an empty row, Paste stays disabled, and the
copied row never renders. A server→client sync packet is still the right fix, but the acceptance
criterion must be *"Paste becomes clickable immediately after Copy"* (a UI-gate assertion), not
*"frequencies round-trip"* (which already works).

Two smaller observations found while tracing, neither P0:

- `getAsTag` always writes both `First` and `Last`, so the `if (presetTag.isEmpty()) return;`
  guards in both paste handlers can never fire — dead code.
- `FrequencyPresetHelper` tests `be instanceof BlockEntity` where `be` is already a
  `BlockEntity`, and `smartBE instanceof ClipboardCloneable` after a cast that already proved it;
  both conditions are tautological except for the `smartBE` type check.

`FrequencyPresetDataTest` in the new unit suite now covers the tag round-trip directly, so the
next change to the copy/paste path has something to fail against.