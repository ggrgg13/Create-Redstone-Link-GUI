## Changelog

# 1.21.1-1.9.3

### A lot of bugfixes! Back with more experience and better AI tools

- New feature: Setting `moveRange` to 0 in config disables relocating links entirely

- Raise the required NeoForge version to 21.1.219 (Create 6.0.10-280 requires it)
- Claim and protection mods should now apply: opening the link GUI, setting frequencies, toggling a mode and relocating a link all ask the same break/place events those mods cancel, and are refused where they object
- Frequency Create compat: Symbol picker now intercepts Frequency Create's own menu instead of carrying a copy of it, so its tiers, categories and symbol list follow upstream in the GUI, JEI and EMI; it needs Frequency Create 0.2.1 exactly — other versions leave the picker off and log why
- Presets now sync from the server to your client: Copy immediately enables Paste on that row, and presets show up when you reopen the link GUI
- Spectators and adventure-mode players can no longer set frequencies, toggle link modes, move links or write presets
- Fix the S/R toggle showing a mode the server refused (spectators and adventure-mode players)
- Fix creative middle-click cloning a phantom frequency item onto the cursor
- Fix an out-of-range preset slot index overwriting a preset's second frequency
- Moving a gauge-attached block to a different surface is now refused instead of throwing
- The link GUI now closes when you walk away from the block, instead of staying clickable from anywhere
- The preset panel no longer hangs off the left edge of a narrow window at GUI scale 1
- The Vector Thruster frequency screen has a Chinese title instead of a raw translation key
- Rate-limit preset slot updates so a client in a loop can't keep the server busy

# 1.21.1-1.9.2

- Finish Create: Propulsion Simulated compatibility
- Fix frequency symbols for Create: Propulsion Simulated and Tiny Create
- Fix the preset menu area

# 1.21.1-1.9.1

- Compat for Tiny Create (That was way harder than I thought)
- Compat for Create: Propulsion Simulated
- Improve menu behaviors
- Fix broken slots interaction caused by refactoring
- Fix deleting items dropped into slots

# 1.21.1-1.9.0

- Add preset copy & paste function
- Lots of refactoring

# 1.21.1-1.8.3

- Compat for Frequency Create by registering that mod's items in JEI and copying its menu
- Backend reconstruction

# 1.21.1-1.8.2

- Rewrote block preview rendering, now work for Linked Transmitter attached blocks (credit to KazeShukufuku)

# 1.21.1-1.8.1

- Fix critical server bug, rewrote packet struture

# 1.21.1-1.8.0

- Improvement to UI(by 咖喱之恶魔)
- New client side config option for open GUI interaction(shift click slot, click slot, shift click block)
- Reverse placement direction for void blocks from Create Utilities for ease of use

# 1.21.1-1.7.0

- 3D render of link block
- Exception for 3D render of linked Transmitter attached blocks from create: connected. There's no way to render those blocks
- Support for Create Utilities (Unofficial Port)

# 1.21.1-1.6.0

- Add actual texture to GUI, consistent with create mod GUIs(made by 咖喱之恶魔)
- Improve indicator for moving links

# 1.21.1-1.5.0

- Preserve factory gauge connection upon movement
- 中文翻译
- fix badly implemented distance check

# 1.21.1-1.4.1

- Sable compatibility for the relocation feature

# 1.21.1-1.4.0

- Add button to relocate redstone link to new position, with configurable range
- Lower the needlessly high neoforge and create version requirement. Now work for all versions for minecraft 1.21.1

# 1.21.1-1.3.0

- Add indicator for red & blue frequency slots
- Add toggle switch for redstone link receive mode

# 1.21.1-1.2.0

- Now check for all blocks implementing "LinkBehavior", meaning compatibility with all blocks that uses link frequency.
- Now only open menu when clicking on frequency slot

# 1.21.1-1.1.1

- Optimizations
- Remove dead code
- Change network protocol versioning
- Changes to green highlight over frequency slots

# 1.21.1-1.1.0

- Adde EMI compatibility

# 1.21.1-1.0.0

First fully functional release
