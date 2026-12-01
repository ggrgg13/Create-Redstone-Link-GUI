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
./gradlew build          # jar -> build/libs/createredstonelinkgui-<version>.jar
./gradlew runClient      # dev client
./gradlew runServer      # dev server (set run/eula.txt -> eula=true first)
./gradlew runGameTestServer
```

On Windows use `gradlew.bat`. First build runs the NeoForm decompile pipeline and can take a
long time with no output — that is not a hang.

**Toolchain is fixed:** Java 21 toolchain, Gradle wrapper as committed, ModDevGradle
(`net.neoforged.moddev`). Do not upgrade the wrapper or the plugin as a side effect of an
unrelated change; version moves are tracked roadmap items.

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
clone makes you write code against a signature that no longer exists), and `git` on this machine
needs `-c http.sslBackend=openssl` because the Windows schannel backend fails with
`SEC_E_NO_CREDENTIALS`.

## Version matrix

| Component | Version | Source of truth |
|---|---|---|
| Minecraft | 1.21.1 | `gradle.properties` `minecraft_version` |
| NeoForge | 21.1.1 | `gradle.properties` `neo_version` |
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
│   ├── menu/                      4 MenuTypes + AbstractLinkMenu (layout, ghost slots)
│   ├── network/                   11 CustomPacketPayloads, all client→server today
│   ├── preset/                    player attachment storage + ClipboardCloneable bridge
│   ├── <X>Helper / <X>Compatibility optional-mod bridges (reflection lives here)
├── client/                        client-only screens, widgets, input handlers
└── compat/                        optional integration entrypoints (jei, emi, frequency, propulsion)
```

**`common/` is the boundary that matters.** Anything under it is loaded on a dedicated server.
Adding a `net.minecraft.client.*` import, a `Screen`, `GuiGraphics`, or a client-only helper
reference to a `common/` class crashes dedicated servers. This is the single most common way to
break this mod — check it before every change under `common/`.

## Hard invariants

> **⚠ Inherited and unverified — read this before enforcing them.**
> This mod was written some time ago, when the author was new to Minecraft modding and
> agentic coding was far less capable. Much of what follows was learned by trial and error,
> not systematically verified, and it has not been re-checked against the current versions.
> Items here, and in the Reflection policy and Failure handling sections below, may be
> over-cautious, out of date, or simply wrong.
>
> Roadmap phase **0.5** (`AUD-01` … `AUD-05`) exists to re-derive them from evidence. Until an
> item has been audited, treat it as a **strong default rather than law**: follow it, but if it
> blocks a clearly better approach, verify the claim empirically first and then update this
> file and the roadmap's **Decision log** in the same change. Do not preserve a rule just
> because it is written here.

1. **Never access `TinyRedstoneLink`'s method table.** Being a client class, any
   `getDeclaredMethod` / `getMethod` / method iteration over it forces `PoseStack` to load and
   throws on a dedicated server. Access only the `linkProvider` **field**, and operate on
   `RedstoneLinkProvider`, which has no client imports. This rule is documented in
   `TinyRedstoneCreateCompatibility`; keep it there and keep obeying it. *(Unaudited — see
   `AUD-01`.)*

2. **`mod_version` is the network protocol version.** It is passed to
   `event.registrar(networkProtocol)`. Changing it is a protocol break — it must match between
   client and server. Do not bump it casually mid-development; note the consequence in the
   changelog when you do.

3. **Server is authoritative for frequencies and presets.** Client edits go through payloads.
   Client-side block-state writes are only acceptable as immediate visual feedback that the
   server corrects (see the S/R toggle widget). *(Unaudited — see `AUD-03`.)*

4. **Preset data lives in a player attachment.** Mutate it through `FrequencyPresetData`, never
   by hand-rolling NBT files.

5. **All packet handlers run inside `context.enqueueWork(...)`.** Keep that; payload handling
   runs off-thread.

## Reflection policy

Reflection is a last resort and is only justified for mods that cannot be compile dependencies.
*(Verification status: see `AUD-02` — the Create half of this policy was spot-checked but the
rest derives from the same untested experience as the section above.)*

- **Required dependency (Create):** use its public API. `LinkBehaviour#setFrequency`,
  `notifySignalChange`, `Frequency#getStack` and `getNetworkKey()` are all public — do not
  reflect on them.
- **Optional mods:** reflection behind a lazily-initialised, cached `check()` block that is
  guarded by a `Class.forName` presence test, exactly like the existing helpers.
- **Never** add a silent field-mutation fallback that changes semantics relative to the API it
  stands in for. If the API is missing, disable the feature and log it once at `WARN`.

## Failure handling

Optional-integration failures must be **observable**. Log once per failed resolution, naming
the mod, class and member, and what is consequently disabled. `catch (Exception ignored) {}` is
only acceptable for the expected "optional mod is not installed" case. Never use
`System.err` — use `CreateRedstoneLinkGUI.LOGGER`.

## Conventions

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
- [`TestProcedure.md`](TestProcedure.md) — manual verification procedure. Still at repo root;
  roadmap item **TST-03** moves it under `docs/` and ties its sections to roadmap IDs.

**This file is itself under audit.** The rules in *Hard invariants*, *Reflection policy* and
*Failure handling* are hypotheses pending roadmap Phase 0.5. Closing an `AUD-*` item means
editing this file — promoting the rule with the evidence that backs it, or deleting it.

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

## Before you call it done

- `./gradlew build` passes with no new warnings.
- If you touched `common/`, confirm no client-only imports were introduced there.
- If you touched networking, confirm client and server still agree on the payload registry.
- If you touched the GUI, confirm the preset panel is still reachable and not clipped.
- The relevant sections of [`TestProcedure.md`](TestProcedure.md) still hold.