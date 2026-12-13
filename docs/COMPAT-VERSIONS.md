# Compatibility version record

**Which upstream build each optional integration was written against.** [`REFERENCE-SOURCES.md`](REFERENCE-SOURCES.md)
records what is *cloned* here; this file records what the *code targets*. They are not the same
thing and can differ — TinyCreate's clone is 1.3.0 while the audited jar is 1.3.1, and Sable's
clone is 2.0.7 while the runtime we can actually load is 1.2.2.

## Why this file exists

The Frequency Create compat was a copy of that mod's symbol menu as it existed in **v0.1.5**. In
v0.1.6 the mod tiered every symbol item (`symbol_a` → `brass_symbol_a`, plus andesite, copper and
creative families) and added a fourth category. Nothing recorded which version the copy came from,
so:

- the break was invisible for four releases (0.1.6, 0.1.6a, 0.2.0, 0.2.1 — from 2026-07-15),
- when it surfaced, there was no way to tell *which* version to diff against, and
- the doc comment claiming the list mirrored upstream was quietly false the whole time.

Recording the target version turns "the compat is broken, where do I start?" into "diff v0.1.5
against v0.2.1, starting at these three files". The version is also the *evidence*, not a guess:
each row says how it was determined, so a wrong claim is falsifiable.

The Frequency Create row is now **0.2.1**, because CMP-01 replaced the copy with a subclass of their
menu: there is no local symbol list or layout left to drift, and the compile dependency pins the
version we build against. The row still matters — it is what tells the next reader which release to
diff when the subclass stops compiling.

## Optional integrations

| Integration | Mod id | Code targets | How that was determined | Diff first |
|---|---|---|---|---|
| Frequency Create symbols and picker | `frequency` | **0.2.1** (`78fc8fc`, released 2026-10-29) | Compile-time target: `gradle.properties` pins `frequency_version=0.2.1`, resolved as `compileOnly` from the Modrinth maven, and the compat subclasses `SymbolSwapMenu` and calls `FrequencyModItems.getAll*SymbolStacks()` — so a release that changes either fails our build rather than degrading at runtime. Runtime target: `FrequencyCompat.SUPPORTED_VERSIONS` is the same string, and `FrequencySymbolGameTests` passes against the 0.2.1 jar in `run/mods`. **Was v0.1.5** until CMP-01; that copy of the picker went stale at v0.1.6 and is deleted. | `world/inventory/SymbolSwapMenu.java` (constructor + `swapSymbol`), `init/FrequencyModItems.java` (symbol lists), `client/gui/BaseSymbolSwapScreen.java` (what their screen expects), `network/SymbolSwapPacket.java` (the virtual dispatch we rely on) |
| Create Utilities void links | `createutilities` | NeoForge port **0.3.2** (`bfb6845`) | Reflection surface (`VoidLinkBehaviour#getOwner`, `#setOwner`, `#canInteract`, `#testHit`, `TYPE`) checked member-by-member against that clone; nothing indicates an older target. | `me/duquee/createutilities/blocks/voidtypes/VoidLinkBehaviour.java` |
| Create: Propulsion Simulated vector thrusters | `propulsionsimulated` | **2.1** (`7fb1a22`) | `VectorRedstoneLinkBehaviour` with the four side `TYPE`s and `setFrequency(boolean, ItemStack)` / `getFrequency(boolean)` / `testHit(Boolean, Vec3)`, all resolved against that clone. | `content/thruster/vector_thruster/VectorRedstoneLinkBehaviour.java` |
| TinyCreate tiny links | `tinycreate` | **1.3.1** (jar the AUD-01 evidence was reproduced on) | The audit gametest asserts against the 1.3.1 jar. **The reference clone is 1.3.0**, one release behind — do not read it as the target. Only the `linkProvider` field is touched; the method table is never read. | `com/dfined/minecraft/create/TinyRedstoneLink.java` |
| Tiny Redstone panel | `tinyredstone` | **1.21.1-6.1.6** (`8dfdef6`) | Class names only (`PanelTile`, `PanelCellPos`), reached reflectively. | `com/dannyandson/tinyredstone/blocks/PanelTile.java` |
| Sable sublevels | `sable` + `sablecompanion` | companion API **1.6.0**, runtime-verified against Sable **1.2.2** (dev gametest) and **2.0.6** (manual server) | `SableHelper` reflects `SableCompanion#INSTANCE` and `distanceSquaredWithSubLevels(Level, Position, Position)`. Both bundles ship companion 1.6.0, so the reflected API is identical. The split is a dev-environment constraint, not a mod one: the dev gametest runs on NeoForge 21.1.219, where Sable 2.x refuses to load (it needs 21.1.228), while the manual test server runs NeoForge 21.1.268 and therefore Sable 2.0.6 — the version the client has. | `dev/ryanhcode/sable/companion/SableCompanion.java`, then `ActiveSableCompanion` |
| Create: Connected linked transmitters | `create_connected` | **1.3.4-mc1.21.1** (`741c951`) | Registry-id string match only (`create_connected:linked_*`); no API is touched, so only a block rename can break it. | the block registry ids, not source |

## Pinned build dependencies

Not listed above, because they are pinned in one place and a mismatch fails the build or the run
rather than degrading silently: **Create** `6.0.10-280`, **Ponder** `1.0.82`, **Flywheel** `1.0.6`,
**Registrate** `MC1.21-1.3.0+67`, **JEI** `19.21.0.247`, **EMI** `1.1.22+1.21.1` — all in
[`gradle.properties`](../gradle.properties). Create is a compile dependency, so the compiler is the
check; the rest are runtime-only.

## When an upstream mod updates

1. Find its row. If there is no row, the integration is undocumented — add one before changing code.
2. Diff the recorded version against the new one, starting at the **Diff first** path.
3. Change the compat code and this row **in the same commit**; add a `CHANGELOG.md` line if the
   change is user-visible (a symbol list that gains entries is not; a menu that stops opening is).
4. If a mod is dropped, delete its row — a stale row is worse than no row, because the next reader
   will diff against a version nobody targets.

Recording a version is not a promise to support it forever: it is the answer to "what did this code
assume?", which is the first question when an integration breaks.
