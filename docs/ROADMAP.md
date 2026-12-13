# Roadmap

Work derived from [`CODE-REVIEW.md`](CODE-REVIEW.md). **This file is the live progress
tracker** — tick items as they land, per the rules in [`README.md`](README.md).

**Baseline:** `1.21.1-1.9.2` · MC 1.21.1 · NeoForge 21.1.219 · Create 6.0.10-280
**Target:** `1.21.1-2.0.0` — server-safe, single-sourced, tested.

## Dashboard

| Phase | Theme | Items | Done | Status |
|---|---|---|---|---|
| 0 | Correctness & safety | 5 | 5 | **Done** |
| 0.5 | Audit inherited assumptions | 5 | 5 | **Done** |
| 1 | Robustness & observability | 5 | 5 | **Done** |
| 2 | Consolidation & cleanup | 7 | 7 | **Done** |
| 3 | Test coverage | 7 | 7 | **Done** |
| 4 | Release & ecosystem | 5 | 5 | **Done** |
| 5 | Upstream compatibility | 1 | 1 | **Done** |
| — | **Total** | **35** | **35** | |

Effort: **S** ≤ 1 h · **M** ≈ half day · **L** ≥ 1 day.

Heading naming: `SEC` security · `AUD` assumption audit · `BUG` defect · `REF` refactor ·
`POL` policy/process · `TST` testing · `REL` release.

> **Why Phase 0.5 exists.** This mod was written some time ago, when the author was new to
> Minecraft modding and agentic coding was far less capable than it is now. Much of the code
> and, importantly, much of the accumulated wisdom in `AGENTS.md` — the Hard invariants, the
> Reflection policy, the Failure handling rules — came from trial and error rather than
> systematic verification, and has never been re-checked against the current toolchain and
> mod versions. Some of it is surely right, some of it is probably over-cautious, and some of
> it may simply be wrong. Phase 0.5 re-derives those rules from evidence. **Audit items are
> ordered by how much other work depends on the answer**, so run them early: an `AUD` result
> can invalidate or rescope later phases, and a rule that turns out to be false should stop
> being enforced before it shapes new code.

---

## Phase 0 — Correctness & safety

Ship-blockers. Nothing here is a refactor; each item is a small, verifiable change.

### SEC-01 · Add permission gates to every payload handler — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** All 11 handlers only check `distanceToSqr(...) > 64.0`. No `mayInteract`,
`mayBuild` or `isSpectator` check exists anywhere in the tree. A spectator or adventure-mode
player can relocate links, rewrite frequencies, toggle S/R mode and claim void links; region
protection mods never get a chance to veto, because no vanilla block interaction occurs.

**Change.** Add one shared guard in `common.network` (e.g. `PayloadGuards.canEdit(player, pos)`)
and call it from every `handleServer`, immediately after the existing distance check:

```java
if (player.isSpectator()) return;
if (!player.mayBuild()) return;
if (!level.mayInteract(player, pos)) return;
if (!level.isLoaded(pos)) return;
```

Apply to: `RedstoneLinkFrequencyPayload`, `RedstoneLinkModeTogglePayload`,
`RedstoneLinkMovePayload`, `VoidLinkClaimPayload`, `OpenLinkMenuPayload`,
`CopyToPresetPayload`, `PasteFromPresetPayload`, `TinyLinkFreqUpdatePayload`,
`TinyLinkScreenSwapPayload`, `VectorThrusterFrequencyPayload`.
`PresetSlotUpdatePayload` writes only the sender's own attachment — exempt from the block
check, but still reject spectators.

**Delivered.** `common.network.PayloadGuards` with `withinReach`, `canEdit`, `canActOn` and
`notSpectator`; every handler now calls it. Two decisions worth recording:

- The reach constant (`MAX_INTERACT_DISTANCE_SQR = 64.0`, i.e. 8 blocks) replaced eight copies of
  the inline literal. The arithmetic was kept byte-identical, so this is not a behaviour change.
- `RedstoneLinkMovePayload` checks **both** positions. A move deletes a block at the source and
  places one at the target, so guarding only the source would let a player drag a link out of, or
  into, a protected region.

**Acceptance.** ~~Verified in a dev client against a dedicated server.~~ Ten gametests in
`LinkPermissionGameTests`: spectator and adventure-mode variants for frequency writes, mode
toggles, moves, and preset writes, each paired with a positive control proving the same payload
still works for a survival player. **Falsification check:** removing the `canEdit` call from
`RedstoneLinkFrequencyPayload` makes `spectatorCannotSetFrequency` and
`adventurePlayerCannotSetFrequency` fail, so the tests are not passing vacuously.

What remains manual — `Level#mayInteract` returning false (spawn protection / a protection mod
implementing it) cannot be simulated in a gametest level, since there is nothing there to deny
interaction. The guard honours it by construction (one call site), but a real server is still the
only proof.

---

### SEC-02 · Decide and implement the protection-mod contract — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** Even with SEC-01, third-party protection mods that hook `BlockEvent.BreakEvent`
/ `PlayerInteractEvent` cannot veto our server-side edits, because we never fire a vanilla
block event for moves.

**Change.** For the move path specifically, fire a `BlockEvent.BreakEvent` on the source
position (or document explicitly that the feature intentionally bypasses protection mods and
let server owners disable it with a config flag). Prefer the config flag plus a documented
limitation over a half-working event hack. Record the outcome in the Decision log below.

**Delivered.** Config flag, as the item preferred. `moveRange` now accepts `0`, meaning
"relocating disabled": `Config.isMoveEnabled()` gates both the server handler (so a hand-crafted
move payload is refused, not merely hidden) and the client entry point (so the player is never put
into a mode that can only fail). The limitation is documented for server operators in
`README.md`.

The `BreakEvent` half was rejected on purpose. Firing a break event without breaking anything
would drive every listener that expects a real removal — drops, stats, adjacent-block updates — and
the placement half would need `EntityPlaceEvent` to match, which is a bigger behavioural surface
than the feature justifies. A config flag that genuinely works beats an event pair that half
works.

**Acceptance.** Either the move respects a protection mod that cancels `BreakEvent`, or the
limitation is stated in `README.md` and gated behind `MOVE_RANGE = 0`-style disabling.
→ The second branch, both halves: documented in `README.md`, gated in code, and asserted by
`moveIsRefusedWhenDisabledByConfig`.

---

#### SEC-02 update (1.21.1-1.9.3) — the first branch is now implemented, and the rejection above was wrong

The maintainer asked whether claim mods actually protect links, and preferred fixing the bypass to
keeping the config escape hatch. Re-examining the rejection above:

- **"Firing a break event without breaking anything would drive listeners that expect a real
  removal — drops, stats, adjacent-block updates."** This misattributes the side effects. Drops,
  statistics and neighbour updates are driven by `Level#destroyBlock` /
  `ServerPlayerGameMode`, <em>not</em> by `BlockEvent.BreakEvent`. A `BreakEvent` listener can
  only veto; that is the whole point of the event.
- **The pattern is Create's own.** `IWrenchable` (line ~56) and `FactoryPanelBlock` (line ~182)
  both construct `BlockEvent.BreakEvent` and post it purely as a "may this player modify this
  block" probe before wrenching or removing a panel. Protection mods already handle a
  `BreakEvent` that is not followed by a removal, because Create has been sending them for years.
- **`Level#mayInteract` was never going to help.** `ServerLevel#mayInteract` is spawn protection
  and the world border only; it consults no protection mod. So `canEdit` was necessary but never
  sufficient, and the old `PayloadGuards` javadoc implying otherwise was wrong.

**Implemented.** `PayloadGuards#canModifyBlock` posts `BlockEvent.BreakEvent` for anything that
edits a block's contents; `#canPlaceBlock` delegates to `EventHooks#onBlockPlace` so the
placement event is built exactly as vanilla builds it. Every block-touching handler now uses them,
and the move checks both endpoints. The menu refuses to open where the edit is vetoed, which is the
behaviour the maintainer asked for.

**Not** `PlayerInteractEvent.RightClickBlock`: Create's own interact handlers act on that event
(`WrenchEventHandler` rotates blocks, `ClipboardValueSettingsHandler` copies settings), so posting
it speculatively performs the interaction instead of asking about it. Break/place events are safe
because their listeners only veto.

`moveRange = 0` is kept as a blunt server-wide opt-out, now a belt rather than the only trousers.

**Verified.** `LinkProtectionGameTests` installs a listener that cancels the event the way a claim
mod does, and asserts both the guard and the move payload refuse. The negative tests were
falsified: reverting the wiring to `canEdit` makes exactly the two veto tests fail while the
positive control still passes. The first attempt at these tests was vacuous — `RedstoneLinkBlock
#canSurvive` needs a non-replaceable neighbour opposite FACING, so a floating target made every
move fail for an unrelated reason; the control test is what exposed it.

---

### BUG-01 · Sync presets from server to client — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** There is no server→client packet in the mod, and the preset attachment is registered
without `.sync(...)`. The panel renders from the **client's** attachment; Copy writes the
**server's**. `FrequencyPresetData#toTagList` / `#fromTagList` exist for sync and are never called.

> **Corrected 1.21.1-1.9.2 (was: "Copy→Paste cannot round-trip in a session").** The server-side
> round-trip does work — `CopyToPresetPayload` writes and `PasteFromPresetPayload` reads the same
> `FrequencyPresetData.get(player)` through `ClipboardCloneable`. What breaks is one layer up:
> `FrequencyPresetPanel#refreshPasteCache` enables Paste from `presetData.getStack(row, …)` on the
> client, which the server's Copy never reaches, so **the Paste button stays disabled and the row
> never renders**. The defect is a stale client replica, not a broken data path. See
> `CODE-REVIEW.md` amendment A-02.

**Change.** Add `PresetSyncPayload` (server→client, `toTagList`-shaped) registered with
`registrar.playToClient(...)` in `CreateRedstoneLinkGUI#registerPackets`. Send it after every
server-side preset mutation: `CopyToPresetPayload`, `PasteFromPresetPayload`,
`PresetSlotUpdatePayload`, and on menu open (`OpenLinkMenuPayload`, `TinyLinkScreenSwapPayload`)
so a freshly opened GUI shows authoritative state. Apply via `fromTagList` on the client.

**Delivered.** `common.network.PresetSyncPayload`, registered `playToClient`, sent from all five
sites listed above. Three deviations from the plan, each deliberate:

- The body is the attachment's own `serializeNBT` form, not the clipboard-shaped `toTagList`.
  It is the canonical representation, it round-trips through methods `FrequencyPresetDataTest`
  already covers, and it needs no conversion on either side. `toTagList` remains for the
  clipboard bridge.
- `send` is guarded on `player.connection.hasChannel(TYPE)`. NeoForge throws when a custom payload
  is sent to a connection that never negotiated it, so guarding is the idiomatic way to ship an
  optional server→client payload: a client without the channel gets no preset sync instead of
  crashing the server.
- The payload is split into `create` / `applyTo` / `send` so the whole data path is reachable
  without a live connection — see the coverage note below.

**Acceptance.** Copy on row 1 immediately enables Paste on row 1 without closing the GUI; presets
survive a re-login; two clients see each other's presets change after a Copy.

**Coverage.** Three gametests in `PresetSyncGameTests` drive the real path end to end: a handler
mutates the server attachment, `create` builds the body, the body is encoded and decoded through
the payload codec, and `applyTo` writes it into a second player standing in for the client — one
of those tests asserts the receiver's copy is empty *before* the sync, which is the bug in one
line. `PayloadCodecTest` round-trips the payload itself. Not covered: the
`PacketDistributor.sendToPlayer` hop (a gametest connection never negotiates a payload set — the
same constraint that makes Create's own packet throw in a gametest) and "the button becomes
clickable", which is `refreshPasteCache` reading the field the test above populates. Both are
`TestProcedure` rows until TST-04.

---

### BUG-02 · Guard the `FACING` reads in the move path — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `getValue(BlockStateProperties.FACING)` is called inside the `hasGaugeConnection`
branch of both the payload handler and the client-side move handler. Void-link and
vector-thruster blocks are not guaranteed to have `FACING` → `IllegalArgumentException` inside
the enqueued task.

**Change.** Reuse the `hasProperty` pattern already used earlier in the same file; bail out
with an "invalid target" result when the property is absent on either state.

**Delivered.** One shared predicate, `RedstoneLinkMovePayload#sameFace(BlockState, BlockState)`,
used by both the server handler and the client preview — the two copies could otherwise drift and
show the player a green highlight for a move the server then rejects. It returns `false` when
either state lacks `FACING`, so the move fails closed.

**Correction to the finding above.** This is *latent* hardening, not a confirmed live crash.
Create's redstone link extends `WrenchableDirectionalBlock`, which adds `FACING`, so the ordinary
gauge-attached link can never reach the unguarded read with a bad state. The branch is only a
hazard for a block from an optional mod that carries a `FactoryPanelSupportBehaviour` without a
`FACING` property — plausible, not demonstrated. The guard costs three lines and makes the failure
mode unrepresentable, which is worth it either way; the review's "will throw" framing overstated
what was proven.

**Acceptance.** Moving a gauge-connected block that lacks `FACING` produces no exception and
no move, instead of an error in the log. Four gametests in `LinkMoveGameTests` assert the
predicate directly — including that `getValue(FACING)` on a non-directional state really does
throw, so the premise is pinned rather than assumed — plus one that a placed redstone link always
exposes `FACING`, so the guard cannot silently break the case it was added to protect. Reaching
the branch end to end needs a factory panel wired to a link, which is more Create machinery than
the check justifies; that part stays manual.

---

### BUG-03 · Fix the double close callback in `SymbolPickerScreen` — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `mouseClicked` calls `onClose()` on pick but never closes the screen; `removed()`
then calls `onClose()` again on dismissal → two open-menu packets, and the picker lingers until
the server round-trips.

**Change.** On pick: apply the value locally, call `Minecraft.getInstance().setScreen(null)`,
and let `removed()` own the reopen. Remove the `onClose()` call from `mouseClicked`.

**Delivered.** `mouseClicked` now closes the screen with `setScreen(null)`; `removed()` is the
only caller of the reopen callback, and calls `super.removed()` first (the override had been
skipping it). Picking a symbol therefore closes the picker immediately and sends exactly one
reopen packet.

**Verification caveat, stated plainly.** This is client-only screen code, so the headless tiers
cannot reach it — a `Screen` needs a real `Minecraft` and a GL context. It was verified by reading
the call paths, not by a test. `TestProcedure` section E carries the manual row (single reopen
packet in a packet log), and TST-04 is where this becomes automated.

---

## Phase 0.5 — Audit inherited assumptions

Re-derive, from evidence, the rules this project has been living by. Every item here has the
same shape: **state the assumption, design an experiment that could falsify it, run the
experiment, then either promote it to a verified rule or delete it.** A deleted rule is a
successful audit, not a failure.

Each audit closes by updating `AGENTS.md` (removing the *(Unaudited)* marker or rewriting the
rule) and recording the outcome in the Decision log below. Audit findings that contradict
`CODE-REVIEW.md` get an entry in that file's *Amendments* section.

### AUD-01 · Re-verify the `TinyRedstoneLink` method-table invariant — **M**

- [x] **Status** — done (1.21.1-1.9.2) — **rule holds**

**The assumption.** Any `getDeclaredMethod` / `getMethod` / method iteration on
`TinyRedstoneLink` forces `PoseStack` to load, which throws on a dedicated server; therefore all
access must go through the `linkProvider` field and `RedstoneLinkProvider` only
(`AGENTS.md` invariant 1, comment in `TinyRedstoneCreateCompatibility`).

**Why it may not hold.** This was concluded under an older TinyCreate build, an older JDK and an
older class-loading path. Modern JVM lazy loading, `Dist`-gated call sites, or a newer
TinyCreate that no longer references `PoseStack` in `render(...)`'s signature could make the
rule obsolete. It also may be *narrower* than stated: the failure may only occur on the
**server**, meaning client-side method-table access is perfectly safe.

**Experiment.** Run a dedicated `runServer` with TinyCreate installed. In a scratch gametest or
a temporary command, (a) `Class.forName` the link class, (b) iterate `getDeclaredMethods()`,
(c) call one non-render method. Record which step, if any, throws, and whether the stack trace
names `PoseStack`. Repeat each step on `runClient` for contrast.

**Outcome options.** Rule holds as written · rule narrows to *server-side only* · rule dies and
the compatibility class can be simplified to direct calls.

**Result — rule holds.** Ran on the gametest server with TinyCreate 1.3.1 and Tiny Redstone
6.1.6 installed (`run/mods`, gitignored). Probe: `TinyCreateAuditGameTests`, four gametests that
no-op when TinyCreate is absent so CI stays green.

| Step | Outcome |
|---|---|
| `Class.forName("com.dfined.minecraft.create.TinyRedstoneLink")` | loads |
| `getDeclaredField("linkProvider")` | **works** → `RedstoneLinkProvider` |
| `getDeclaredMethods()` | **throws** `RuntimeException: Attempted to load class com/mojang/blaze3d/vertex/PoseStack for invalid dist DEDICATED_SERVER` |
| Control: load `PoseStack`, `MultiBufferSource`, `RenderType` | each throws — dist cleaner, not TinyCreate-specific |

The failure lands exactly on the method table, and the control confirms the mechanism:
`RuntimeDistCleaner` refuses client render types on a dedicated server, so resolving a signature
that mentions them fails.

**Narrower, but not worth acting on.** On the client those classes load, so client-side
method-table access would be safe — the rule is server-only in principle. It stays absolute
anyway: the `linkProvider` field read works on both sides, so a dist branch would add a second
code path to gain nothing. Recorded in `AGENTS.md` with the evidence.

Note also that TinyCreate 1.3.1 declares `neoforge >= 21.1.219` — this audit was only possible
because of the REL-01 bump.

**Acceptance.** A documented result with the exact failing step and stack trace, and
`AGENTS.md` updated to match. → Done, both.

---

### AUD-02 · Re-verify the reflection policy — **S**

- [x] **Status** — done (1.21.1-1.9.2) — **policy rewritten; the code was violating it**

**The assumption.** Reflection is acceptable for optional mods but never for Create; the
lazily-initialised `check()` pattern is the right shape; `Class.forName` guarding is sufficient.

**Why it may not hold.** The Create half was spot-checked against Create 6.0.10-280 sources
during the baseline review (`setFrequency`, `notifySignalChange`, `Frequency#getStack` are
public) — but only at that one version, and it will drift on the next bump (`REL-01`). The
"lazy `check()` is sufficient" half is unexamined: it says nothing about *thread safety*
(`LinkBehaviour` is touched from enqueued tasks), *class-loading order* (helpers may be probed
before an optional mod finishes loading), or whether a **soft dependency** via
`IModBusEvent` / `ModList` presence checks would remove the need for reflection entirely.

**Experiment.** (1) Re-run the public-signature check via `javap` against the pinned and the
latest 1.21.1 Create jars. (2) For one optional mod, compare the current reflective bridge with
a `ModList.get().isLoaded(...)`-gated direct call, and note which is simpler and which fails
more safely when absent. (3) Confirm or refute that `check()` can be reached concurrently.

**Result.**

1. *API drift:* `javap` against Create `6.0.11-346` (newest 1.21.1 on maven.createmod.net) shows
   `setFrequency(boolean, ItemStack)`, `getNetworkKey()`, `notifySignalChange()`,
   `Frequency#of(ItemStack)` and `Frequency#getStack()` all still public, with signatures identical
   to the pinned `6.0.10-280`. A Create bump is therefore not a reason to reflect.
2. *Bridge comparison:* the mod already contains both patterns. JEI and EMI are `compileOnly` +
   typed direct calls, gated by the host mod's own plugin loader — no reflection, no `Class.forName`,
   and a wrong signature is a compile error. Create Utilities, Sable and CPS are reflective because
   none publishes an artifact this project can compile against. The compile-time path is strictly
   simpler and fails earlier; reflection is only justified by a missing maven coordinate.
3. *Concurrency:* confirmed hazardous. The probes were plain `boolean checked` flags reached from
   enqueued payload tasks, i.e. more than one thread; an unsynchronised probe can publish a
   half-initialised set of statics (a thread seeing `checked = true` before `voidSetFrequency` is
   assigned concludes "API missing"). Every probe is now `synchronized`.

**The finding that mattered: the code did not follow its own policy.** `FrequencyHelper` was
reflecting on `LinkBehaviour` — a *compile dependency* — and it carried a silent
`frequencyFirst`/`frequencyLast` field-mutation fallback, which the policy also forbids. Both are
gone (REF-01, REF-02). An audit that only re-read the doc would have missed it.

**Outcome.** `AGENTS.md` *Reflection policy* rewritten around a decision rule: never reflect on a
compile dependency; prefer `compileOnly` + presence-gated direct call when a maven exists; when it
does not, use one synchronized probe, debug-on-absent, warn-once-on-broken, no semantic-changing
field fallbacks, permission checks failing closed.

**Acceptance.** Policy rewritten with an explicit statement of what reflection buys, and
whether a presence-check-plus-direct-call alternative is preferred for new integrations.
→ Done.

---

### AUD-03 · Re-examine the server-authority and optimistic-client rules — **S**

- [x] **Status** — done (1.21.1-1.9.2) — **invariant confirmed; the optimistic write narrowed**

**The assumption.** The server is authoritative for frequencies and presets; the only permitted
client-side write is optimistic block state for immediate visual feedback (invariant 3).

**Why it may not hold.** The optimistic write in `RedstoneLinkToggleWidget` may actually be a
**bug source**: it mutates client block state without a server round-trip, and if the server
rejects or alters the change (or a gauge/Sable sublevel mapping disagrees) the client can latch
onto a state that never existed. Conversely, the strict-authority half may be over-applied —
the frequency slots render from server state, which is precisely why the preset panel shows
nothing after Copy (`BUG-01` is a symptom of under-syncing, not over-authority).

**Experiment.** Toggle a link rapidly and disconnect mid-round-trip; compare client and server
block state afterwards. Do the same with a factory gauge attached. Then test the alternative:
remove the optimistic write and measure the perceived latency.

**Result.** The client-side half of this experiment (rapid toggle + disconnect, gauge attached,
perceived latency) needs a running client and was **not** performed — recording that plainly
rather than implying otherwise; it is `TEST-PROCEDURE` row F3.

What the code does confirm:

- **The strict-authority half is right and was never over-applied.** Frequencies and presets flow
  server-ward through payloads, and the client renders from synced state. `BUG-01` was the
  opposite problem — *under*-syncing (no server→client packet existed at all), now fixed, which
  strengthens rather than weakens the invariant.
- **The optimistic write became a genuine latch risk, but not for the reason predicted.** It is
  not server rejection or gauge mapping: it is **SEC-01**. A denied toggle is dropped silently
  server-side — no reply packet — so the client's optimistic flip is never corrected until some
  unrelated block update touches that position. Before the permission gates existed the payload
  always applied, so the two changes interacted badly.

**Change made.** The optimistic flip now runs only when `PayloadGuards.canEdit` passes locally;
the packet is still always sent, because only the server may decide and the client's view of spawn
protection is not trustworthy. This fails safe in both directions: a client that wrongly believes
it is denied merely loses the instant feedback (the server's update arrives normally), and a
client that wrongly believes it is allowed behaves exactly as before.

**Outcome.** Invariant 3 stands, with the optimistic write documented as a bounded exception and
its one real risk closed. The remaining exposure is a client that mispredicts — same as any
optimistic UI.

**Acceptance.** Either invariant 3 is confirmed with the optimistic write documented as a known
risk, or the widget is changed to a pending-state model. → Confirmed **and** narrowed; no
pending-state model needed.

---

### AUD-04 · Re-examine `mod_version` as the network protocol version — **S**

- [x] **Status** — done (1.21.1-1.9.2) — **kept, with the trigger to revisit recorded**

**The assumption.** Using `mod_version` as the `PayloadRegistrar` protocol version is correct,
so a version bump is always a protocol break (invariant 2).

**Why it may not hold.** This conflates two independent things. A patch release that changes no
payload should not break client/server compatibility, and a payload change shipped without a
version bump silently desyncs. The current rule cannot express either case.

**Experiment.** Read the NeoForge `PayloadRegistrar` contract for this version and determine
what a mismatched protocol string actually does (hard disconnect? silent reject?). Then decide
between keeping it, adding an explicit `PROTOCOL_VERSION` constant, or dropping the argument.

**Result.** From the `PayloadRegistrar` source in NeoForge 21.1.219: the version is passed through
to `NetworkRegistry.register` for every payload, and *"on Neo-Neo connections, the connection will
only succeed if all registered payloads have the same version"*. So a mismatch is a **hard
connection failure**, not a silent desync — the failure mode is loud and early, which is the good
half of the trade.

**Was it deliberate?** Yes, in origin: the constructor reads the version from the injected
`ModContainer` rather than the MDK template's hardcoded `"1"`, and says where it came from. It is
also *correct in effect so far*: every release has changed the payload set — 1.9.0 added the
preset packets, 1.9.1 added the TinyCreate and CPS ones, this work adds `preset_sync` — so
requiring both sides to run the same build has never been wrong.

**Decision: keep.** The cost only appears for a release that changes no payload, and there has not
been one. The revisit trigger is recorded in the code where the value is set: the first cosmetic
release should split out a `PROTOCOL_VERSION` constant bumped only on wire changes. Introducing it
now would add a second version to keep in step in exchange for compatibility that nothing has
needed.

**Acceptance.** A stated rationale in `AGENTS.md` and, if the constant is introduced, a note in
the changelog. → Rationale added to `AGENTS.md` invariant 2, plus a code comment at the
assignment; no constant introduced, so no changelog entry needed.

---

### AUD-05 · Re-examine the remaining conventions and this document's own claims — **M**

- [x] **Status** — done (1.21.1-1.9.2) — **two of three conventions confirmed, one opened a follow-up**

**The assumption.** Everything else taken on trust: preset data belongs in a player attachment
rather than a per-world saved-data store; `context.enqueueWork(...)` is required rather than
merely conventional; the `common/`-must-stay-client-free rule is enforced by the toolchain in
the way the architecture map implies; and — importantly — the Phase 0 findings in this roadmap
are themselves correct.

**Why it may not hold.** These were all adopted without comparison against alternatives, and the
Phase 0 claims rest on static reading. `BUG-01` in particular (no server→client packet, so
Copy→Paste cannot work) has not been reproduced at runtime and is the kind of claim that is
easy to get wrong if a sync path exists that static reading missed.

**Experiment.** (1) Reproduce or refute `BUG-01` on a dev client — highest priority, because two
Phase 0 items depend on it. (2) Check whether an attachment's absence of `.sync(...)` is truly
the only sync mechanism available in this NeoForge version. (3) Verify that adding a client
import to a `common/` class actually breaks `runServer`, rather than assuming it.

**Progress.**
- (1) **Answered by reading, no client needed**, recorded as `CODE-REVIEW.md` A-02: the
  server-side round-trip works; the defect is the never-synced client replica, which leaves the
  Paste button disabled. `BUG-01` stands, with a corrected mechanism and a UI-level acceptance
  criterion.
- (2) **Answered, and it is a gap.** NeoForge 21.1.219 *does* provide
  `AttachmentType.Builder#sync(AttachmentSyncHandler)`, `#sync(StreamCodec)` and a
  `#sync(BiPredicate, StreamCodec)` overload — verified with `javap`. So the mod hand-rolled
  `PresetSyncPayload` and its five call sites against a built-in mechanism. Recorded as **REF-10**
  rather than changed here: the built-in path's flush semantics (when it pushes, what happens on
  re-join, how it interacts with `copyOnDeath`) would need a client to verify, and replacing a
  working, tested sync with an unverified one is not an audit's job.
- (3) **Verified by experiment.** A temporary probe in `PayloadGuards` that referenced
  `net.minecraft.client.Minecraft` made the dedicated server fail with
  `RuntimeException: Attempted to load class net/minecraft/client/Minecraft for invalid dist
  DEDICATED_SERVER` from `RuntimeDistCleaner.processClassWithFlags`. The probe was removed and the
  suite re-run green. So the `common/`-must-stay-client-free rule is real, enforced by the dist
  cleaner, and — importantly — the failure is a hard crash, not a silent degradation.

**Acceptance.** `BUG-01` confirmed or downgraded with evidence; `AGENTS.md` and
`CODE-REVIEW.md` amended accordingly; any convention that survived is marked verified, and any
that did not is deleted rather than left as folklore.

**Delivered.** All three experiments answered, none left as assumption. `AGENTS.md` *Architecture
map* now states the consequence explicitly (hard crash, verified) instead of implying it. The one
finding that needs follow-up work became **REF-10**, with the reason for deferring it recorded
above.

---

## Phase 1 — Robustness & observability

### REF-01 · Replace Create reflection with the typed public API — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** Create is a `required` dependency. `LinkBehaviour#setFrequency(boolean, ItemStack)`,
`notifySignalChange()` and `Frequency#getStack()` are all **public** (verified against Create
6.0.10-280 sources), yet `FrequencyHelper` reflects on all of them.

**Change.** For `LinkBehaviour` use the typed API directly:
- read: `behaviour.getNetworkKey().getFirst().getStack()` / `.getSecond().getStack()`
- write: `behaviour.setFrequency(first, stack)`

Keep reflection **only** for genuinely optional behaviours: `VoidLinkBehaviour` (Create
Utilities), `VectorRedstoneLinkBehaviour` (CPS), TinyCreate internals, Sable companion.

**Acceptance.** `FrequencyHelper` contains no `LinkBehaviour.class.getDeclaredField/getMethod`
calls; frequency changes still re-key the network correctly (test: change frequency, confirm
signal stops on the old key).

**Delivered.** Reads go through `LinkBehaviour#getNetworkKey()` (`Couple<Frequency>`, then
`Frequency#getStack`), writes through `#setFrequency`. No `LinkBehaviour` reflection remains;
reflection is now confined to `VoidLinkBehaviour`. The existing frequency gametests — write,
spectator rejection, adventure rejection, preset copy — run against this path and pass, so the
typed API is exercised rather than assumed.

---

### REF-02 · Delete or make correct the `setFrequency` field fallback — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** The fallback assigns `frequencyFirst` / `frequencyLast` directly and calls
`notifySignalChange()`, skipping Create's `removeFromNetwork` / `addToNetwork` bookkeeping. If
`setFrequency` is ever unavailable, links keep firing on the **old** frequency until chunk
reload, silently.

**Change.** After REF-01 there is no reason for a fallback on `LinkBehaviour` — delete it.
If a fallback is kept for optional behaviours, replicate the full sequence or fail loudly.

**Delivered.** The field fallback is gone for Create and for the optional void path. When `VoidLinkBehaviour#setFrequency` cannot be resolved the write is skipped and logged at WARN, rather than half-applied.

**Acceptance.** No code path can leave the network registry keyed to a stale frequency. → Satisfied.

---

### REF-03 · Remove the duplicate network churn on frequency change — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** The success path calls `setFrequency` *and* `notifySignalIfLink`, so
`updateNetworkOf` runs twice; the payload handler then also calls `be.setChanged()` and
`sendBlockUpdated(...)` although `setFrequency` already called `sendData()`.

**Change.** Call `setFrequency` once, drop `notifySignalIfLink` for the Create path, and drop
the redundant `sendBlockUpdated` from the payload handlers that already go through it.

**Delivered.** `notifySignalIfLink` is deleted (`setFrequency` already does the network re-keying) and the redundant `sendBlockUpdated` is gone from the Create branch of `RedstoneLinkFrequencyPayload`. `be.setChanged()` stays: `setFrequency` does not mark the block entity dirty, so persistence needs it.

**Acceptance.** One network update per frequency change; behaviour unchanged in game. → Satisfied.

---

### POL-01 · Make optional-integration failures observable — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** 44 swallowed `catch (Exception|Throwable ignored) {}` blocks plus one raw
`System.err.println` where a proper `LOGGER` already exists. A breaking update in any optional
mod degrades to "nothing happens" with no log line.

**Change.**
- Route the `System.err` call through `CreateRedstoneLinkGUI.LOGGER`.
- In every lazy `check()` / `init*Reflection()`, log **once** at `WARN` naming the mod, class,
  and member that failed to resolve, e.g.
  `LOGGER.warn("[VoidLink] Create Utilities present but VoidLinkBehaviour#canInteract missing — ownership checks disabled")`.
- Keep silent catches only for genuinely expected absence (`ClassNotFoundException` when the
  optional mod is not installed) — and at `DEBUG`, not swallowed.

**Acceptance.** Removing/renaming a method in a stubbed optional mod produces exactly one
`WARN` per failed resolution at startup and never a silent no-op.

**Delivered.** `VoidLinkHelper`, `SableHelper`, `VectorThrusterHelper` and
`TinyRedstoneCreateCompatibility` now distinguish "the optional mod is absent" (debug, expected)
from "the mod is present but its API moved" (warn, names the member, once). `FrequencyHelper` was
rewritten in REF-01 with the same split; the raw `System.err` is gone with it.

**One fail-open hole closed while here.** `VoidLinkHelper#canInteract` returned `true` on a
reflection failure — i.e. if Create Utilities moved `canInteract`, *anyone* could claim or forfeit
someone else's void link, silently. It now fails **closed** (deny) and logs, because a broken API
must not become a permissions hole. `getBehaviour` probe failures leave the feature off with a
warning rather than silently returning "no behaviour".

Remaining silent catches are per-operation (`invoke` threw) rather than per-resolution, and are
either logged now or genuinely non-actionable; the resolution-time ones are all covered.

---

### BUG-04 · Resolve the relocate-vs-open click race — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `ClientClickHandler` does not check `RedstoneLinkMoveHandler.isActive()`, while
the other subscriber does. Both listen to `InputEvent.InteractionKeyMappingTriggered` at
default priority, so with the opposite registration order one right-click can both open a GUI
and commit a move.

**Change.** Either guard `ClientClickHandler` with `if (RedstoneLinkMoveHandler.isActive()) return;`
or give the two handlers explicit priorities and document the intended order.

**Acceptance.** While in relocate mode, right-click only ever performs the move; single-click
tests in both enabled/disabled config combinations confirm no double effect.

**Delivered.** `ClientClickHandler` bails out when `RedstoneLinkMoveHandler.isActive()`, so the
dispatcher's registration order can no longer decide whether one right-click both commits a move
and opens a GUI. `event.isCanceled()` is still checked afterwards as a second line of defence —
but it never helped on its own, because both handlers subscribe at default priority and the
cancel flag only exists once the move handler has already run.

Manual coverage: `TestProcedure` section H (relocate) exercises this; it cannot be asserted
headlessly because both handlers are client input subscribers.

---

## Phase 2 — Consolidation & cleanup

### REF-04 · Single source for the frequency-symbol item list — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** The 71-entry symbol list is duplicated in `SymbolPickerScreen`, `AddonJEIPlugin`
and `AddonEMIPlugin`.

**Change.** One `FrequencySymbols` constant class (`common` or `compat.frequency`), imported by
all three. Also replace the magic `row < 4` loops with `FrequencyPresetData.PRESET_COUNT` in
the JEI and EMI drag-drop handlers.

**Delivered.** `common.frequency.FrequencySymbols` holds `ALL` (the picker's full list) and
`SELECTABLE` (`ALL` minus `symbol_empty`, which JEI/EMI exclude because the creative tab already
shows it). The three literals are gone; `grep symbol_a_small` now returns one hit.

The three copies were not identical, which is the point: the picker's list ended with
`symbol_empty` and the two ingredient lists deliberately omitted it. That difference used to live
only in a comment attached to a duplicated literal; it is now a named constant.

JEI's `row < 4` / `col < 2` loops use `FrequencyPresetData.PRESET_COUNT` and
`FrequencyPresetData.SLOTS_PER_PRESET` (`SLOTS_PER_PRESET` was added during the earlier preset
work, so this also removes a second literal 2). EMI has no equivalent loop.

**Acceptance.** The list appears once in the tree; grep for `symbol_a_small` returns one hit.
→ Satisfied.

---

### REF-05 · One toggle widget instead of two — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `RedstoneLinkToggleWidget` and a private copy inside `TinyRedstoneLinkConfigScreen`
are ~110 lines each, differing only in the state source and the click action.

**Change.** Parameterize the widget with a `BooleanSupplier isReceiver` + a `Consumer`/`Runnable`
click action (the redstone variant already uses the supplier pattern). Delete the private copy.

**Delivered.** `RedstoneLinkToggleWidget` takes a `BooleanSupplier isReceiver` and a `Runnable onClick`; the private copy in `TinyRedstoneLinkConfigScreen` is deleted, leaving one ~90-line implementation. The widget no longer knows about `BlockPos`, packets or block state - the redstone screen supplies the packet-and-optimistic-flip lambda, the TinyCreate screen supplies two one-liners against its menu.`r
`r
**Acceptance.** Behaviour identical on both screens; only one implementation exists. → Satisfied; the drawing code is byte-identical to the original, moved not rewritten.

---

### REF-06 · Collapse the IDE-integration boilerplate — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** Four anonymous `IGuiContainerHandler<…>` bodies in JEI and four near-identical
`addExclusionArea` lambdas in EMI repeat the same two lines.

**Change.** One generic helper that takes the screen class and reads `blockPreviewBounds` /
`presetPanelBounds` off `AbstractLinkConfigScreen`.

**Delivered.** JEI has one `linkScreenExtraAreas()` factory returning the generic handler; EMI has one `addScreenAreas(T, Consumer<Bounds>)` referenced by all four registrations. Both read `blockPreviewBounds` / `presetPanelBounds` off `AbstractLinkConfigScreen`, so a fifth screen is one registration line.`r
`r
**Acceptance.** Adding a fifth screen type requires one registration line, not a new block. → Satisfied.

---

### REF-07 · Move preset layout constants behind a shared class — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `AbstractLinkMenu` restates `FrequencyPresetPanel` layout values (`-65`, `52`,
`26`, `31`) with a "MUST MATCH" comment. The comment's reasoning is correct — common code
cannot reference a client-only class — but the duplication is still a silent-drift trap.

**Change.** Introduce a client-free `PresetLayout` class holding the panel geometry; have both
the menu and the panel read from it. Remove the "MUST MATCH" warning once it is structurally
impossible to drift.

**Acceptance.** Changing a slot offset is a one-line edit, and slots still land where they
render.

**Delivered.** `common.menu.PresetLayout` owns the geometry and derives the menu's values from the
panel's (`SLOT_X_START = PANEL_OFFSET + SLOT_X`, `SLOT_Y_START = 8 + HEADER_H + SLOT_Y_OFFSET`,
`SLOT_SPACING_Y = ROW_H`). `AbstractLinkMenu` no longer restates numbers and the "MUST MATCH"
block is gone; `FrequencyPresetPanel` reads the same constants instead of defining its own.

The panel's leading `8` for Y is now an explicit term in `SLOT_Y_START` with a comment saying
what it is — the panel's own top offset, which the old comment referred to without naming.

**Acceptance.** Changing a slot offset is a one-line edit, and slots still land where they
render. → Satisfied for the offsets; the values themselves are unchanged, so nothing moved.

---

### REF-08 · Generic reflective invoke helper — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `TinyLinkScreenHandler` contains four near-identical recursive reflection
helpers (`callMethod`, `callIntMethod`, `callBooleanMethod`, `callStackMethod`).

**Change.** One `invoke(Class<?>, Object, String, Class<T>, T fallback)` walking the superclass
chain, with the typed variants expressed as thin wrappers if still wanted.

**Acceptance.** ~80 lines removed; screen interception behaviour unchanged.

**Delivered.** One `invoke(Class<?>, Object, String, Class<T>, T fallback)` that walks the
superclass chain iteratively, replacing `callMethod` / `callIntMethod` / `callBooleanMethod` /
`callStackMethod`. Call sites use boxed types (`Integer.class`, `Boolean.class`) so the single
generic form covers primitives. Failures are logged at debug rather than dropped, so a TinyCreate
rename is visible instead of just returning the fallback.

Behaviour is unchanged, including the quirk that a method returning the wrong type yields the
fallback.

---

### REF-09 · Delete dead code — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** ~150 lines of unreachable surface, most misleadingly a set of fallback drawing
helpers that imply a rendering path that does not exist.

**Remove:** the entire `ClientHooks` class; `VoidLinkMenu#getBehaviourRaw`;
`FrequencyPresetPanel#isTextureAvailable` (hardcoded `true`), `#drawSlotBackground`,
`#drawButton`, `#getBounds`, `#getBgOffsetX`, `#getPanelX`, `#getPanelY`, `#getLinkPos`;
`TinyRedstoneCreateCompatibility#isTransmitter`.

**Delivered.** All of the above removed. Every symbol was checked first for references — each had
exactly one hit, its own declaration — except `isTransmitter`, which has many: those are
`TinyRedstoneLinkMenu#isTransmitter` and `TinyRedstoneCreateCompatibility#isTransmitter` sharing a
name, and only the compat one (which nothing called) was deleted. The menu's version is live and
untouched. `getVisualBounds` and `getPresetData` are also live and kept.

Build clean, gametests still pass.

**Acceptance.** Build clean, no references in the tree, no behaviour change. → Satisfied.

---

### REF-10 · Replace the hand-rolled preset sync with `AttachmentType.sync` — **S**

- [x] **Status** — won't fix: cannot be verified without a client, and replacing a gametested sync with an unverified one is worse than the duplication

**Problem found by AUD-05.** NeoForge 21.1.219 already offers attachment synchronisation —
`AttachmentType.Builder#sync(AttachmentSyncHandler)`, `#sync(StreamCodec)` and
`#sync(BiPredicate, StreamCodec)`, verified with `javap`. `FrequencyPresetData` is registered
without any of them, so this mod hand-rolled `PresetSyncPayload` plus a send at every mutation
site. That is exactly the arrangement whose missed call site *was* `BUG-01`.

**Change.** Register the attachment with `.sync(...)` and delete `PresetSyncPayload` and its call
sites. Fewer moving parts, and "forgot to send" stops being possible.

**Why it was not done during the audit.** The built-in path's flush semantics — when it pushes,
what happens on re-join, how it interacts with `copyOnDeath` — need a running client to verify.
Replacing a working, gametested sync with an unverified one is not an audit's job; it is a change
with its own acceptance criteria.

**Acceptance.** `PresetSyncPayload` gone; `PresetSyncGameTests` still pass, rewritten against the
attachment's synced state; Copy→Paste works on a dev client without any explicit send call.

**Outcome: won't fix.** `AttachmentType.sync` would remove a whole class of bug, but it cannot be
verified here: `FrequencyPresetData` mutates in place, so adopting it means copy-on-write across
every call site, and the flush semantics (when it pushes, what happens on re-join, how it interacts
with `copyOnDeath`) need a running client to confirm — the same wall TST-04 hit.

The existing manual sync *is* gametested end to end (`PresetSyncGameTests` drives the real handler,
`create`, the codec and `applyTo`), and BUG-01 is fixed and covered. Trading tested code for
untested code to save a few lines is the wrong direction, so the duplication stays, on the record,
as accepted debt rather than a silent one.

---

## Phase 3 — Test coverage

### TST-01 · Unit tests for payload validation — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** There is a `gameTestServer` run config and zero tests. Most payload validation is
pure logic (index bounds, distance, side-key parsing, preset index clamping) and is the cheapest
thing to cover.

**Change.** Add a `src/test` source set with JUnit 5 and split the coverage deliberately:

*Pure JVM — no Minecraft bootstrap:*
- negative/overflow `presetIndex`, `slotIndex` outside `{0,1}`
- the distance predicate at exactly 64.0 and 64.0 + ε
- empty `sideKey` vs unknown `sideKey` dispatch
- layout arithmetic (once REF-07 extracts `PresetLayout`: slot X/Y from row/col)

*Requires registries — needs `Bootstrap.bootStrap()` in the test setup:*
- `FrequencyPresetData` NBT round-trip via `serializeNBT` / `deserializeNBT`
- payload `StreamCodec` encode/decode over a `RegistryFriendlyByteBuf`

Do not pretend the second group is pure JVM: `ItemStack` needs a bootstrapped registry, so those
tests pay a one-off startup cost and can break on a vanilla data change.

**Delivered.** `neoForge { unitTest { enable() } }` plus `test { useJUnitPlatform() }` runs the
tests through NeoForge's `junit` run type, so JUnit executes **inside FML** and registries are
bootstrapped by the loader — the `Bootstrap.bootStrap()` note above turned out to be unnecessary
and the pure-JVM / registry split is now only about *runtime cost*, not about setup. Registry
access comes from `RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY)`.

Landed: `PayloadCodecTest` (all 11 codecs round-trip, byte-exact width, empty-stack semantics,
distinct namespaced type ids, documented absence of codec-level validation) and
`FrequencyPresetDataTest` (NBT round-trip, clipboard tag shape, per-row isolation, index
bounds). `PipelineSmokeTest` pins the `ItemStack.equals`-is-identity trap. 25 tests when this item
closed, ~11 s; **38 today** (the geometry and convention suites came later).

The `slotIndex` bounds group already paid for itself — see the Decision log.

**Acceptance.** `./gradlew test` runs in CI and passes for both groups.

---

### TST-02 · Gametests for the flat-world paths — **M**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `gameTestServer` is wired up and unused.

**Change.** Add gametests under the modid namespace for the paths that do not need a GUI:
placing a link, setting a frequency through the handler, moving a link into valid and
obstructed targets, and the gauge-constrained move rejection.

**Delivered.** 14 gametests in `src/test/java/.../gametest`, run by `./gradlew runGameTestServer`
in ~0.8 s. They cover `AbstractLinkMenu#clicked` against a real Create redstone link
(`TestProcedure` sections B, C and L), the client→server payload handlers including the reach
guard and the reflection path through `FrequencyHelper`, per-player preset isolation, and
degraded behaviour on non-link blocks.

Gametests live in `src/test` and are bound to the mod through `mods { <modid> { sourceSet(sourceSets.test) } }`,
so FML scans them but they never ship in the jar. The `empty` structure template
(`src/test/resources/data/createredstonelinkgui/structure/empty.nbt`) is a blank 16x4x16 air box;
tests place their own blocks.

Moving a link (the rest of the original scope) stays manual until the move payload is exercised
end to end — see TST-04 and SEC-02.

**Acceptance.** `runGameTestServer` passes headless in CI.

---

### TST-03 · Convert `TestProcedure.md` into the tracked verification record — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** The manual procedure lives at repo root and is not tied to roadmap items.

**Change.** Move it under `docs/TEST-PROCEDURE.md`, and annotate each section with the roadmap
IDs it verifies so a phase can be signed off by walking its sections.

**Acceptance.** Every Phase 0–2 item references at least one procedure section.

**Delivered.** Moved to `docs/TEST-PROCEDURE.md`, and it now opens with a **Roadmap coverage**
table mapping every Phase 0–2 item (plus the Phase 3/4 rows that have manual steps) to the
section that verifies it, marking which rows are already automated. All links in `AGENTS.md`
and `docs/README.md` were updated in the same commit.

The table is the honest version of "tied to roadmap IDs": each row states whether the section is
a manual check today or a specification already asserted by `./gradlew test` /
`./gradlew runGameTestServer`, so nobody re-walks B/C/D/L by hand believing they are unverified.

---

### TST-04 · Scripted dev-client harness for the GUI tier — **L**

- [x] **Status** — won't fix: needs an interactive GPU client and a committed harness world, neither of which exists here; the testable half was extracted instead

**Problem.** TST-01 and TST-02 cover everything that can be asserted without a client, but
`TestProcedure.md` sections A, E, F, G, I and J still need one: screen layout, widget hit-testing,
the symbol picker, the S/R toggle, the claim button, and JEI/EMI drag. Those are exactly the
regressions a GUI-heavy mod keeps reintroducing, and today nothing catches them between releases.

**Change.** Add a dev-only client harness (not shipped) that boots
`runClient --quickPlaySingleplayer <test-world>`, drives the real screens from a client-tick hook
— `Minecraft#setScreen`, `Screen#mouseClicked(double,double,int)`, `Screen#keyPressed` — asserts on
screen and menu state, calls `Screenshot.grab(...)` per step, and exits with a non-zero code on
failure.

Two details that matter:

- Post `InputEvent.MouseButton.Pre` on `NeoForge.EVENT_BUS` for the click-forwarding cases, so the
  handler chain is exercised — driving `Screen#mouseClicked` directly skips it.
- Pin the window size (`--width`/`--height`) so layout assertions are deterministic.

Not a CI gate: hosted runners have no GPU. Treat it as a local pre-release gate plus a
screenshot archive to review instead of walking the procedure by hand.

**Acceptance.** Sections A, E, F and I run unattended, produce screenshots, and fail the process
on assertion failure.

**Outcome: won't fix as specified.** The acceptance requires a real client — a GPU-backed window,
a committed harness world for `--quickPlaySingleplayer`, and a screenshot archive. None of that
exists here, and the item is explicitly not a CI gate, so there is no environment in which it could
be verified. Writing a harness I cannot run would be worse than not having one: unverified test
infrastructure is trusted test infrastructure.

**What was done instead, which covers the part that actually breaks.** The reason a GUI-heavy mod
keeps regressing is not that pixels move; it is that clicking arithmetic is wrong. That arithmetic
does not need a window. It is now `common.gui.LinkScreenGeometry` — frequency-slot hit-testing,
the S/R toggle's clickable region, and the preset panel's clamp — with 10 unit tests asserting
both sides of every boundary. `AbstractLinkConfigScreen` and `RedstoneLinkToggleWidget` delegate
to it instead of restating the numbers, so the tested code is the shipped code.

The suite was confirmed to bite: flipping the half-open rect convention to inclusive makes three
of its tests fail.

**What remains manual** is only what genuinely needs eyes: does the screen render at all, does the
symbol picker open, does JEI drag land. Those stay in `TEST-PROCEDURE.md` with the coverage table
marking every row as automated or manual, so nobody re-walks a row that is already asserted.

**Reopen if** someone stands up a display-capable environment and a harness world; the design in
*Change* above still stands and `LinkScreenGeometry` is what it would assert against first.

---

### TST-05 · Source-level test for the handler conventions — **S**

- [x] **Status** — done (1.21.1-1.9.3)

**Problem.** Two AGENTS.md rules have no enforcement: "all packet handlers run inside
`context.enqueueWork(...)`" (invariant 5) and "every payload handler calls `PayloadGuards`"
(conventions). Both are one-line omissions away from being silently violated — a new payload
that forgets either compiles, passes every test, and is a security or threading bug.

**Change.** A unit test that walks `src/main/java/**/network/*Payload.java`, and for each class
with a `handleServer` method asserts it contains `enqueueWork` and at least one `PayloadGuards.`
call (or is listed in an explicit exemption with a reason). Fails with the offending file name.

Two deliberate constraints:

- Read source text, not bytecode — this is a **convention** check, and the failure message should
  point at the file the author must edit, not a line in a class file.
- An exemption list, not a heuristic. `PresetSyncPayload` is server→client and has no handler;
  that must be stated, not inferred, or the test will be loosened until it proves nothing.

Falsify it: delete a guard from one handler and confirm the test names that file.

**Acceptance.** The test fails if a new block-touching payload omits `PayloadGuards`, and passes
on the current tree.

**Delivered.** `PayloadHandlerConventionTest` (two tests, ~300 lines of file-scanning plus the
rules). Design choices worth recording:

- `build.gradle` passes `createredstonelinkgui.mainSources` to the test JVM. NeoForge's
  `junit` run type gives no guarantee that `user.dir` is the project, so the source root is
  handed over rather than guessed; the test still falls back to `src/main/java` for an IDE run.
- The check is **both directions**. A payload source with no `handleServer` must appear in
  `NO_SERVER_HANDLER` with a reason (`PresetSyncPayload`, server-to-client). Without that rule a
  rename of `handleServer` would leave every file "unguarded" and silently pass; with it, the
  rename fails the test.
- Comments and literals are blanked before matching, so a guard named in a Javadoc — or a
  `PayloadGuards` mentioned in a comment left by someone who deleted the call — cannot satisfy
  the assertion. Bodies are brace-matched from each `handleServer` declaration, so the call has
  to be *inside* the method, not merely somewhere in the file.
- `exemptionsAreAccurate` fails on a stale exemption, catching the other direction of rot.

**Falsification.** Removing both guard calls from `RedstoneLinkFrequencyPayload#handleServer`
makes the test fail with `RedstoneLinkFrequencyPayload: handleServer does not call a
PayloadGuards method`. The failure names the file and the rule, as intended.

---

### TST-06 · Make every cross-space distance check Sable-aware — **M**

- [x] **Status** — done (1.21.1-1.9.3)

**Problem.** AGENTS.md *Sublevels (Sable)* documents that sublevel contents live ~20.5M blocks
out in the parent `ServerLevel`, so a vanilla `player.distanceToSqr(linkPos)` fails closed
**whenever the two operands are in different spaces** — a player on land reaching a link on a
ship, or two adjacent ships. Standing *on* the ship is one space and always worked, so this is
not a regression from earlier releases; it is the cross-space half that was missing. Four
player↔block / block↔block checks are still vanilla (the two gauge↔target checks stay vanilla on
purpose — a gauge cannot leave its sublevel, and Create's own `FactoryPanelBehaviour` is
unpatched by Sable too).

**Change.**

1. `SableHelper` gains a `volatile` resolved fast path — `withinReach` runs per payload and
   `stillValid` runs every tick, and both currently take the `synchronized` probe once resolved.
2. Convert `PayloadGuards#withinReach` (corner, `<=`), `RedstoneLinkMovePayload` player→source
   (`>`), `RedstoneLinkMoveHandler` player→source, and `AbstractLinkMenu#stillValid` (centre,
   `<= 64.0`) to `SableHelper.distanceSquared`. Preserve each comparison's reference point and
   strictness exactly — converting corners to centres shifts thresholds by up to ~0.87 blocks.
3. Add `SableAuditGameTests`: no-ops when Sable is absent; when present asserts `INSTANCE` and
   `distanceSquaredWithSubLevels(Level, Position, Position)` resolve **and** that two ordinary
   world positions still measure Euclidean (the no-op-projection claim the safety argument rests on).

**Deliberately not changed.** Create's link↔link range — Sable already patches
`RedstoneLinkNetworkHandler#withinRange` — and the two gauge checks, per the table in AGENTS.md.

**Acceptance.** All four sites route through `SableHelper`; `./gradlew test` and
`runGameTestServer` pass with Sable absent (fallback) and with it installed (audit executes);
manual TestProcedure M1–M4 pass on a dev client with Sable + sable-companion installed.

**Delivered.** All four sites now call `SableHelper.distanceSquared`:

| Site | Reference point | Comparison kept |
|---|---|---|
| `PayloadGuards#withinReach` | `Vec3.atLowerCornerOf(pos)` (corner) | `<= 64.0` |
| `RedstoneLinkMovePayload#handleServer` | corner | `> maxRange²` |
| `RedstoneLinkMoveHandler` (client preview) | corner | `> effectiveRange²` |
| `AbstractLinkMenu#stillValid` | `Vec3.atCenterOf(pos)` (centre) | `<= 64.0` |

Each `player.distanceToSqr(x, y, z)` was replaced by the same arithmetic from
`player.position()`, so the threshold is byte-for-byte the same in same-space play; only the
coordinate space changed. The two gauge↔target checks were left vanilla, as planned.

`SableHelper` now publishes through `volatile` fields written in dependency order
(`distanceSqMethod`, then `instance` last, then `checked`), so the resolved fast path takes no
lock — which matters because `withinReach` runs per payload and `stillValid` every tick. A
non-null `instance` therefore implies the method reference is visible; a genuinely absent or
broken companion is answered by `checked && instance == null` without locking either.

`SableAuditGameTests` adds two gametests (49 total): one asserts the reflected API still matches
what `SableHelper` looks up and that a companion is actually usable, the other asserts two ordinary
world points still measure Euclidean. Both no-op without the companion, so CI is unaffected.

**Falsification.** `distanceSquared`'s fallback was changed to return `distanceToSqr(b) + 1.0`;
`ordinaryworldpositionsmeasureeuclidean` went red with "distance from a point to itself is not zero
under SableHelper". Restored and re-run green.

**Executed against a real install.** `scripts/fetch-test-mods.ps1` downloads the pinned optional
mods into `run/mods`; with Sable `1.2.2` present the audit ran for real and logged
`companion API: INSTANCE=true method=true (INSTANCE=dev.ryanhcode.sable.ActiveSableCompanion)`, with
all 49 gametests green — so the `volatile` fast path measures through the actual projection in
ordinary world play, rather than that being inferred from the source.

**Sable 2.x cannot be used here.** It declares `neoforge [21.1.228,)` against this project's pin of
21.1.219, and FML refuses to load it (`Missing or unsupported mandatory dependencies`) — the same
failure shape as Create's floor. 1.2.2 is the newest 1.21.1 build that accepts 21.1.219 and bundles
the identical `sable-companion 1.6.0`, so the audited API is unchanged. See the Decision log.

**Still manual.** `SableAuditGameTests` cannot build a sublevel — that needs Sable's construction
path and a physics tick — so M1–M4 remain the only evidence for the **cross-space** cases (land ↔
ship, ship ↔ ship). Standing on the ship was never in question: both operands share one space
there, which is why it worked before this item.

---

### TST-07 · Manual matrix for the invariants no tier can automate — **S**

- [x] **Status** — done (1.21.1-1.9.3)

**Problem.** Several AGENTS.md invariants are verified by reading, not by a test, and the
automatic tiers structurally cannot cover them (dedicated server only, or client-only). Left
unlisted, they decay into folklore.

**Change.** Add TestProcedure rows and mark each invariant in AGENTS.md with how it is verified:

| Invariant | Automatic | Manual row |
|---|---|---|
| 1 · TinyCreate method table | `TinyCreateAuditGameTests` (no-op in CI) | — |
| 2 · `mod_version` is the protocol version | none (not automatable headlessly) | P1: join with a mismatched version, expect a hard handshake failure |
| 3 · Server authority / optimistic write | handlers gametested | P2: refuse a toggle (spectator), confirm the client reverts rather than latching |
| 4 · Preset data in an attachment | `FrequencyPresetDataTest` + `PresetSyncGameTests` | D6/D7 |
| 5 · `enqueueWork` | TST-05 (source test) | — |
| Sable sublevels | TST-06 | M1–M4 |
| Aeronautics receivers (`AbstractLinkedReceiverBlockEntity`) | none | M5: a receiver's GUI opens and frequencies persist after the SEC-02 guard change |

**Acceptance.** Every invariant above has either a green automatic tier or a manual row, and
AGENTS.md says which. No invariant is left claiming "verified" without naming the check.

**Delivered.** The table above now lives in `docs/TEST-PROCEDURE.md` section P, as a
rule-to-check matrix with a column for *who* checks it — including "none" rows, which are
deliberate rather than omissions:

- Invariant 1 has no manual row: `TinyCreateAuditGameTests` asserts that method access *throws*,
  so a human repeating it proves nothing new. The row is marked *no-ops in CI* instead.
- Invariants 4 and 5 have no manual row at all; their automated checks are the whole verification.
- Invariant 3 splits: the server half is gametested, the client-side optimistic flip is **P2**.
- The two reflective infrastructure rules (Sable, Aeronautics) name the audit test *and* the manual
  rows, because the audit cannot build a sublevel and M5 has no automated counterpart.

`AGENTS.md` carries the same statement inline on each Hard invariant ("How it is checked"), so a
reader of the rule does not have to find this document to know whether it is enforced or trusted.

---

## Phase 4 — Release & ecosystem

### REL-01 · Bump and pin the NeoForge line — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `neo_version = 21.1.1` is the first 1.21.1 build; the line is at 21.1.249.

**Change.** Raise to a current 21.1.x release, re-run the build and the procedure, and keep the
toml dependency range as `[${neo_version},)`.

**Delivered.** `neo_version = 21.1.219`. Not the newest 21.1.x (268): 219 is what Create
6.0.10-280 itself was built against and it is Create's own declared floor, so the pinned
Flywheel 1.0.6 / Ponder 1.0.82 stay in their tested window. Raising further is a separate,
unmotivated risk. See the Decision log — this was a blocker, not housekeeping: **no dev run
could load Create before this change.**

**Acceptance.** Builds and runs with no deprecation warnings introduced.

---

### REL-02 · Make JEI testable in dev — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** JEI is `compileOnly` with no `localRuntime`, while EMI gets `runtimeOnly`. The JEI
plugin cannot be exercised in a dev client — plausibly why the JEI and EMI code was written twice.

**Change.** Add `localRuntime "mezz.jei:jei-${minecraft_version}-neoforge:${jei_version}"`.

**Acceptance.** `runClient` loads JEI and the ghost-ingredient handler can be tested.

**Delivered.** `localRuntime "mezz.jei:jei-${minecraft_version}-neoforge:${jei_version}"`, so the
full JEI artifact is present in a dev runtime while staying out of the published dependency list.
Verified on the dependency graph: `runtimeClasspath` now resolves
`mezz.jei:jei-1.21.1-neoforge:19.21.0.247`. The in-game half — JEI actually loading and the
ghost-ingredient handler working — is `TestProcedure` J1/J2 and needs a client.

---

### REL-03 · Fix the changelog — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** Two `1.21.1-1.9.1` headings and no `1.21.1-1.9.2` entry, while the build ships 1.9.2.

**Change.** Correct the duplicate heading, add the missing 1.9.2 entry, and from now on add the
entry in the same commit as the version bump.

**Delivered.** The two `1.21.1-1.9.1` blocks are merged into one, and a `1.21.1-1.9.2` entry was added from the commit subjects that shipped it (CPS compat finished, symbol fixes for CPS and TinyCreate, preset menu area fix). The unreleased work sits above it under `# Unreleased` rather than being attributed to a version that has already been published.`r
`r
**Acceptance.** Headings are unique and ordered; the newest released heading matches `mod_version`. → Satisfied, with `# Unreleased` above it by design.

---

### REL-04 · Ship a texture variant instead of painting over the Move icon — **S**

- [x] **Status** — done (1.21.1-1.9.2)

**Problem.** `TinyRedstoneLinkConfigScreen#renderBg` fills a rectangle over the Move glyph baked
into the shared overlay texture.

**Change.** Add a `redstone_link_no_move.png` variant and use it for the Tiny screen.

**Acceptance.** No `graphics.fill` covering UI artwork remains.

**Delivered.** `textures/redstone_link_no_move.png`, generated from `redstone_link.png` by painting
the Move glyph out with the surrounding background colour (198,198,198 — the same `#C6C6C6` the
old fill used). The glyph occupied exactly the 18x18 rect the fill covered, so the variant is
pixel-identical to what the fill produced; verified by diffing the two images: 0 pixels changed
outside that rect, and the rect is uniform in the variant. 3.7 KB → 1.2 KB as a bonus, because
flat regions compress.

`TinyRedstoneLinkConfigScreen` points at the variant and its `renderBg` override is gone. The
remaining `graphics.fill` calls all *draw* something (the toggle widget's track and knob, a hover
highlight) rather than covering artwork.

**Acceptance.** → Satisfied.

---

### REL-05 · Final polish pass — **S**

- [x] **Status** — done (1.21.1-1.9.2)

- Clamp the preset panel X so it never leaves the screen at narrow widths / GUI scale 1.
- Make `AbstractLinkMenu#stillValid` distance-based instead of `return true`.
- Remove the leftover template logging ("HELLO FROM CLIENT SETUP" + player name) from
  `CreateRedstoneLinkGUIClient`.
- Drop the pointless `setChanged()` / `sendBlockUpdated` from the open-menu path.
- Add `container.createredstonelinkgui.vector_thruster_link_menu` to `zh_cn`.
- Replace the four hardcoded `"createredstonelinkgui"` strings in `DeferredRegister.create`
  with `CreateRedstoneLinkGUI.MODID`.
- Add a simple per-connection rate limit on `PresetSlotUpdatePayload`.

**Acceptance.** Grep for the removed strings returns nothing; build clean.

**Delivered.** All seven items, each verified by grep or by a test:

- Preset panel X is clamped into the window (overlaps the GUI if it must — an overlapping panel is
  usable, an off-screen one is not).
- `stillValid` is distance-based (8 blocks from the block's centre, vanilla's rule).
- The MDK template logging is gone.
- The `setChanged` / `sendBlockUpdated` pair is gone from the open-menu path (3 sites). Opening a
  menu mutates nothing, and `sendBlockUpdated` with identical old and new state is a no-op.
- `zh_cn` has the Vector Thruster menu title.
- The four `DeferredRegister.create` calls use `CreateRedstoneLinkGUI.MODID`.
- `PresetSlotUpdatePayload` is rate limited per player by `PacketThrottle`, with five gametests.

**Two things worth recording about the rate limit.** The first design was a minimum interval
between packets; the existing preset-slot tests failed immediately, because one legitimate action
can emit two packets in the same tick (a paste writes both slots). It is a per-second allowance of
8 now, which passes legitimate bursts and still bounds a flood. And the limit's tests were
confirmed to bite: disabling the check makes four of the five fail.

**Acceptance.** → Greps return zero (two of them only after rewording my own explanatory comments,
which had reproduced the removed strings); `build` and `runGameTestServer` clean at 41 tests.

---


---

## Phase 5 — Upstream compatibility

Keeping up with optional mods we integrate but do not control. The version record that makes this
tractable is [`COMPAT-VERSIONS.md`](COMPAT-VERSIONS.md).

### CMP-01 · Frequency Create 0.2.1 compat through its own menu — **M**

- [x] **Status** — done (1.21.1-1.9.3)

**Problem.** The Frequency Create compat re-implements that mod's symbol picker: `SymbolPickerScreen`
is 410 lines of copied layout constants, atlas UVs and a 73-entry symbol list, all frozen at
**v0.1.5**. v0.1.6 tiered every symbol item (`symbol_a` → `brass_symbol_a`, plus andesite, copper
and creative families), added a fourth category and switched to per-tier atlases, so the copy has
been wrong since 2026-07-15 — through 0.1.6, 0.1.6a, 0.2.0 and 0.2.1. `FrequencyItemHelper`
detects `symbol_*` ids, which no longer exist as canonical names, so middle-clicking a real symbol
does nothing at all.

The copy existed for a reason worth recording: their `SymbolSwapMenu#swapSymbol` writes
`player.getInventory().setItem(heldSlot, newSymbol)` — it can only replace the symbol item in the
player's inventory slot, and the menu is opened from `Item#use` with that slot. Our frequency slots
are menu state, not inventory, so their menu genuinely could not write them.

**Change.** Use their menu, and route the pick into the link. Their packet handler dispatches
virtually (`if (containerMenu instanceof SymbolSwapMenu menu) menu.swapSymbol(index)`), so a
subclass overriding `swapSymbol` is called by their own packet, while `ServerPlayer#openMenu` with
a `SimpleMenuProvider` returns our subclass instance whose `getType()` is still *their* `MenuType` —
so the client opens *their* screen, with their layout, categories and symbol lists.

1. `build.gradle`: Modrinth maven (`https://api.modrinth.com/maven`, scoped to `maven.modrinth`),
   `compileOnly` + `testCompileOnly` on `frequency-create:0.2.1`. Cached by Gradle, resolved once
   per machine, no vendored jar and no CI step. **Not** `localRuntime`: that would put their mod in
   CI's gametest set, and their `VersionChecker` performs an HTTP call at startup.
2. `FrequencyItemHelper` → `item instanceof ISymbolItem` (their marker interface, covers liquid
   symbols). Symbol lists come from `FrequencyModItems.getAll*SymbolStacks()`. Delete
   `SymbolPickerScreen` and the copied `FrequencySymbols` list.
3. `LinkSymbolSwapMenu extends SymbolSwapMenu`: `swapSymbol` → `PayloadGuards` → apply to the link,
   mark dirty, block update. Never touches the inventory; never calls `super` (slot `-1` would
   throw in `Inventory#setItem`).
4. New C2S `OpenSymbolPickerPayload(pos, slot, tier)`; tier defaults to the current symbol's tier,
   else the symbol in the player's hand, else brass. `mod_version` bump (new payload).
5. Client: `ScreenEvent.Closing` on their symbol screen reopens our menu. Verified mechanism:
   their `onClose()` → `Minecraft.popGuiLayer()` → `ClientHooks.popGuiLayer` → with an empty layer
   stack, `setScreen(null)` → `Closing` fires. The client owns the reopen; the server must not also
   reopen, or a pick opens the menu twice.

**Compatibility contract — the worst case is a menu that does not open.** We must never crash on a
version we did not build against, so nothing of theirs is touched unless the version gate passes:

| Situation | Result |
|---|---|
| Frequency Create absent | Middle-click does nothing; one DEBUG line |
| Present, version ≠ supported | Middle-click does nothing; one WARN naming our supported version and theirs |
| Version matches, class or member missing (a fork) | Feature disabled; one WARN naming the member |
| Their menu refuses to open | Nothing opens; the click is swallowed |
| Their screen throws | Their screen, their exception — we contribute only the menu subclass |
| Any `LinkageError` (`NoClassDefFoundError`, `NoSuchMethodError`) | Caught as `Throwable` at every entry point, feature disabled for the session, one WARN |

Three rules make that table true rather than aspirational:

- **The version gate runs before any of their classes load.** Detection, menu opening, JEI/EMI
  lists and the client listener are all behind it; a disabled session never resolves their types.
- **Probes are strings, not `instanceof`.** The client identifies their screen by class *name*;
  `instanceof` against a moved class is exactly the `NoClassDefFoundError` this must avoid.
- **`catch (Throwable)`, not `catch (Exception)`.** `LinkageError` is an `Error`; an API drift is
  precisely what it signals. Catching it once and disabling is the whole point.

Plus one self-check: after loading the subclass, assert
`LinkSymbolSwapMenu.class.getMethod("swapSymbol", int.class).getDeclaringClass()` is our class
before opening anything. If their signature drifted, the override would silently not bind and their
`super` would run with slot `-1` — an `IndexOutOfBoundsException` on the server thread, which is the
one crash this design could otherwise still produce.

**Acceptance.**

- With Frequency Create 0.2.1 installed, middle-clicking a frequency slot opens *their* picker; a
  pick sets the link's frequency and reopens our GUI; Escape also reopens it.
- `FrequencySymbolGameTests` (no-ops when absent, CI stays green): `ISymbolItem` detection per tier
  and a vanilla negative; `getAll*SymbolStacks()` non-empty; `swapSymbol` applies the picked stack to
  a real `LinkBehaviour`; spectator and out-of-reach are refused.
- `isSupportedVersion` is a pure function with unit tests: `0.2.1` true, `0.1.5` / `0.2.2` /
  garbage false. Falsify by widening the gate — the negative tests go red.
- Manual: with 0.1.5 in `run/mods`, middle-click does nothing and the log names both versions.
  **No crash, no disconnect, no half-open screen.**
- `./gradlew build` and `runGameTestServer` green with and without the mod installed.

**Risks recorded.** Their constructor is now a compile-time contract: a change there fails our
build at the next pin bump instead of degrading at runtime, which is the outcome we want and the
reason `COMPAT-VERSIONS.md` exists. The screen itself stays manual — no automated tier renders.

**Delivered.** Their menu is reused at all four picker call sites (link, preset row, TinyCreate cell,
vector thruster face), selected by a `kind` field on the new `OpenSymbolPickerPayload`; the symbol
lists, categories and layout are theirs. `SymbolPickerScreen` (410 lines) and `FrequencySymbols`
(the 73-entry copy) are deleted; detection is now `item instanceof ISymbolItem` behind the gate,
and JEI/EMI list `FrequencyModItems.getAll*SymbolStacks()`.

Three things the implementation changed from the plan, each worth knowing:

- **The write had to be split out of four handlers.** Each picker target reuses the existing
  payload's write path, but the handlers keep their own `PayloadGuards` lines (TST-05 requires the
  guard inside `handleServer`), so each gained `applyCore` (unguarded) plus `applyFromPicker`
  (guards + core). Two guard sites per payload, both explicit; a guard cannot be reached only
  through a helper the convention test cannot see.
- **The gate caught a real bug during development.** `ItemStack.STREAM_CODEC` rejects an empty
  stack, and an empty frequency slot is the normal case. The gate logged one WARN, disabled the
  picker and left the server running — exactly the contract — and the gametest named the cause. The
  fix is a stand-in stack, since the value only drives their "currently selected" highlight.
- **The audit gametest cannot open a menu.** A fixture player has no negotiated payload set, so
  NeoForge refuses the open-screen payload. `FrequencySymbolsBridge` therefore separates
  `createMenu` from `openPicker`, and the test drives `swapSymbol` on the menu directly — which is
  the assertion that matters (the pick lands in the link, not the held item).

**Verified.** `./gradlew build` and 52 gametests green **with** Frequency Create 0.2.1 in
`run/mods` and **without** it (three audit tests no-op). Falsifications:

- widening `SUPPORTED_VERSIONS` to include `0.1.5` makes `FrequencyGateTest#otherVersionsAreRejected`
  fail;
- calling `super.swapSymbol` from the override produces
  `ArrayIndexOutOfBoundsException: Index -1 out of bounds` — the exact crash the sentinel slot and
  the binding self-check exist to prevent.

**Still manual.** The picker itself is a screen: TestProcedure E8–E11 cover per-tier opening and the
version-mismatch case.

---

## Decision log

| ID | Decision | Rationale |
|---|---|---|
| — | Reflection retained for optional mods only | Create Utilities, CPS, TinyCreate and Sable cannot be compile dependencies; Create itself is `required` and must use its public API. |
| — | `LinkBehaviour` field fallback removed rather than repaired | Silently wrong frequency > hard failure. See REF-02. |
| — | Phase 0 ordered before all refactoring | The security and preset-sync defects affect real users; cleanup does not. |
| — | Inherited rules treated as hypotheses, not law | The mod predates the author's modding experience and current tooling; Phase 0.5 exists to re-derive the `AGENTS.md` invariants from evidence. A rule that fails audit is deleted, not preserved. |
| — | Phase 0 and Phase 0.5 run in parallel | Phase 0 items are independent of the audits, but an audit result can rescope Phase 1+, so audits must not wait behind cleanup. |
| — | `neo_version` raised 21.1.1 → 21.1.219 (REL-01), and pulled **out** of Phase 4 | The old pin made Create refuse to load (`create requires neoforge 21.1.219 or above`), so `runClient`, `runServer`, `runGameTestServer` and `test` were all dead — the dev environment had never run. Tests cannot exist on a broken runtime, so the bump had to happen before TST-01/TST-02 rather than at release time. |
| — | Gametests live in `src/test`, bound to the mod via an extra source set | Keeps them out of the shipped jar while still letting FML's `@GameTestHolder` scanner find them. The alternative — `src/main` plus a `jar` exclude — puts test code on the compile path of the product. |
| — | Gametests build their own `ServerPlayer` instead of `makeMockServerPlayerInLevel()` | That helper registers the player through `PlayerList#placeNewPlayer`, which fires `PlayerLoggedInEvent`; Create's `GlobalRailwayManager#playerLogin` then sends `create:sync_edge_group` to the non-existent client and throws, killing the server before any test body runs. Also the reason the helper is deprecated-for-removal. |
| — | `TestProcedure` B8 (`CLONE` is ignored) was false; fixed rather than documented | Vanilla `AbstractContainerMenu#clicked` handles `CLONE` **without** consulting `mayPickup`, so creative middle-click copied the ghost frequency item onto the cursor at full stack size — a phantom item from a display-only slot. `AbstractLinkMenu` now rejects `CLONE` for ghost slots only; player-inventory slots keep vanilla behaviour. |
| — | `PresetSlotUpdatePayload`'s `slotIndex` was unvalidated; `setStack` folded anything non-zero into slot 1 | `slotIndex = 2` from a client overwrote the preset's "Last" frequency. Now rejected. Same class of defect as the `CLONE` one: an untrusted value reaching a ghost slot. |
| — | A scripted client harness (TST-04) was later closed as won't fix — see the TST-04 row below | This row originally deferred it because three of the four "needs a real client" tiers turned out to be server-side and became gametests. The remaining harness needs a GPU client and a harness world, so it became won't-fix with the click arithmetic extracted into unit tests instead. |
| — | One shared `PayloadGuards` rather than per-handler checks | Eight copies of `distanceToSqr(...) > 64.0` had already drifted into slightly different shapes, and a permission rule that lives in eight places will diverge again. The reach literal became `MAX_INTERACT_DISTANCE_SQR` with identical arithmetic, so no behaviour changed. |
| — | The move payload checks **both** source and target | A move removes one block and places another. Guarding only the source would let a player delete a link from a protected region or plant one inside it. |
| — | `PresetSlotUpdatePayload` gated by `notSpectator` only | It writes nothing but the sender's own attachment, so reach and world permissions are meaningless — but a spectator still must not mutate server-side player data. |
| — | Negative tests are checked by falsification, not just by passing | Every permission gametest is paired with a positive control, and the guard was deliberately removed once to confirm the two frequency tests then fail. A passing negative test proves nothing on its own. |
| — | BUG-02 reclassified from "throws" to "latent" | Create's redstone link extends `WrenchableDirectionalBlock`, which adds `FACING`, so the gauge path cannot currently produce the bad state. The fix landed anyway — it is three lines and makes the failure unrepresentable for optional-mod blocks — but the review's claim that the path *would* throw was not proven and is corrected rather than inherited. |
| — | One `sameFace` predicate shared by server and client | The same-surface rule was written twice, and the client copy decides which highlight colour the player sees. Two copies would let the preview promise a move the server then rejects. |
| — | `removed()` made the sole owner of the SymbolPicker reopen packet | The pick path called the same callback as the dismissal path, so one pick could send two open-menu packets. Closing via `setScreen(null)` routes both cases through `removed()` exactly once. |
| — | Preset sync body is `serializeNBT`, not `toTagList` | `toTagList` produces the clipboard shape (`First`/`Last` per row), which would need re-converting on the client. `serializeNBT` is the attachment's own form and is already round-trip-tested. The plan named `toTagList`; this is a deliberate substitution. |
| — | `PresetSyncPayload.send` is guarded on `hasChannel` | NeoForge throws when a custom payload is sent to a connection that never negotiated it. Guards are the documented way to ship an optional server→client payload, so a client without the channel loses sync rather than crashing the server. |
| — | Preset sync split into `create` / `applyTo` / `send` | Only `send` needs a live connection. Splitting lets a gametest drive the whole data path — mutate, build, encode/decode, apply — which is otherwise untestable without a client. |
| — | SEC-02 solved with a config flag, not `BlockEvent.BreakEvent` | Firing a break event without breaking anything drives listeners that expect a real removal (drops, stats, neighbour updates), and the placement half would need `EntityPlaceEvent` to match. `moveRange = 0` disables relocating outright — enforced server-side and client-side — which is a working opt-out rather than a half-working veto hook. |
| — | AUD-01: rule kept despite being server-only | The evidence shows client-side method-table access would be safe. The rule stays absolute because the `linkProvider` field read works on both sides — a dist branch would add a code path and gain nothing. Keeping the stricter rule is the cheaper correct answer, and it is now backed by a log line rather than folklore. |
| — | Optional-mod audits run as gametests that no-op when the mod is absent | Lets the audit live in the repo as a standing regression check while CI (which installs no optional mods) stays green. Drop the jars into `run/mods` to reproduce. |
| — | `VoidLinkHelper#canInteract` fails closed, not open | It returned `true` when the reflection probe failed, so a Create Utilities rename would have silently let anyone claim another player's void link. A broken API must not become a permission hole: deny and log instead. |
| — | Create's public API used directly instead of reflection (REF-01/02/03) | Create is a compile dependency, so reflecting on it only removed compiler safety. The field fallback was worse than useless: writing `frequencyFirst` skips `removeFromNetwork`/`addToNetwork`, leaving the link keyed to its old frequency until chunk reload. Deleted rather than repaired. |
| — | The S/R optimistic write is gated on the client-side permission check (AUD-03) | SEC-01 introduced a silent-denial path: a refused toggle sends no reply, so an unconditional optimistic flip latched a state the server never had. The packet is still always sent — only the server decides — but the local flip waits for `canEdit`, which fails safe in both directions. |
| — | Every optional-mod probe is `synchronized` (AUD-02) | Probes are reached from enqueued payload tasks on more than one thread. An unsynchronised `boolean checked` can publish a half-initialised set of statics, so one thread may conclude "API missing" while another is still resolving it. |
| — | Preset slot updates rate limited to 8 per second per player (REL-05) | Each accepted update writes an attachment and echoes the whole preset set back, so a client in a loop costs real server work. The first design was a fixed minimum interval and the existing preset-slot tests failed immediately: one legitimate paste emits two packets in the same tick. A burst allowance passes real use and still bounds a flood. |
| — | A scripted client harness (TST-04) was not built; the click arithmetic was extracted and unit-tested instead | Its acceptance needs a GPU client and a committed harness world, and it is explicitly not a CI gate — it could be written here but never verified, and unverified test infrastructure is trusted test infrastructure. The failure mode a GUI mod actually has is wrong hit-testing arithmetic, which needs no window: `common.gui.LinkScreenGeometry` owns it, both screens delegate to it, and 10 unit tests assert every boundary from both sides. |
| — | Manual preset sync kept despite `AttachmentType.sync` existing (AUD-05, REF-10) | Adopting the built-in means copy-on-write across every call site plus a client to verify the flush semantics — the same wall TST-04 hit. The manual sync is gametested end to end and BUG-01 is covered; trading tested code for untested code to save a few lines is the wrong direction. Recorded as accepted debt rather than silent debt. |
| — | The Move-less overlay is a generated texture variant, not a runtime fill (REL-04) | The glyph occupied exactly the 18x18 rect the fill covered, so the variant is pixel-identical (verified: 0 pixels changed outside the rect) and 1.2 KB instead of 3.7 KB. Drawing a rectangle over UI artwork is a symptom, not a fix. |
| — | SEC-02's config flag was replaced by real protection-mod vetoes (1.21.1-1.9.3) | The original reasoning — that posting `BreakEvent` would drive drops, stats and neighbour updates — was wrong: those come from `Level#destroyBlock`, not from the event, whose listeners can only veto. Create itself posts `BreakEvent` as a permission probe (`IWrenchable`, `FactoryPanelBlock`), and `ServerLevel#mayInteract` covers only spawn protection and the world border, so `canEdit` never covered claim mods. `moveRange = 0` stays as a blunt opt-out. |
| — | `PlayerInteractEvent.RightClickBlock` is never posted as a permission probe | Create's own handlers act on it — `WrenchEventHandler` rotates a block for a held wrench, `ClipboardValueSettingsHandler` copies settings — so a speculative post performs the interaction instead of asking about it. `BreakEvent` and `EntityPlaceEvent` are safe because listeners only veto. |
| — | `README.md` is the maintainer's file; agents may not edit it | It is the public storefront, written in the maintainer's voice. Other files must not point at README sections either — a changelog line once said 'see the README' for a section the maintainer then deleted. |
| — | Optional test mods are downloaded by `scripts/fetch-test-mods.*`, pinned to Sable 1.2.2 | Sable 2.x declares `neoforge [21.1.228,)` and FML refuses to load it against the `neo_version` pin (21.1.219), so the audit could not run at all with the newest build. 1.2.2 is the newest 1.21.1 build that accepts 21.1.219 and bundles the identical `sable-companion 1.6.0`, so the API under audit is the same. Raising the pin just to run the newest Sable would raise this mod's published minimum NeoForge version for every user — a real compatibility cost for a test — so the pin stays and the test mod is versioned instead. |
| — | An unsupported optional-mod version disables its feature instead of attempting it (CMP-01) | A minor compat must not be able to crash the game: a moved class throws `NoClassDefFoundError`, a changed signature throws `NoSuchMethodError`, and both are `LinkageError`s that `catch (Exception)` does not see. The version gate runs before any of that mod's classes are loaded, probes use class-name strings rather than `instanceof`, and every entry point catches `Throwable` and disables for the session. The accepted worst case is "the menu does not open, with one WARN naming both versions" — losing a convenience is recoverable, a crash in a GUI mod is not. |
| — | Frequency Create's menu is subclassed via a `compileOnly` Modrinth-maven dependency (CMP-01) | Modrinth serves every project file as a maven artifact, so an optional mod can be a compile-time dependency without vendoring a jar or adding a CI download step — Gradle caches it once per machine. That is what makes subclassing possible, and subclassing is what removes the copy: their packet dispatches `swapSymbol` virtually, so the pick can be redirected into our slot while their own screen renders. The cost is a build-time contract on their constructor, which fails our build loudly at the next pin bump rather than degrading at runtime. |

| — | `mod_version` stays `1.21.1-1.9.3` through CMP-01 rather than bumping for the new payload | The maintainer sets release versions, not the agent. It is safe today only because no `1.9.3` build has ever been published — the repo carries no release tags — so the payload set can still change within that version. **The moment a 1.9.3 jar ships, this becomes a protocol problem**: `mod_version` is the handshake version, so two different 1.9.3 builds would negotiate successfully while one of them lacks `OpenSymbolPickerPayload`. Bump before the next payload change after the first published 1.9.3. |

## Open questions

1. Does the preset panel bug reproduce on a dev client as described, or is there a sync path
   not obvious from static reading? Confirm before/after for BUG-01's changelog entry.
   **Owned by AUD-05** — resolve there before BUG-01 is implemented.
2. Should the move feature bypass protection mods by design (documented limitation) or integrate
   with `BlockEvent.BreakEvent`? Resolve as SEC-02.
3. Keep `PRESET_COUNT = 4`, or make the row count configurable? Decide before REF-07 so the
   layout class is designed once.
4. Does the `TinyRedstoneLink` method-table restriction apply on the client as well as the
   server? If it is server-only, `TinyRedstoneCreateCompatibility` can be materially simplified.
   Owned by AUD-01.
5. Was `mod_version`-as-protocol-version a deliberate choice or an artifact of copying the MDK
   template? Answer determines whether AUD-04 keeps or replaces it.
