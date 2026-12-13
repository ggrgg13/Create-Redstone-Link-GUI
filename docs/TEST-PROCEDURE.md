# Redstone Link GUI — Test Procedure

## Roadmap coverage

Which roadmap item each section verifies. Sections marked *(automated)* are already asserted by
`./gradlew test` or `./gradlew runGameTestServer`; the row is kept because it is the specification
those tests implement, and is only needed by hand to re-confirm behaviour after a bigger change.

| Roadmap item | Sections |
|---|---|
| SEC-01 permission gates | O1–O4 *(O1/O2 automated)* |
| SEC-02 protection contract | O3, O5, O6 (manual — need a real claim/protection mod), I5 |
| BUG-01 preset sync | D6, D7 |
| BUG-02 gauge surface guard | H4 |
| BUG-03 symbol picker close | E7 |
| BUG-04 relocate click race | H1, H2 |
| REL-02 JEI in dev | J1, J2 |
| REL-04 texture variant | A3 — the Move button must be absent on the TinyCreate screen, not painted over |
| REL-05 panel clamp | A5 — narrow window at GUI scale 1 |
| REL-05 stillValid | A6 — walk away and the GUI closes |
| Screen hit-testing (TST-04 carry-over) | A1, E1, F1 *(automated — `LinkScreenGeometryTest`)* |
| REF-01/02/03 frequency writes | B1–B3, B10 *(automated)* |
| POL-01 observability | N1 — watch the log for one WARN, not silence |
| REF-04 symbol list | E1–E6 |
| REF-05 toggle widget | F1–F3 |
| REF-07 preset layout | C1–C8, D1–D7 *(automated)* |
| REL-02 JEI in dev | J1, J2 |
| Slot isolation regressions | L1–L5 *(automated)* |
| Sable sublevels (TST-06) | M1–M4 (manual — needs Sable + sable-companion installed); API and Euclidean no-op automated in `SableAuditGameTests` |
| Invariants no tier can automate (TST-07) | P1, P2, M5 — the full rule-to-check table is at the head of section P |

Automated coverage lives in `src/test/java/.../gametest` and `.../unit`; see `AGENTS.md` *Tests*.

---
> **Scope note.** Sections **B, C, D, L** (slot state machine, preset storage) and most of the
> payload paths are now covered headless by `./gradlew test` and `./gradlew runGameTestServer` —
> see `docs/ROADMAP.md` TST-01/TST-02. The rows below are kept because they are the specification
> those tests assert, and because the remaining sections (**A, E, F, G, I, J** — anything visual
> or input-path) still need a real client until TST-04 exists.

## Prerequisites

**Test environment (recorded 2026-12-13).** Manual runs use a dedicated server at
`C:\minecraft-servers\link-test` that matches the Prism client instance
`C:\minecraft\instances\link test`:

| Component | Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge (client **and** server) | **21.1.268** |
| Sable | 2.0.6 (matches the client) |
| Frequency Create | 0.2.1 |

NeoForge **21.1.268** is newer than the `21.1.219` pinned in `gradle.properties`. That pin is the
mod's advertised floor and the version the automated gametests run on; the client moved up with the
newest modlist (Sable 2.0.6 requires `[21.1.228,)`), so the server was installed at the same version
to keep the two identical. Consequence worth remembering: the **manual** pass exercises Sable 2.0.6,
while `SableAuditGameTests` can only use 1.2.2 — see `COMPAT-VERSIONS.md`.

1. Start a **Creative** world (or Survival with cheats enabled). The reference server is flat and
   creative with `spawn-protection=0`, which the permission rows below rely on.
2. Have **Create** installed.
3. Have **Create Utilities** installed (for Void Link tests).
4. Give yourself the following items. Frequency Create 0.2.1 tiers its symbols, so the old
   `frequency:symbol_1` ids are only registry aliases — use the tiered ids:
   - `redstone_link` blocks (Create)
   - `void_link` blocks (Create Utilities)
   - symbol items, e.g. `/give @p frequency:brass_symbol_1`, `frequency:andesite_symbol_a`,
     `frequency:copper_symbol_math_add`, `frequency:creative_symbol_skull`
   - A few miscellaneous items (dirt, stone, etc.) for filling inventory slots.
   - A tool to break/place blocks.

---

## A — Basic GUI Opening

| # | Action | Expected Result |
|---|--------|-----------------|
| A1 | Place a Redstone Link. Right-click it with an **empty hand**. | GUI opens showing two frequency slots (First/Last), preset panel on the left, Move/Back buttons, and player inventory. |
| A2 | Right-click a Redstone Link holding a **non-empty hand** (e.g., a dirt block). | GUI does **not** open — vanilla interaction occurs instead. |
| A3 | Right-click a **Void Link** with an empty hand. | GUI opens with the Void Link overlay texture (different from Redstone Link). |
| A4 | Right-click a **non-link block** (e.g., dirt, stone). | Nothing special — normal interaction. |
| A5 | Set GUI scale to **1**, shrink the window to about 320px wide, and open a link GUI. | The preset panel is still fully on screen (it overlaps the main GUI if it must). It must not hang off the left edge where it cannot be reached. |
| A6 | Open a link GUI, then walk more than about 8 blocks away. | The GUI closes, like any vanilla container. |

---

## B — Frequency Slots (0 = First, 1 = Last)

| # | Action | Expected Result |
|---|--------|-----------------|
| B1 | Open Redstone Link GUI. Left-click a frequency item from your cursor onto slot 0 (First). | Item appears in slot 0. Cursor is now **empty**. The link's frequency updates. |
| B2 | Left-click a different frequency item onto slot 1 (Last). | Item appears in slot 1. Cursor empty. Link updates. |
| B3 | Right-click on slot 0. | Slot 0 clears. Cursor empty. Link updates. |
| B4 | Press **Q** (throw) while hovering over slot 0. | Slot 0 clears. Cursor empty. Link updates. |
| B5 | **Shift-click** a frequency slot. | Nothing happens — QUICK_MOVE is safely ignored. |
| B6 | Press a **hotbar number key** while hovering over a frequency slot. | Nothing happens — SWAP is ignored. |
| B7 | **Double-click** a frequency slot. | Nothing happens — DOUBLE_CLICK is ignored. |
| B8 | **Creative middle-click** on a frequency slot. | Nothing happens — the clone is rejected for ghost slots. |
| B9 | Left-click slot 0 with an item, then immediately left-click slot 1. | Only slot 0 gets the item. Slot 1 does **not** receive the same item. |
| B10 | Set frequencies, close GUI, verify the link transmits/receives on that frequency. | Link behaves correctly at the set frequency. |

---

## C — Preset Slots (2-9, 4 rows × 2 columns)

| # | Action | Expected Result |
|---|--------|-----------------|
| C1 | Left-click an item onto a preset slot (e.g., row 0 col 0). | Item appears in that preset slot. Persisted via attachment. |
| C2 | Right-click on a filled preset slot. | Slot clears. |
| C3 | Press **Q** on a filled preset slot. | Slot clears. |
| C4 | Left-click an item onto preset row 0 col 0, then left-click preset row 1 col 0. | Only row 0 col 0 gets the item. Row 1 col 0 does **not** receive the same item. |
| C5 | Close and reopen the GUI. | Previously set preset slots still show their items (persisted). |
| C6 | **Shift-click** a preset slot. | Nothing happens. |
| C7 | **Hotbar swap** on a preset slot. | Nothing happens. |
| C8 | **Double-click** on a preset slot. | Nothing happens. |

---

## D — Copy / Paste Buttons

| # | Action | Expected Result |
|---|--------|-----------------|
| D1 | Set both frequency slots. Click the **Copy** button next to a preset row. | The link's current frequencies are saved into that preset row. |
| D2 | Change the link frequencies to something else. Click the **Paste** button next to the row from D1. | The link frequencies revert to the saved preset. |
| D3 | Try to **Paste** from an empty preset row. | Paste button is **disabled** (not clickable). |
| D4 | Try to **Copy** when both frequency slots are empty. | Copy button is **disabled**. |
| D5 | Copy frequencies from a Redstone Link to a preset. Paste them into a **Void Link**. | Frequencies apply to the Void Link (cross-type paste). |
| D6 | Copy to a preset row, then **without closing the GUI** click Paste on that row. | Paste is already clickable and applies the row — the server now pushes presets to the client on every change (BUG-01). |
| D7 | Copy to a row, close the GUI, relog, reopen a link. | The preset row still shows the saved frequencies. |

---

## E — Frequency Symbol Picker

| # | Action | Expected Result |
|---|--------|-----------------|
| E1 | Place a frequency symbol item in slot 0. **Middle-click** on slot 0. | Symbol picker screen opens. |
| E2 | Select a different symbol from the picker. | Slot 0 updates to the new symbol. |
| E3 | Middle-click on a **non-symbol** item in a slot. | Nothing happens — picker does not open. |
| E4 | Middle-click on a **preset slot** that contains a frequency symbol. | Symbol picker opens for that preset slot. |
| E5 | In the symbol picker for a preset slot, select a symbol. | Preset data updates and syncs to server. |
| E6 | Middle-click on an **empty** preset slot. | Click is consumed (slot interaction), but picker does not open. |
| E7 | Watch the log/network while picking a symbol from the picker. | The picker closes **immediately** and exactly **one** open-menu request is sent — not two, and no lingering screen. |
| E8 | With Frequency Create **0.2.1**, middle-click a frequency slot that holds a symbol. | Frequency Create's own picker opens — its layout, its four categories (Digits, Letters, Special, Math). Picking a symbol sets the link's frequency and reopens the link GUI; **Escape also reopens it**, unchanged. |
| E9 | Repeat E8 for each tier: brass, andesite, copper, creative. The tier shown is the one held in your main hand, else the slot's current symbol, else brass. | Each opens that tier's picker, and the picked item is that tier's item — tiers are different frequencies, so the item must match the picker. Hold an andesite symbol and the picker should show andesite even for an empty slot. |
| E10 | Install Frequency Create **0.1.5** (or any version the mod does not list as supported) and middle-click a slot. | Nothing opens. The log has **one** WARN naming our supported version and the installed one. **No crash, no disconnect, no half-open screen.** |
| E11 | Same as E10, but watch a dedicated server's log while a client with the unsupported version joins and clicks. | The server refuses the request the same way; the client is not left staring at a dead screen. |

---

## F — Redstone Link Toggle (S/R Modes)

| # | Action | Expected Result |
|---|--------|-----------------|
| F1 | Open a Redstone Link GUI. | Toggle button is visible near the frequency slots. |
| F2 | Click the toggle button. | Link switches between Sender and Receiver mode. GUI updates. |
| F3 | Open a **Void Link** GUI. | No toggle button is shown (only a skull/claim button). |

---

## G — Void Link Ownership / Claim

| # | Action | Expected Result |
|---|--------|-----------------|
| G1 | Open a Void Link GUI. | Skull button is visible. Shows a skeleton skull if unowned. |
| G2 | Click the skull button to claim ownership. | Skull changes to your player head. Packet sent to server. |
| G3 | (Multiplayer) Another player opens the GUI of a link you own. | They see your player head. They can click to forfeit your ownership. |

---

## H — Relocate (Move Button)

| # | Action | Expected Result |
|---|--------|-----------------|
| H1 | Open any link GUI. Click the **Move** button. | GUI closes. A colored highlight appears on the source block's face. The "click to relocate" message appears. |
| H2 | Look at a valid target position. Right-click. | The link block moves to the new position. Highlight disappears. |
| H3 | Press **Sneak** while in move mode, then right-click. | Move is cancelled — link stays in place. |
| H4 | Move a link that has gauge panels connected. | Gauge constraints are enforced (same surface, within 24 blocks). |
| H5 | Try to move beyond the configured range (`MOVE_RANGE`). | Red highlight appears. Failure message shown. |

---

## I — Config Settings

| # | Action | Expected Result |
|---|--------|-----------------|
| I1 | Set `CLICK_MODE = BLOCK` in client config. | Right-clicking the block (**anywhere**) opens the GUI. |
| I2 | Set `CLICK_MODE = SLOT`. | Right-clicking only on the frequency **slot hitbox** opens the GUI. |
| I3 | Set `CLICK_MODE = SHIFT_BLOCK`. | Sneak + right-click anywhere on the block opens the GUI. |
| I4 | Set `MOVE_RANGE` to a new value in common config. | The relocate range respects the new limit (default: 24, max: 256). |
| I5 | Set `MOVE_RANGE` to `0` in common config, restart, then open a link GUI and click **Move**. | Nothing happens — move mode does not start, and no highlight appears. Requires a restart since it gates the client entry point too. |

---

## J — JEI / EMI Compatibility

| # | Action | Expected Result |
|---|--------|-----------------|
| J1 | Open the GUI. Drag an item from JEI/EMI onto a frequency slot. | Item is placed in the slot (ghost-drag integration). |
| J2 | Drag an item from JEI/EMI onto a preset slot. | Item is placed in the preset slot. |

---

## K — Client / Server Separation

| # | Action | Expected Result |
|---|--------|-----------------|
| K1 | Open the GUI on a **dedicated server** (as a client). | GUI opens correctly. All frequency/preset changes sync via packets. |
| K2 | Open the GUI in **singleplayer**. | Works identically (packet logic runs locally). |

---

## L — Regression: Slot Isolation (Critical — Bug Fix Validation)

| # | Action | Expected Result |
|---|--------|-----------------|
| L1 | Place an item in frequency slot 0. Then place a **different** item in preset row 0 col 0. | Each slot shows only its own item. No cross-contamination. |
| L2 | Click frequency slot 0 with an item. Cursor should be empty immediately. Then click preset row 0 col 0. | Preset slot does **not** receive the same item. |
| L3 | Repeat L2 in reverse order (preset first, then frequency). | Same — no cross-contamination. |
| L4 | Set four different preset rows with different items. Verify each row shows its correct pair. | Each preset row is independent. |
| L5 | Set frequency slots, copy to preset row, change frequencies, paste back. | Frequencies correctly save and restore. |

---

## M — SableCompanion (Sublevel Compatibility)

| # | Action | Expected Result |
|---|--------|-----------------|
| M1 | Install SableCompanion. Relocate a link across sublevel boundaries. | Distance calculation accounts for sublevel offset. |
| M2 | Uninstall SableCompanion. Relocate a link normally. | Falls back to standard Euclidean distance. No crash. |
| M3 | With **Sable + sable-companion** installed, put a link on a moving ship and stand **on land** within arm's reach of it. Right-click. | The GUI opens. This is the cross-space case: the ship's block is at a plot ~20M blocks out, so a vanilla distance check refuses it. |
| M4 | Park **two ships side by side**, put a link on one, stand on the other, and right-click the link. | The GUI opens too — two adjacent sublevels are two different plot spaces, not one shared space. |
| M5 | With **Create: Aeronautics** installed, open and use the GUI on one of its linked receivers (`AbstractLinkedReceiverBlockEntity`). | The GUI opens and frequencies persist. These receivers register a plain Create `LinkBehaviour`, so they are supported by the generic path, not by dedicated compat — this row guards the SEC-02 guard change from having broken it. |

---

## N — Create Utilities Absence

| # | Action | Expected Result |
|---|--------|-----------------|
| N1 | Run the mod **without** Create Utilities installed. | Redstone Link features work normally. Void Link features are absent. No crash or error. |

---

## O — Permissions (SEC-01)

The spectator and adventure-mode rows are covered automatically by
`LinkPermissionGameTests`; what remains manual is anything that needs a real protected region.

| # | Action | Expected Result |
|---|--------|-----------------|
| O1 | Set yourself to **Spectator**, then try to open a link GUI and set a frequency. | Nothing happens — no GUI, no frequency change. |
| O2 | Set yourself to **Adventure** mode (`/gamemode adventure`) and try to set a frequency or move a link. | Nothing happens. |
| O3 | On a server with **spawn protection** (`spawn-protection=16`), as a non-op, try to move a link inside spawn. | The move is rejected. This is the `Level#mayInteract` path, which a gametest cannot simulate. |
| O4 | As a normal survival/creative player outside protected regions. | Everything works exactly as before — the guard must not break normal use. |
| O5 | With a **claim/protection mod** installed (e.g. FTB Chunks or any mod that cancels `BlockEvent.BreakEvent`), stand in a claim you do not own and try to open a link GUI. | The GUI does **not** open, and the block stays untouched. The mod posts `BlockEvent.BreakEvent` as its permission probe, so a protection mod's veto is honoured. |
| O6 | Same setup, but stand in your **own** claim. | Everything works normally — the probe must not block a permitted player. |
---

## P — Invariants no tier can automate (TST-07)

Each row verifies a rule in `AGENTS.md` that cannot be asserted from a dedicated-server
gametest or a unit test. Keep them in sync with the *Hard invariants* list.

**Where each rule is checked.** `AGENTS.md` states this per invariant; this table is the whole
picture in one place, so nobody re-walks a row that is already asserted — or assumes a row exists
that does not. "None" is a deliberate answer, not an omission: repeating an automated assertion by
hand proves nothing.

| Rule (`AGENTS.md`) | Automated | Manual |
|---|---|---|
| 1 · TinyCreate method table | `TinyCreateAuditGameTests` — **no-ops in CI** (mod not installed) | none — the audit asserts that method access *throws*, so a manual repeat adds nothing |
| 2 · `mod_version` is the protocol version | none, and not automatable headlessly | **P1** |
| 3 · Server authority, no silent optimistic write | `LinkPermissionGameTests`, `LinkProtectionGameTests`, `LinkPayloadGameTests` | **P2** (client-side flip), O5/O6 (claim mod) |
| 4 · Preset data in a player attachment | `FrequencyPresetDataTest`, `PresetSyncGameTests` | none |
| 5 · `enqueueWork` and `PayloadGuards` in every handler | `PayloadHandlerConventionTest` (scans `common/network` source) | none |
| Sable sublevels | `SableAuditGameTests` — **no-ops in CI**; asserts the reflected API and that ordinary world distances are unchanged, not the cross-space case | **M1–M4** |
| Aeronautics receivers | none | **M5** |

A row marked *no-ops in CI* is only exercised when the optional mod is in `run/mods`; a red
result there means the rule it guards has died, not that the optional mod is broken.

| # | Action | Expected Result |
|---|---|---|
| P1 | Run a server on one build and connect a client on **a different version** of this mod. | The connection is **refused** by the NeoForge handshake. `mod_version` is the payload protocol version; a mismatch must fail hard, not half-work. |
| P2 | Join a world, open a link, set yourself to **Spectator**, and click the S/R toggle (or have it pressed just before the mode change). | The client must **not** keep showing the flipped mode. The server refuses the edit and pushes the real state back, so the knob returns to the authoritative position. |