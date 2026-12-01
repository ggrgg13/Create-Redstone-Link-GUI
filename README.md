# Overview

This mod is made to address one gripe I've alway had with create mod: Needing to have items on hand to set redstone link frequencies is just too inconvenient. The release of Aeronautics exacerbated this problem with how much redstone link usage it demands, motivating me to make this mod.

---

## Installation

Modrinth: https://modrinth.com/mod/create-redstone-link-gui

Curseforge: https://www.curseforge.com/minecraft/mc-mods/create-redstone-link-gui

## Server operators

Two things behave differently on a server than in singleplayer, both deliberate:

**Relocating links ignores region protection.** Moving a link edits blocks on the server without
performing a normal block place or break, so plugins/mods that veto those events (claim mods,
GriefPrevention, and similar) cannot see or cancel it. Ordinary permission checks are still
applied — spectators and adventure-mode players cannot move anything — but "this chunk is
claimed" is not something the move path can ask about.

If that is not acceptable on your server, set **`moveRange` to `0`** in
`config/createredstonelinkgui-common.toml`. That disables relocating entirely: the Move button
does nothing, and the server refuses move requests even if a client sends one. Everything else —
the frequency GUI, presets, mode toggling — keeps working.

**Presets sync from the server to the client.** Copying to a preset row pushes the new state to
the player's client immediately, so Paste on that row becomes available without reopening the GUI.

---

## Disclaimer:

AI coded with some human review. I do my best to keep the code bug-free and clean, but no guarentees.

## License

This project is licensed under the MIT License. See the [LICENSE](LICENSE) file for details.
