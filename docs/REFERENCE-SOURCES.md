# Reference Sources

Upstream source code for every mod this project integrates with, so a fresh workspace can be
made ready for cross-referencing without hunting for repositories.

**The clones are not committed.** They total ~260 MB and are third-party code under their own
licenses. They live **outside the mod repository**, at the workspace root:

```
E:\modmaking\                       <- workspace root
├── Create-Redstone-Link-GUI\       <- this repository
└── _references\                    <- cloned reference sources (not in git)
    ├── Create\
    ├── Ponder\
    └── ...
```

Setup is one command — see [Fetching the sources](#fetching-the-sources).

## Index

Legend: **Required** = a hard dependency of this mod · **Optional** = integrated when present at
runtime · **Tooling** = needed to write or understand the integration.

| Repo | Role | Branch | Pinned commit | Head date | Size |
|---|---|---|---|---|---|
| [Create](https://github.com/Creators-of-Create/Create) | Required | `mc1.21.1/dev` | `37ea4af` | 2026-11-17 | 45 MB |
| [Ponder](https://github.com/Creators-of-Create/Ponder) | Required (via Create) | `mc1.21.1/dev` | `43a97d7` | 2026-11-14 | 1.9 MB |
| [Flywheel](https://github.com/Engine-Room/Flywheel) | Required (via Create) | `1.21.1/dev` | `b618116` | 2026-11-02 | 4.4 MB |
| [Registrate](https://github.com/tterrag1098/Registrate) | Tooling | `1.21.1/dev` | `80807a9` | 2026-06-12 | 0.7 MB |
| [Create-Utilities-NeoForge](https://github.com/SmartStreamLabs/Create-Utilities-Unofficial-Port-) | Optional | `main` | `bfb6845` | 2026-04-01 | 0.9 MB |
| [create-utilities-original](https://github.com/Duqueeee/create-utilities) | Optional (reference) | `forge-1.20.1` | `71a6198` | 2025-06-27 | 0.9 MB |
| [TinyCreate](https://github.com/DFined/TinyCreate) | Optional | `release-1.21.1` | `aa84a64` | 2026-06-28 | 0.3 MB |
| [Tiny-Redstone](https://github.com/dannydjdk/Tiny-Redstone) | Optional (via TinyCreate) | `1.21.1` | `8dfdef6` | 2026-08-23 | 1.2 MB |
| [create-propulsion-simulated](https://github.com/Propulsion-Team/create-propulsion-simulated) | Optional | `main` | `7fb1a22` | 2026-12-01 | 97 MB |
| [Simulated-Project](https://github.com/Creators-of-Aeronautics/Simulated-Project) | Optional | `main` | `1080f2a` | 2026-11-20 | 73 MB |
| [sable](https://github.com/ryanhcode/sable) | Optional | `main` | `9b1a3d1` | 2026-11-14 | 22 MB |
| [sable-companion](https://github.com/ryanhcode/sable-companion) | Optional | `main` | `652ecf0` | 2026-08-07 | 0.3 MB |
| [frequency-create](https://github.com/MaliceZed/frequency-create) | Optional | `NeoForge-1.21.1` | `78fc8fc` | 2026-10-29 | 2.4 MB |
| [JustEnoughItems](https://github.com/mezz/JustEnoughItems) | Optional | `1.21.1` | `ad3a87f` | 2026-11-29 | 6.8 MB |
| [emi](https://github.com/emilyploszaj/emi) | Optional | `1.21` | `bb8caa4` | 2026-11-22 | 2.4 MB |

Branches were chosen to match the versions pinned in [`gradle.properties`](../gradle.properties):
Create `6.0.10-280`, Flywheel `1.0.6`, Ponder `1.0.82`, Registrate `MC1.21-1.3.0+67`, JEI
`19.21.0.247`, EMI `1.1.22+1.21.1`.

## Fetching the sources

Run the setup script from anywhere; it clones into `_references/` next to the repository and
skips anything already present.

```powershell
# Windows
pwsh ./scripts/fetch-reference-sources.ps1
```

```bash
# Linux / macOS / Git Bash
./scripts/fetch-reference-sources.sh
```

Both use shallow single-branch clones (`--depth 1`), which is all that is needed to read the
code. To pin the exact commits in the table above:

```bash
pwsh ./scripts/fetch-reference-sources.ps1 -PinExact
```

**Verification status.** The PowerShell script was executed in this workspace: it resolves
`_references/` correctly, skips existing clones, and clones on a clean target. The `bash`
variant is provided for non-Windows machines but **has not been executed here** — the sandbox on
this host cannot run MSYS `bash.exe` (`couldn't create signal pipe, Win32 error 5`). Treat the
`.sh` as untested until someone runs it on Linux/macOS.

**About pinning.** At the time of writing every pinned commit *is* the current branch tip, so
`-PinExact` is a no-op today; it exists so that later runs can reproduce this exact state after
the branches move on. Note that `git fetch origin <sha>` is rejected by many servers
(`not our ref`), so the scripts fetch the SHA shallowly first and fall back to deepening the
branch to 500 commits before checking out. Only the deepen-then-checkout path could be
validated here.

### TLS troubleshooting

On this machine Git's default Windows TLS backend (schannel) fails with
`AcquireCredentialsHandle failed: SEC_E_NO_CREDENTIALS`. The scripts therefore pass
`-c http.sslBackend=openssl` to every git invocation. If clones fail with a credential or
certificate error, that flag is the fix:

```bash
git -c http.sslBackend=openssl clone --depth 1 <url> <dir>
```

## What each repo is for

### Create — `_references/Create`

The mod this project exists to extend. Most of the code here reaches into Create internals.

| Class | Used by |
|---|---|
| `content.redstone.link.LinkBehaviour` | [`FrequencyHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/common/menu/FrequencyHelper.java), [`RedstoneLinkMenu`](../src/main/java/com/ggrgg/createredstonelinkgui/common/menu/RedstoneLinkMenu.java) |
| `content.redstone.link.RedstoneLinkBlock` | mode toggle, click handling |
| `content.redstone.link.RedstoneLinkNetworkHandler.Frequency` | [`TinyRedstoneCreateCompatibility`](../src/main/java/com/ggrgg/createredstonelinkgui/common/TinyRedstoneCreateCompatibility.java) |
| `content.equipment.clipboard.ClipboardCloneable` | [`FrequencyPresetHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/common/preset/FrequencyPresetHelper.java) |
| `content.logistics.factoryBoard.*` | [`RedstoneLinkMovePayload`](../src/main/java/com/ggrgg/createredstonelinkgui/common/network/RedstoneLinkMovePayload.java) (gauge constraints) |
| `foundation.blockEntity.behaviour.BlockEntityBehaviour` | everywhere |
| `AllPartialModels`, `content.redstone.analogLever.AnalogLeverBlockEntity` | [`BlockPreviewRenderer`](../src/main/java/com/ggrgg/createredstonelinkgui/client/screen/BlockPreviewRenderer.java) |

**Key entry points to read first:** `LinkBehaviour#setFrequency` (what a frequency write
actually does — including the network re-keying that the current field fallback skips), and
`getNetworkKey()` (the read path that replaces reflection per roadmap `REF-01`).

### Ponder — `_references/Ponder`

Ponder **bundles Catnip** in the published artifact — `ponder-neoforge-1.0.82+mc1.21.1.jar`
contains 274 `net/createmod/catnip/*` classes alongside its own. There is no separate Catnip
repo to clone; `net.createmod.catnip.*` lives under `Ponder/`.

| Class | Used by |
|---|---|
| `catnip.gui.element.GuiGameElement` | [`BlockPreviewRenderer`](../src/main/java/com/ggrgg/createredstonelinkgui/client/screen/BlockPreviewRenderer.java) |
| `catnip.render.CachedBuffers`, `SuperByteBuffer` | same |
| `catnip.outliner.Outliner`, `animation.AnimationTickHolder` | [`RedstoneLinkMoveHandler`](../src/main/java/com/ggrgg/createredstonelinkgui/client/RedstoneLinkMoveHandler.java) |
| `catnip.gui.widget.AbstractSimiWidget` | [`RedstoneLinkToggleWidget`](../src/main/java/com/ggrgg/createredstonelinkgui/client/screen/widget/RedstoneLinkToggleWidget.java) |
| `catnip.gui.UIRenderHelper`, `theme.Color`, `math.AngleHelper` | preview rendering |

> Note: a `Creators-of-Create/Catnip` repository does **not** exist (404). Catnip is part of
> Ponder.

### Flywheel — `_references/Flywheel`

`dev.engine_room.flywheel.lib.model.baked.PartialModel` is used by the block preview path.
`PartialModel.of(...)` takes a model `ResourceLocation` — see how the `simulated` throttle-lever
partial models are resolved in `BlockPreviewRenderer`.

### Create-Utilities-NeoForge — `_references/Create-Utilities-NeoForge`

The **unofficial 1.21.1 port** (`createutilities` mod id, maintained by SmartStreamLabs) — this
is the one that actually runs alongside Create 6.x. The original upstream
(`create-utilities-original`) stops at 1.20.1 and is kept only for historical comparison.

Target of the whole void-link feature. `me.duquee.createutilities.blocks.voidtypes.VoidLinkBehaviour`
supplies `getOwner`, `setOwner`, `canInteract`, `testHit`, and the `TYPE` field.
Used by [`VoidLinkHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/common/VoidLinkHelper.java)
and [`FrequencyHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/common/menu/FrequencyHelper.java).

> **Layout quirk:** this port does not use `src/main/java`. Sources are at
> `java/me/duquee/...` directly under the repo root. Search accordingly.

### TinyCreate + Tiny-Redstone — `_references/TinyCreate`, `_references/Tiny-Redstone`

TinyCreate's `com.dfined.minecraft.create.TinyRedstoneLink` is a panel cell whose frequencies
this mod edits; Tiny-Redstone supplies the panel framework
(`com.dannyandson.tinyredstone.blocks.PanelTile`, `PanelCellPos`).
Both are used by
[`TinyRedstoneCreateCompatibility`](../src/main/java/com/ggrgg/createredstonelinkgui/common/TinyRedstoneCreateCompatibility.java).

**Relevant to roadmap `AUD-01`:** `TinyRedstoneLink` imports
`com.mojang.blaze3d.vertex.PoseStack` and `net.minecraft.client.renderer.{MultiBufferSource,
RenderType, TextureAtlasSprite}` at file scope and declares
`render(PoseStack, MultiBufferSource, int, int, ...)`. So the class genuinely carries client
types in its method descriptors — consistent with the premise that reflective method-table
access could force those classes to load. The invariant is still **unaudited**; `AUD-01` is to
determine empirically whether it actually throws on a dedicated server, and whether the
restriction is server-only.

### create-propulsion-simulated — `_references/create-propulsion-simulated`

Supplies `dev.propulsionteam.propulsionsimulated.content.thruster.vector_thruster.VectorRedstoneLinkBehaviour`
with `WEST_TYPE`/`EAST_TYPE`/`DOWN_TYPE`/`UP_TYPE` behaviour types and
`setFrequency(boolean, ItemStack)` / `getFrequency(boolean)` / `testHit(Boolean, Vec3)`.
Used by [`VectorThrusterHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/compat/propulsion/VectorThrusterHelper.java).

### Simulated-Project — `_references/Simulated-Project`

`dev.simulated_team.simulated` — the Create Simulated / Aeronautics codebase. This is **not** the
same mod as create-propulsion-simulated despite the similar naming; this one is the source of the
`simulated:block/throttle_lever/*` partial models and the `getState()` reflection in
`BlockPreviewRenderer`'s linked-throttle preview.

### sable + sable-companion — `_references/sable`, `_references/sable-companion`

`sable` is the physics/sublevel mod; `sable-companion` is the tiny JiJ-able library that other
mods compile against. This project uses the companion only:
`dev.ryanhcode.sable.companion.SableCompanion` is an **interface** with a
`ServiceLoader`-populated `INSTANCE` field — which is exactly what
[`SableHelper`](../src/main/java/com/ggrgg/createredstonelinkgui/common/SableHelper.java)
reflects on to call `distanceSquaredWithSubLevels(Level, Position, Position)`.

Read `DefaultSableCompanion` in sable-companion for the no-Sable-installed fallback behaviour.

### frequency-create — `_references/frequency-create`

Source of the `frequency:symbol_*` items the symbol picker lists, and of the
`SymbolSwapScreen` layout this project's
[`SymbolPickerScreen`](../src/main/java/com/ggrgg/createredstonelinkgui/compat/frequency/SymbolPickerScreen.java)
re-implements. Compare against `maze.frequency.client.gui.SymbolSwapScreen` and
`DynamicGuiRenderer`; the atlas UV constants in our class are copied from them.

### JustEnoughItems / emi — `_references/JustEnoughItems`, `_references/emi`

Plugin APIs for ghost-ingredient drag and exclusion areas.

| API | Used by |
|---|---|
| `mezz.jei.api.gui.handlers.IGhostIngredientHandler`, `IGuiContainerHandler` | [`AddonJEIPlugin`](../src/main/java/com/ggrgg/createredstonelinkgui/compat/jei/AddonJEIPlugin.java) |
| `dev.emi.emi.api.EmiDragDropHandler`, `EmiRegistry` | [`AddonEMIPlugin`](../src/main/java/com/ggrgg/createredstonelinkgui/compat/emi/AddonEMIPlugin.java) |

Paths differ from most repos: JEI keeps its API under `Common/src/api/java/`, EMI under
`xplat/src/main/java/`.

## Not cloned

| Thing | Why not | Where to get it |
|---|---|---|
| **NeoForge** | Very large; sources are already generated locally | `Create-Redstone-Link-GUI/build/moddev/artifacts/neoforge-21.1.1-sources.jar` after any `./gradlew` run. Decompile/extract that instead of cloning. |
| **Minecraft** | Not distributable, and NeoForm already decompiles it | same `build/moddev/artifacts/` directory |
| **Create: Connected** | No public repository was found for the 1.21.1 line (`rbasamoyai/CreateConnected` and `Create-Connected` both 404 as of this writing) | `BlockPreviewRenderer` only matches its block ids by string (`create_connected:linked_*`), so source access is not required. If the repo reappears, add it to the script and this table. |
| **Catnip** | Ships inside Ponder (see above) | `_references/Ponder` |

## Refreshing

Reference clones drift. When a version in `gradle.properties` changes, re-fetch the matching
branch and update the commit column in the table above:

```bash
cd _references/Create && git fetch --depth 1 origin mc1.21.1/dev && git checkout FETCH_HEAD
```

A stale reference clone causes a specific, painful failure mode: you read an API signature that
no longer exists, or miss one that does, and the resulting code looks correct but does not
compile. Re-check the pinned version before trusting anything in `_references/`.

## Licensing

Every repository here is third-party code under its own license (Create is MIT; the Create
Utilities port preserves the original MIT license; Sable, Ponder, Flywheel, EMI and the rest have
their own terms — see each `LICENSE` file). These clones are for reading only. Do not copy
source into this repository without checking the license, and never commit the clones.