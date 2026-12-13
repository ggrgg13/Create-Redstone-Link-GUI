# Compatibility notes

Why the optional-integration code looks the way it does, and how much of it is actually
verified. Read this before changing anything under `compat/` or any `*Helper`.

**Which upstream version each bridge targets** is recorded in
[`COMPAT-VERSIONS.md`](COMPAT-VERSIONS.md). Check it before diagnosing a broken integration: it
says what the code assumed and where to start the diff.

Two rules from AGENTS.md apply throughout: optional-mod failures must be **observable**
(debug on absent, warn-once on broken), and probes must be `synchronized`.

## The generic path: anything that registers a Create `LinkBehaviour`

The mod does **not** have a per-mod hook for "link-like block entities". It resolves the shared
Create behaviour and works with whatever is behind it:

```java
BlockEntityBehaviour.get(blockEntity, LinkBehaviour.TYPE)
```

Five sites use it: `ClientClickHandler` (does this block open the GUI), `RedstoneLinkMenu`,
`OpenLinkMenuPayload`, `RedstoneLinkFrequencyPayload`, `RedstoneLinkMovePayload`.

So any mod that registers a `LinkBehaviour` as a `BlockEntityBehaviour` is supported with no
dedicated compat. Confirmed examples:

| Block entity | How it registers | Status |
|---|---|---|
| Create `RedstoneLinkBlockEntity` | Create itself | tested |
| Create: Aeronautics `AbstractLinkedReceiverBlockEntity` | `addBehaviours` does `behaviours.add(this.link)` with `LinkBehaviour.receiver(...)` | supported; verified manually before 1.9.3, **not** in any automated tier |

This is why "add compat for X" is often **not** the right answer: if X reuses Create's link
behaviour, it already works. Only reach for a new bridge when X has its own behaviour type
(as CPS and Create Utilities do).

> Create: Aeronautics (`_references/Simulated-Project`) ships an `AGENTS.md` with a strict
> "no LLM contributions" policy covering comprehension and testing. Do not read or analyse that
> repository; treat the row above as the boundary of what we rely on.

## Integrations

| Mod | Detected by | Bridge style | Why this shape | If absent |
|---|---|---|---|---|
| **Create** (required) | compile dependency | typed API | `LinkBehaviour#setFrequency`, `#getNetworkKey`, `#notifySignalChange`, `Frequency#of/getStack` are public | n/a |
| **Create Utilities** (void links) | `Class.forName("me.duquee.createutilities.blocks.voidtypes.VoidLinkBehaviour")` | reflective | no artifact to compile against; ownership API is the mod's own | void-link feature off; `VoidLinkHelper#canInteract` **fails closed** |
| **Create: Propulsion Simulated** | `Class.forName(...VectorRedstoneLinkBehaviour)` | reflective | four separate `BehaviourType`s (`WEST/EAST/DOWN/UP`), one per thruster face, keyed by a side string | vector-thruster frequencies off |
| **TinyCreate + Tiny Redstone** | `Class.forName("com.dfined.minecraft.create.TinyRedstoneLink")` | **field-only** reflection | touching that class's method table loads `PoseStack`, which throws on a dedicated server (AUD-01) | tiny-link support off |
| **Frequency Create** | `ModList` + version gate, then `compileOnly` types | **their menu, subclassed** | their packet dispatches virtually, so `swapSymbol` can be redirected into our slot; the copied UI went stale in a single release (CMP-01) | picker off, one WARN; every other feature unaffected |

Target versions for every row above: [`COMPAT-VERSIONS.md`](COMPAT-VERSIONS.md).
| **Sable + sable-companion** | `Class.forName("dev.ryanhcode.sable.companion.SableCompanion")` | reflective, `INSTANCE` | companion library is the authors' supported API; no maven coordinate here | distance falls back to Euclidean |
| **JEI / EMI** | plugin loader | `compileOnly`, typed | the host gates loading, so reflective bridging is unnecessary | no ghost-drag |

## Why some code looks odd (keep these reasons)

- **TinyCreate is field-only.** `getDeclaredMethods()` on `TinyRedstoneLink` throws
  `RuntimeException: Attempted to load class com/mojang/blaze3d/vertex/PoseStack for invalid dist
  DEDICATED_SERVER`. Read the `linkProvider` field, then work on `RedstoneLinkProvider`. Guarded by
  `TinyCreateAuditGameTests`, which asserts the rule still holds.
- **Void-link ownership fails closed.** If Create Utilities is installed but `canInteract` cannot
  be resolved, the answer is "no" — a broken API must not become a permission hole.
- **`FrequencyHelper` reflects only for `VoidLinkBehaviour`.** Create is a compile dependency, so
  reflecting on `LinkBehaviour` only removed compiler safety.
- **CPS uses side keys** because one thruster block exposes four independent frequency pairs;
  the menu is per-side, not per-block.
- **Frequency Create's menu is reused, not copied.** Their `SymbolSwapMenu#swapSymbol` writes the
  player's inventory slot, so a copy of their screen was once the only way to write our ghost
  slots — and that copy broke the moment they tiered their items. The compat now subclasses the
  menu (their packet calls `swapSymbol` virtually) and opens it under *their* `MenuType`, so the
  screen is theirs and cannot drift. `FrequencyCompat` gates the whole thing on presence, an exact
  version, an API shape probe and a check that the override really binds; the worst case is a
  picker that does not open.
- **Every probe is `synchronized`** because it is reachable from enqueued payload tasks.

## What Sable already patches for us

Sable ships Create compat mixins (`sable-neoforge.mixins.json`, no config gate):

- `RedstoneLinkNetworkHandlerMixin` redirects `withinRange` in `updateNetworkOf` and projects both
  link positions before comparing against `linkRange`. **Create's link↔link range is already
  sublevel-aware — do not reimplement it.**
- `FactoryPanelConnectionHandlerMixin` redirects `BlockPos#closerThan` **only** in
  `FactoryPanelConnectionHandler.clientTick`. `FactoryPanelBehaviour`'s 24-block panel rule is
  *not* patched, so copying Create's vanilla arithmetic for the gauge rule is correct.

Neither Sable nor Create: Aeronautics patches distance globally (`Entity#distanceToSqr`,
`Vec3#distanceToSqr`, `BlockPos#closerThan`, `Level#mayInteract`), so **our own distance checks
are not made sublevel-aware for us**. See AGENTS.md *Sublevels (Sable)*.

## Verification status

| Area | Automated | Manual | Notes |
|---|---|---|---|
| Create link GUI, menus, payloads | gametests + unit tests | TestProcedure A–L | runs in CI |
| Permission guards (spectator/adventure) | `LinkPermissionGameTests` | O1/O2 | CI |
| Claim/protection vetoes | `LinkProtectionGameTests` | O3/O5/O6 | CI; needs a real claim mod locally |
| Preset sync | `PresetSyncGameTests` | D6/D7 | CI |
| TinyCreate method-table rule | `TinyCreateAuditGameTests` | — | **no-ops in CI** (mod absent) |
| Create Utilities / CPS bridges | none | G1–G3, F1–F3 | reflective; a rename is caught only by the warn-once log |
| Sable sublevels | `SableAuditGameTests` | M1–M4 | **no-ops in CI** (companion absent); asserts the API `SableHelper` reflects on, and that ordinary world distances still measure Euclidean. Executed against Sable 1.2.2 via `scripts/fetch-test-mods.ps1` (INSTANCE and method both resolved, 49/49 green). It cannot build a real sublevel, so the cross-space case itself stays manual |
| Aeronautics receivers | none | see TestProcedure M5 | supported via the generic `LinkBehaviour` path |

## Known gaps

1. **The cross-space half of the Sable rule is untested.** `SableAuditGameTests` (TST-06) asserts
   the reflected API and that the projection is a no-op outside plots — verified against a real
   install (Sable 1.2.2) — but it cannot construct a sublevel. That needs Sable's own construction
   path and a physics tick. So "a player on land can reach a link on a ship" is still proved only by
   TestProcedure M1–M4.
2. **Reflective bridges have no CI signal when they break.** They log once and disable. Only the
   Sable bridge has an audit test, and it no-ops without the companion; Create Utilities and Create:
   Propulsion Simulated have none, which is accepted rather than planned.
3. **The Aeronautics receiver path is reasoned, not re-tested** after the SEC-02 guard change.
   The guards only add event posts with no listeners in a vanilla world, so nothing should change;
   TestProcedure M5 is the check.