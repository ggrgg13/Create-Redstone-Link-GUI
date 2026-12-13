# AGENTS.md

Guidance for contributors and automated coding agents working in this repository.
Read this before touching code.

## What this project is

A NeoForge client-side feature mod for **Minecraft 1.21.1** that replaces Create's
"hold items in hand to set redstone-link frequencies" interaction with a GUI. It reads and
writes frequencies on Create's `LinkBehaviour`, with optional integrations for Create Utilities
(void links), TinyCreate (tiny redstone links), Create: Propulsion Simulated (vector thrusters),
Sable (sublevel distance) and Frequency Create (symbol items), plus JEI/EMI drag support.

The mod id is `createredstonelinkgui`.

## Working with me

### Correct me — do not accommodate me

If I state something factually wrong — a misunderstanding of how this code works, how an API
behaves, why a bug happens, what a version supports — **stop and say so**. Do not quietly
build on top of an incorrect premise, and do not implement a workaround for a problem that
does not exist.

- State plainly what I got wrong and what the actual behaviour is.
- Back the correction with evidence: a file and line, a decompiled signature, a log, a test
  result. "I checked, and it's the other way round" is fine; "it depends" without a follow-up
  is not.
- If you are **not** sure I am wrong, say that too, and describe how to find out. A wrong
  correction is worse than an unexamined assumption — when it matters, verify before asserting.
- If the wrong premise is already in this repo's docs or code comments, fix the doc as part of
  the same change, so the error does not get inherited again.

Applies equally when the "me" in the sentence is a written assumption in `docs/` or in the
Hard invariants below — see the audit note preceding them.

### Do not edit `README.md`

The repository root `README.md` is **the maintainer's file only**. It is the public storefront
(Modrinth / CurseForge description) and is written in the maintainer's own voice, so an agent
editing it silently changes what the world reads.

- **Never modify `README.md`**, not even to fix a typo, update a version, or correct a link —
  including as part of an unrelated change, and including "obvious" improvements.
- If `README.md` needs a change, **say so in your reply** and let the maintainer make it.
- Documentation you own lives in [`docs/`](docs/README.md) and `AGENTS.md`. Put the content
  there instead, and do not duplicate it into the README.
- **Never point other files at a README section.** Changelog lines, roadmap notes and code
  comments must be self-contained, because a section named here can be deleted there without this
  file noticing. (This already happened: a changelog line said "see the README" for a section the
  maintainer then removed.)

### Commit at every milestone

When a task is finished and you stop to report, that is a milestone: **commit the work**.

- Use [Conventional Commits](https://www.conventionalcommits.org/): `type(scope): summary`
  with `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `chore`, `build` or `ci`.
- Subject line imperative, lowercase, no trailing period, ≤ 72 characters.
- Body (optional) explains **why**, wrapped at 72 columns; reference the roadmap item ID
  (`Refs: SEC-01`) and note anything the reader would otherwise have to reverse-engineer.
- One logical change per commit. A roadmap item plus its dashboard tick plus its changelog
  line is one commit; three unrelated roadmap items are three commits.
- **This repo has no prior commit convention worth preserving** — history like
  `menu interaction fix v2` and a duplicated `1.21.1-1.9.1` changelog heading is exactly what
  the convention above replaces. Do not imitate it.
- Never commit a broken build. Never commit generated output (`build/`, `run/`, `repo/`).

## Build & run

The project has a Gradle wrapper — always use it, never a system Gradle.

```bash
./gradlew build          # jar -> build/libs/createredstonelinkgui-<version>.jar, runs the unit tests
./gradlew test           # JUnit 5 inside FML, ~15 s
./gradlew runGameTestServer   # headless dedicated server, ~1 min cold / 15 s warm
./gradlew runClient      # dev client
./gradlew runServer      # dev server (set run/eula.txt -> eula=true first)
```

On Windows use `gradlew.bat`. First build runs the NeoForm decompile pipeline and can take a
long time with no output — that is not a hang.

**Toolchain is fixed:** Java 21 toolchain, Gradle wrapper as committed, ModDevGradle
(`net.neoforged.moddev`). Do not upgrade the wrapper or the plugin as a side effect of an
unrelated change; version moves are tracked roadmap items.

**The NeoForge pin is load-bearing.** Create declares `neoforge >= 21.1.219`, and FML enforces
that at load time. A lower `neo_version` does not fail the build — it fails every run
(`Mod create requires neoforge 21.1.219 or above`), which is how the dev environment silently
went unused before this was noticed.

## Tests

Two headless tiers, both wired into CI (`.github/workflows/build.yml`). See `docs/ROADMAP.md`
TST-01/TST-02 and TST-04 for what is deliberately *not* automated.

| Tier | Where | Command | What belongs there |
|---|---|---|---|
| Unit | `src/test/java/.../unit` | `./gradlew test` | codecs, NBT serialisation, index validation, pure logic, **screen hit-testing and layout arithmetic** |
| Gametest | `src/test/java/.../gametest` | `./gradlew runGameTestServer` | menus, payload handlers, block interactions, anything needing a `Level` |

**GUI logic goes in `common.gui.LinkScreenGeometry`, not in the screen.** A `Screen` cannot be
instantiated outside a client, so anything that only needs the maths belongs in that class where
the unit tier can assert it — hit-testing boundaries in particular, since a dead pixel row is
invisible in a screenshot. Screens delegate to it; they do not restate the numbers. There is no
scripted client harness (TST-04 closed as won't-fix: it needs a GPU client and a harness world, and
is not a CI gate), so this is the only automated coverage the GUI tier has.

`src/test` is bound to the mod with `mods { <modid> { sourceSet(sourceSets.test) } }` so FML's
`@GameTestHolder` scanner sees the gametests, while the jar never contains them. Structure
templates for gametests go in `src/test/resources/data/createredstonelinkgui/structure/`;
`empty.nbt` is a blank 16x4x16 air box that tests build on with `helper.setBlock(...)`.

Traps, all of which cost time to rediscover:

- **`ItemStack.equals` is identity, not content.** Compare with `ItemStack.matches(a, b)`.
- **Do not use `GameTestHelper#makeMockServerPlayerInLevel()`.** It fires `PlayerLoggedInEvent`,
  and Create's `GlobalRailwayManager#playerLogin` then sends `create:sync_edge_group` to a client
  that does not exist, throwing `UnsupportedOperationException` and killing the server before the
  test body runs. Use `TestPlayers.serverPlayerAt(...)`, which builds a `ServerPlayer` directly.
- **A freshly placed redstone link has no `LinkBehaviour` until it ticks.** `thenIdle(2)` after
  `setBlock` is not padding; `RedstoneLinkBlockEntity#tick` creates the behaviour on the first tick.
- **A hand-built `ServerPlayer` needs a connection before you change its game mode.**
  `ServerPlayer#setGameMode` sends a packet, and `ServerPlayerGameMode#changeGameModeForPlayer`
  builds a player-info packet that reads `player.connection.latency()`. `TestPlayers` wires a
  throwaway `EmbeddedChannel` connection for this reason.
- **A negative test proves nothing until you have seen it fail.** For permission and validation
  tests specifically, remove the check once and confirm the test goes red before believing it.
- **Audit gametests no-op when their optional mod is absent**, so CI stays green. To reproduce one
  locally, run `pwsh ./scripts/fetch-test-mods.ps1` (or the `.sh`), which downloads the pinned jars
  into `run/mods` (gitignored) — that directory is the gametest game dir. Do not fetch "latest":
  Sable 2.x requires NeoForge `[21.1.228,)` and will not load against the pin, so the script pins
  1.2.2. `TinyCreateAuditGameTests` asserts that `TinyRedstoneLink`'s method table still throws
  server-side; `SableAuditGameTests` asserts the companion API and the Euclidean no-op;
  `FrequencySymbolGameTests` asserts that a symbol pick lands in the link and not in the held
  item. A *failing* audit test is the signal that the rule it guards has died.
- **Gametests run on the server thread**, so a handler's `context.enqueueWork(...)` can be run
  inline by a fake `IPayloadContext`; see `FakePayloadContext`.
- Payload codecs are transport and accept any int. Validation lives in `handleServer`, so test it
  there rather than expecting the codec to reject nonsense.

## Reference sources

Upstream source code for every mod this project integrates with is cloned **outside the
repository**, at `<workspace>/_references/` (sibling of the repo directory). It is not committed
and is not part of the build.

```bash
pwsh ./scripts/fetch-reference-sources.ps1      # first-time setup, idempotent
pwsh ./scripts/fetch-reference-sources.ps1 -PinExact
```

[`docs/REFERENCE-SOURCES.md`](docs/REFERENCE-SOURCES.md) lists every repo with its branch, pinned
commit and the classes this mod pulls from it. Read upstream source there before assuming an API
signature — it is the ground truth that `references/api/` notes and memory are checked against.

Two traps: reference clones **go stale** when a version in `gradle.properties` changes (a stale
clone makes you write code against a signature that no longer exists), and a repository that is
not in `_references/` will tempt you into guessing its API. Add it to the script and the doc
instead.

**`docs/COMPAT-VERSIONS.md` records which upstream build each optional integration targets**, with
the evidence for that claim. A clone commit is not the same thing: the clone can be older than the
jar that was tested. When an optional mod updates, diff against the version recorded there, and
update the row in the same commit as the code — that record is what turns "the compat broke, where
do I start?" into a named diff. Leaving a row stale is worse than having no row.

## Version matrix

| Component | Version | Source of truth |
|---|---|---|
| Minecraft | 1.21.1 | `gradle.properties` `minecraft_version` |
| NeoForge | 21.1.219 | `gradle.properties` `neo_version` |
| Create | 6.0.10-280 | `gradle.properties` `create_version` |
| Parchment | 2024.11.17 / 1.21.1 | `gradle.properties` |
| Java | 21 | `build.gradle` toolchain |

`minecraft_version` and `neo_version` must always describe the same Minecraft release. The mod
version string (`mod_version`) is also the network protocol version — see below.

## Architecture map

```
com.ggrgg.createredstonelinkgui
├── CreateRedstoneLinkGUI          @Mod — registries, packet registration, common config
├── CreateRedstoneLinkGUIClient    @Mod(dist=CLIENT) — client config screen, client tick/input
├── Config / ClientConfig          ModConfigSpec holders
├── common/                        SERVER-SAFE. Must never import a client-only class.
│   ├── gui/                       LinkScreenGeometry — client-free hit-testing/layout maths
│   ├── menu/                      4 MenuTypes + AbstractLinkMenu (layout, ghost slots) + PresetLayout
│   ├── network/                   13 CustomPacketPayloads: 12 client→server, 1 server→client
│   ├── preset/                    player attachment storage + ClipboardCloneable bridge
│   ├── <X>Helper / <X>Compatibility optional-mod bridges (reflection lives here)
├── client/                        client-only screens, widgets, input handlers
└── compat/                        optional integration entrypoints (jei, emi, frequency, propulsion)
```

**`common/` is the boundary that matters.** Anything under it is loaded on a dedicated server.
Adding a `net.minecraft.client.*` import, a `Screen`, `GuiGraphics`, or a client-only helper
reference to a `common/` class crashes dedicated servers — *verified*, AUD-05: a temporary
reference to `Minecraft` produced `RuntimeException: Attempted to load class
net/minecraft/client/Minecraft for invalid dist DEDICATED_SERVER` from `RuntimeDistCleaner`. It is
a hard crash the moment the class is loaded and used, not a silent degradation, which is why it is
worth checking before every change under `common/` rather than after.

## Hard invariants

> **Status: audited.** Every rule below was re-derived from evidence by roadmap phase 0.5
> (`AUD-01` … `AUD-05`) and names the check that keeps it honest — a gametest, a source diff, or a
> manual TestProcedure row where no automated tier can reach. The original list was written by trial
> and error, when the author was new to modding; the audits found parts of it over-cautious, out of
> date, or simply wrong, and rewrote those parts. These are tested rules, not folklore.
>
> They remain hypotheses in principle. If one stops being true — a test goes red, an upstream
> release changes the behaviour, a clearly better approach contradicts it — verify, then **delete or
> rewrite the rule in the same change** and add a row to the roadmap's Decision log. Do not add a
> rule here that has no evidence behind it: that is how the original list accumulated guesses.

1. **Never access `TinyRedstoneLink`'s method table.** Any `getDeclaredMethod` / `getMethod` /
   method iteration on `com.dfined.minecraft.create.TinyRedstoneLink` forces `PoseStack` to load,
   which throws on a dedicated server. Access only the `linkProvider` **field**, and then operate
   on `RedstoneLinkProvider`, which has no client imports. *(Verified — AUD-01.)*

   Evidence, reproduced on 1.21.1 / NeoForge 21.1.219 / TinyCreate 1.3.1 via
   `TinyCreateAuditGameTests`:

   - `linkProvider` field read: **works** (`RedstoneLinkProvider`).
   - `getDeclaredMethods()`: **throws** `RuntimeException: Attempted to load class
     com/mojang/blaze3d/vertex/PoseStack for invalid dist DEDICATED_SERVER`.
   - Control: `PoseStack`, `MultiBufferSource` and `RenderType` are each individually unloadable
     server-side, so the failure is the dist cleaner doing its job, not anything TinyCreate-specific.

   The restriction is **server-only** in principle — on a client those classes load fine and the
   method table would be readable. It is stated as an absolute rule anyway, because branching on
   dist to gain nothing would be strictly worse than the single field read that works on both
   sides. Do not weaken this to a dist check.

2. **`mod_version` is the network protocol version.** It is passed to
   `event.registrar(networkProtocol)` and checked during the NeoForge handshake: a mismatch is a
   **hard connection failure**, not a silent desync. Changing it is therefore a protocol break —
   it must match between client and server, and users on different builds cannot play together.

   *(Verified — AUD-04. Deliberate, and correct in effect so far: every release has changed the
   payload set, so lockstep has been the right requirement. The cost only appears for a release
   that changes no payload. When that happens, split out a `PROTOCOL_VERSION` constant bumped only
   on wire changes — do not do it speculatively.)*

   *(How it is checked: source-verified only — not automatable headlessly. TestProcedure **P1**.)*

3. **Server is authoritative for frequencies and presets.** Client edits go through payloads.
   Client-side block-state writes are only acceptable as immediate visual feedback that the
   server corrects — and only where the client already knows the edit is permitted. The S/R
   toggle is the one example: it flips the local block state for zero-latency feedback, but only
   after `PayloadGuards.canEdit` passes locally, because a denied payload sends no reply and the
   optimistic flip would otherwise latch a state the server never had. *(Verified — AUD-03.)*

   That is the boundary: an optimistic write is fine when the server's correction is guaranteed
   to arrive. If a denial can be silent, either do not write optimistically or add a pending
   state that expires. The toggle does the second thing in effect — the server pushes the real
   state back when it refuses (`RedstoneLinkModeTogglePayload#resyncClientState`), so the
   permission refusal cannot leave a stale local mode behind.

   *(How it is checked: server-side handlers by `LinkPermissionGameTests`; the client-side
   optimistic path is manual — TestProcedure **P2**.)*

4. **Preset data lives in a player attachment.** Mutate it through `FrequencyPresetData`, never
   by hand-rolling NBT files. *(How it is checked: `FrequencyPresetDataTest` and
   `PresetSyncGameTests`, both in CI.)*

5. **All packet handlers run inside `context.enqueueWork(...)`.** Keep that; payload handling
   runs off-thread. *(How it is checked: `PayloadHandlerConventionTest` — it reads the source and
   fails on any `handleServer` that does not, ROADMAP TST-05.)*

## Sublevels (Sable): distance is not vanilla

*(Verified against Sable and sable-companion sources in `_references/`.)*

Sable turns parts of the world into physics entities — the mechanism that lets Create: Aeronautics
build moving ships. The implementation detail that matters here:

- A sublevel's contents are **not** in a separate dimension. They are stored at a **plot** far
  out in the parent `ServerLevel` — `SubLevelContainer.DEFAULT_ORIGIN = 10000` plots at
  `DEFAULT_LOG_PLOT_SIZE = 7` (2048 blocks) ≈ **20.5 million blocks out**.
- `ServerSubLevel#getLevel()` returns **the parent level** ("the parent level of this sub-level").
- A `Pose3d` projects plot coordinates to the logical (rendered/physical) location.

So a player standing **on land** and a redstone link on a moving ship **are in the same
`Level`** but in different coordinate spaces. `player.distanceToSqr(linkPos)` then returns
`≈ 20_000_000²` and the check fails closed: the player cannot reach a link that is visibly within
arm's length.

Standing **on** the ship is the same space as the link, so plain distance works and always has —
which is why opening a link's GUI while aboard needed no Sable awareness and was never a
regression. The cases that need projecting are the cross-space ones: land ↔ ship, and ship ↔
adjacent ship.

**Rule: every distance check that can compare two coordinate spaces must use
`SableHelper.distanceSquared(...)`**, which delegates to
`SableCompanion#distanceSquaredWithSubLevels(Level, Position, Position)`. That helper projects
each point out of its plot before measuring, and is a **no-op when neither point is in a plot**
(`if (subLevel == null) return dest.set(pos)`), so applying it is safe for ordinary world play.

Which checks can compare two spaces:

| Comparison | Sable-aware? | Why |
|---|---|---|
| player ↔ block (`withinReach`, move range, `stillValid`) | **required** | Player in the world, link on a projected ship; or two adjacent ships |
| block ↔ block (move source→target) | **required** | Moving a link on or off a ship |
| gauge ↔ target (24-block rule) | **vanilla, on purpose** | A gauge cannot leave its sublevel, so panel and target always share one space — this also matches Create's own `FactoryPanelBehaviour` |

**Only apply it where the operands can actually be separated.** A gauge is attached to its
sublevel, so its 24-block rule is a same-space measurement and Create's plain
`BlockPos#closerThan` is the correct arithmetic to copy. Wrapping it in Sable would be harmless
but would mislead the next reader into thinking a cross-space gauge is possible.

Traps:

- **Pass the level the positions are expressed in** — `player.level()` for player↔block, the
  block's level for block↔block. With Sable these are the same parent level, but never pass a
  level from a different dimension.
- **Preserve the comparison's exact reference point.** `withinReach` measures to the block
  *corner* and `Vec3i#closerThan` is a strict `<`; converting to block centres silently shifts
  every threshold by up to ~0.87 blocks.
- **Absent Sable, fall back to Euclidean** — correct for same-space play. Installed but API
  changed → one `WARN` (POL-01), never silence. `SableHelper` publishes the resolved instance
  through a `volatile` field written **last**, so the fast path after resolution takes no lock
  while still seeing the method reference — `withinReach` runs per payload and `stillValid` runs
  every tick.
- **sable-companion's own fallback has a bug worth knowing**:
  `DefaultSableCompanion#distanceSquaredWithSubLevels(Position, Position)` computes
  `b.y() - b.y()` = 0, so if `SableCompanion.INSTANCE` ever resolves to that class, Y distance is
  ignored. We only use `INSTANCE`, which a real install points at `ActiveSableCompanion`.

Sable is not installed in `run/mods` by default, so **no automated tier exercises the cross-space
case**. `SableAuditGameTests` covers what it can without a sublevel: the reflected API still
matches what `SableHelper` looks up, and two ordinary world points still measure Euclidean (the
no-op-projection claim this rule rests on). Both no-op without the companion, so CI stays green.

**Verified with Sable installed** (`pwsh ./scripts/fetch-test-mods.ps1`, version 1.2.2): the audit
logged `companion API: INSTANCE=true method=true
(INSTANCE=dev.ryanhcode.sable.ActiveSableCompanion)` and all 52 gametests passed, so the
`volatile`-published path now measures through the real projection in ordinary world play instead
of being reasoned about.

**Sable 2.x will not load in the dev environment.** It declares `neoforge [21.1.228,)` and the pin
is 21.1.219 — FML refuses it at load time (`Missing or unsupported mandatory dependencies`), the
same failure shape as Create's own floor. Do not "just get the latest": the script pins 1.2.2,
which accepts 21.1.219 and bundles the same sable-companion 1.6.0. The **manual test server** runs
NeoForge 21.1.268 and therefore Sable 2.0.6, the version the client has — see
[`TEST-PROCEDURE.md`](docs/TEST-PROCEDURE.md) prerequisites.

TestProcedure M1–M4 remain the only proof that a link on a ship is reachable at all — constructing
a sublevel needs Sable's own construction path and a physics tick, which a gametest does not have.

## Reflection policy

*(Verified — AUD-02. Re-derived from evidence rather than inherited.)*

Reflection is a last resort. What it buys, and when it is the right tool:

**Never reflect on a compile dependency.** Create is `required`, so use its public API and let the
compiler check it. `LinkBehaviour#setFrequency`, `#getNetworkKey`, `#notifySignalChange` and
`Frequency#getStack` / `Frequency#of` are public, and were re-confirmed against Create
`6.0.11-346` (the newest 1.21.1 line) as well as the pinned `6.0.10-280` — same signatures on
both, so a Create bump will not break the call sites silently. Do not "defensively" reflect here;
that only removes the type system's help.

**Optional mod with a maven coordinate: prefer `compileOnly` + a presence-gated direct call.**
JEI and EMI already work this way — the plugin classes are ordinary typed code, only ever loaded
after the host mod asks for them. It is less code than a reflective bridge, fails at compile time
instead of at runtime, and the gate is the host's own plugin loader rather than a hand-rolled
`Class.forName`. Use this for new optional integrations.

**Optional mod without a maven coordinate: reflection, in this exact shape.** Create Utilities,
Sable and Create: Propulsion Simulated publish no artifact this project can compile against, so
reflection is the only option. The shape that makes it safe:

- A single probe, `synchronized`, guarded by one `boolean checked` flag. Probes are reached from
  enqueued payload tasks, i.e. from more than one thread — an unsynchronised probe can publish a
  half-initialised set of statics.
- Absence of the mod is expected: log at `DEBUG` and disable the feature.
- Presence of the mod with a member missing is a **bug in that mod's update**: log at `WARN`
  once, naming mod, class and member, and say what is now disabled. Never swallow it.
- **No field-mutation fallback that changes semantics.** If the API is missing, disable the
  feature. A partial write leaves the system in a state the API was there to prevent — the old
  `FrequencyHelper` fallback set frequency fields directly and skipped Create's network
  re-keying, leaving links transmitting on their old frequency (REF-02).
- Permission checks fail **closed**: `VoidLinkHelper#canInteract` answers "no" when ownership
  cannot be verified while the mod is installed (POL-01).

**Optional mod published on the Modrinth maven: `compileOnly` + a typed bridge, presence-gated.**
Frequency Create has no maven of its own, but Modrinth serves every project file as an artifact, so
`compileOnly "maven.modrinth:frequency-create:0.2.1"` makes their types available at compile time
while their mod supplies them at runtime. That is what lets the compat *subclass* their menu, which
reflection cannot do. The price is that a compile dependency on an optional mod needs a gate:
`FrequencyCompat` checks presence, an exact version, an API-shape probe (by class name, never
`instanceof`) and that the override really binds, and every entry point catches `Throwable` —
`LinkageError` is an `Error`, so `catch (Exception)` would miss exactly the failure this guards.
The contract is that an unsupported version disables the feature; it never crashes. Pin the version
in `gradle.properties`, record it in `docs/COMPAT-VERSIONS.md`, and widen
`FrequencyCompat.SUPPORTED_VERSIONS` only after diffing and testing the new release.

**TinyCreate is a special case**: reflection is restricted to *fields*, never the method table —
see invariant 1 above, which is now backed by a stack trace.

## Failure handling

Optional-integration failures must be **observable**. Log once per failed resolution, naming
the mod, class and member, and what is consequently disabled. `catch (Exception ignored) {}` is
only acceptable for the expected "optional mod is not installed" case. Never use
`System.err` — use `CreateRedstoneLinkGUI.LOGGER`.

## Conventions

- **Every new payload handler calls `PayloadGuards`.** `withinReach` + `canModifyBlock` for
  anything that edits a block's contents, `canPlaceBlock` for the target of a move,
  `notSpectator` for handlers that only write the sender's own attachment. These features perform
  no vanilla block interaction, so nothing — permissions, spawn protection, protection mods — is
  checked for free. A handler without the guard is a security bug, not a style issue. See ROADMAP
  SEC-01/SEC-02. `PayloadHandlerConventionTest` enforces this by scanning `common/network`: a
  payload with no `handleServer` must be listed in that test's `NO_SERVER_HANDLER` with a reason,
  so the check cannot be satisfied by renaming the handler.
- **`canEdit` alone does not cover claim mods.** It reaches vanilla `Level#mayInteract`, which is
  spawn protection and the world border only. Use `canModifyBlock` (posts `BlockEvent.BreakEvent`)
  or `canPlaceBlock` (posts `BlockEvent.EntityPlaceEvent`), which is how a protection mod gets a
  chance to veto. Never post `PlayerInteractEvent.RightClickBlock` as a probe — Create's own
  handlers act on it, so it performs the interaction instead of asking about it.
- **A refusal must not be silent where the client wrote optimistically.** The S/R toggle flips
  locally for latency; when the server refuses, it pushes the real state back
  (`ClientboundBlockUpdatePacket`) or the client would show a mode the server never had (AUD-03).
- **Text:** all user-facing strings go through `Component.translatable(...)` with keys under
  `gui.createredstonelinkgui.*` / `container.createredstonelinkgui.*`, and must be added to
  **both** `en_us.json` and `zh_cn.json`.
- **Constants:** layout values live in one place. If a value must be visible to both `common`
  and `client`, put it in a client-free class rather than duplicating it with a "MUST MATCH"
  comment.
- **Indentation:** 4 spaces, matching the existing files. Do not reformat untouched code.
- **Comments:** document *why*, especially around reflection, event ordering, and packet
  sequencing. Existing files already do this — follow the local style.

## Documentation duty

[`docs/`](docs/README.md) is **tracked, not ignored**. It is the engineering record.

- [`docs/CODE-REVIEW.md`](docs/CODE-REVIEW.md) — append-only baseline review. Do not rewrite.
- [`docs/ROADMAP.md`](docs/ROADMAP.md) — the live progress tracker. This is where work is
  planned, claimed and ticked off.
- [`docs/TEST-PROCEDURE.md`](docs/TEST-PROCEDURE.md) — manual verification procedure, with a
  table mapping each roadmap item to the section that verifies it.
- [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md) — why each optional-integration bridge looks the
  way it does, which mods are supported by the generic `LinkBehaviour` path, and what is verified
  versus assumed. Read before changing anything under `compat/` or any `*Helper`.
- [`docs/COMPAT-VERSIONS.md`](docs/COMPAT-VERSIONS.md) — which upstream build each optional
  integration's code targets, how that was determined, and where to start diffing when it updates.

**This file is itself under audit, and Phase 0.5 is closed.** Every rule in *Hard invariants*,
*Reflection policy* and *Failure handling* now carries its evidence and the check that keeps it
honest. Closing an `AUD-*` item meant editing this file — promoting the rule with the evidence, or
deleting it. Hold any new rule to the same bar.

When you complete roadmap work:

1. Flip the item's `- [ ] **Status** — todo` line to `- [x] **Status** — done (<version>)`,
   in the same commit as the fix.
2. Update the dashboard counts.
3. If user-visible, add a `CHANGELOG.md` entry.
4. If you deviate from the plan, add a row to the roadmap's **Decision log** rather than
   editing the item away.
5. If an item becomes obsolete, mark it `- [x] **Status** — won't fix: <reason>`. Never delete it.
6. Commit — see *Commit at every milestone* above. The doc update is part of that commit, not
   a follow-up one.

**After any bulk edit to a long doc, verify the tail.** A splice with a stale line anchor once
truncated 236 lines of `ROADMAP.md` — the TST-04 section, the whole decision log and the open
questions — and the dashboard kept citing items that no longer existed. Cheap guards: print the
last few headings, and re-run the per-item status audit (count `### ID` headings and the
`- [x]`/`- [ ]` line under each) rather than trusting the dashboard.

## Before you call it done

- `./gradlew build` passes with no new warnings (it runs the unit tests).
- `./gradlew runGameTestServer` passes if you touched `common/` or a payload handler.
- If an existing test now fails because behaviour changed on purpose, update the test in the
  same commit and say why — do not delete it.
- If you touched `common/`, confirm no client-only imports were introduced there.
- If you touched networking, confirm client and server still agree on the payload registry.
- If you touched the GUI, confirm the preset panel is still reachable and not clipped.
- The relevant sections of [`docs/TEST-PROCEDURE.md`](docs/TEST-PROCEDURE.md) still hold.
