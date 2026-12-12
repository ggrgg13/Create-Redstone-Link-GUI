package com.ggrgg.createredstonelinkgui.common.menu;

import com.ggrgg.createredstonelinkgui.common.SableHelper;
import com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Abstract base class for both RedstoneLinkMenu and VoidLinkMenu.
 * Contains all shared layout constants, preset slot logic, frequency slot handling,
 * and player inventory construction.
 * 
 * <p>Subclasses are responsible for calling {@link #addPresetSlots(Inventory)}
 * and {@link #addPlayerInventorySlots(Inventory)} in their constructors
 * <b>after</b> adding frequency slots, to ensure frequency slots are at
 * indices 0 and 1 for correct identity-based slot handling.
 */
public abstract class AbstractLinkMenu extends AbstractContainerMenu {

    // Preset slot IDs (2 + 4 rows × 2 columns = slots 2-9)
    public static final int PRESET_SLOT_START = 2;
    public static final int PRESET_SLOTS_PER_ROW = FrequencyPresetData.SLOTS_PER_PRESET;
    public static final int PRESET_ROWS = FrequencyPresetData.PRESET_COUNT;

    // Preset slot geometry lives in PresetLayout so the panel that draws the slots and the menu
    // that puts ghost slots on them cannot drift apart.
    public static final int PRESET_SLOT_X_START = PresetLayout.SLOT_X_START;
    public static final int PRESET_SLOT_Y_START = PresetLayout.SLOT_Y_START;
    public static final int PRESET_SLOT_SPACING_X = PresetLayout.SLOT_SPACING_X;
    public static final int PRESET_SLOT_SPACING_Y = PresetLayout.SLOT_SPACING_Y;

    protected final BlockPos pos;
    protected final Player player;

    protected AbstractLinkMenu(int containerId, Inventory playerInventory, BlockPos pos, MenuType<?> menuType) {
        super(menuType, containerId);
        this.pos = pos;
        this.player = playerInventory.player;
    }

    // ==================== Subclass hooks ====================

    /**
     * @return the behaviour object (LinkBehaviour or VoidLinkBehaviour), or null
     */
    public abstract Object getBehaviour();

    /**
     * @return true if the given slotId is a frequency slot that this base class
     *         should handle with {@link #handleFrequencySlotClick}
     */
    protected boolean isFrequencySlot(int slotId) {
        return slotId >= 0 && slotId < 2;
    }

    /**
     * @return true if the given slotId is one of the preset ghost slots (2-9)
     */
    protected boolean isPresetSlot(int slotId) {
        return slotId >= PRESET_SLOT_START
            && slotId < PRESET_SLOT_START + PRESET_ROWS * PRESET_SLOTS_PER_ROW;
    }

    /**
     * @return true for any display-only ghost slot owned by this menu (frequency and preset).
     *         Player inventory slots are not ghosts and must keep vanilla click behaviour.
     */
    protected boolean isGhostSlot(int slotId) {
        return isFrequencySlot(slotId) || isPresetSlot(slotId);
    }

    // ==================== Preset slots ====================

    /**
     * Adds 8 ghost recipe slots (PRESET_ROWS × PRESET_SLOTS_PER_ROW) for the
     * frequency preset panel. Call this from the subclass constructor
     * <b>after</b> adding frequency slots so that preset slots start at index 2.
     */
    protected void addPresetSlots(Inventory playerInventory) {
        FrequencyPresetData presetData = FrequencyPresetData.get(playerInventory.player);
        for (int row = 0; row < PRESET_ROWS; row++) {
            for (int col = 0; col < PRESET_SLOTS_PER_ROW; col++) {
                final int r = row;
                final int c = col;
                int slotId = PRESET_SLOT_START + row * PRESET_SLOTS_PER_ROW + col;
                int x = PRESET_SLOT_X_START + col * PRESET_SLOT_SPACING_X;
                int y = PRESET_SLOT_Y_START + row * PRESET_SLOT_SPACING_Y;
                this.addSlot(new GhostRecipeSlot(slotId, x, y,
                    () -> presetData.getStack(r, c),
                    (id, stack) -> {
                        if (playerInventory.player.level().isClientSide()) {
                            presetData.setStack(r, c, stack);
                            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                                new PresetSlotUpdatePayload(r, c, stack));
                        }
                    }
                ));
            }
        }
    }

    /**
     * Adds the player's main inventory (rows 1-3) and hotbar (row 4).
     * Call this after frequency and preset slots have been added.
     */
    protected void addPlayerInventorySlots(Inventory playerInventory) {
        // Player Main Inventory Layout (Rows 1-3)
        for (int row = 0; row < 3; ++row) {
            for (int col = 0; col < 9; ++col) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 48 + col * 18, 112 + row * 18));
            }
        }
        // Player Hotbar Layout (Row 4)
        for (int col = 0; col < 9; ++col) {
            this.addSlot(new Slot(playerInventory, col, 48 + col * 18, 170));
        }
    }

    // ==================== Click handling ====================

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        // Creative middle-click (CLONE) must never act on a ghost slot. Vanilla copies the
        // slot's contents onto the cursor without consulting mayPickup(), so letting it through
        // hands the player a phantom copy of a frequency item they may not even own.
        // Player inventory slots (10+) deliberately keep vanilla behaviour.
        if (clickType == ClickType.CLONE && isGhostSlot(slotId)) {
            return;
        }

        // Frequency slots (0, 1) — only handle normal pickups and throw
        // Let QUICK_MOVE (shift-click), SWAP (hotbar keys), DOUBLE_CLICK, CLONE
        // fall through to super.clicked() which will safely ignore them
        // because GhostRecipeSlot.mayPlace() and mayPickup() both return false.
        if (isFrequencySlot(slotId) && (clickType == ClickType.PICKUP || clickType == ClickType.THROW)) {
            handleFrequencySlotClick(slotId, button, clickType, player);
            return;
        }
        // Preset slots (2-9) — same restriction
        if (clickType == ClickType.PICKUP || clickType == ClickType.THROW) {
            if (handlePresetSlotClick(slotId, button, clickType, player)) return;
        }
        super.clicked(slotId, button, clickType, player);
    }

    /**
     * Process a click on a ghost frequency slot: set or clear the slot display.
     * Shared logic for all link menus. Returns the ItemStack that was placed
     * (or EMPTY if cleared/no-op) for the subclass to send in its payload.
     *
     * <p>JEI-standard behavior:
     * <ul>
     *   <li>Q (throw) → clears the slot</li>
     *   <li>Left/Right click with a grabbed item → places one copy</li>
     *   <li>Left/Right click with empty hand → clears the slot</li>
     * </ul>
     */
    protected ItemStack processSlotUpdate(int slotId, int button, ClickType clickType) {
        var slot = this.getSlot(slotId);
        // Q — always clear
        if (clickType == ClickType.THROW) {
            slot.set(ItemStack.EMPTY);
            return ItemStack.EMPTY;
        }
        ItemStack carried = getCarried();
        if (!carried.isEmpty()) {
            // Left or right click with a grabbed item — place one copy
            ItemStack target = carried.copy();
            target.setCount(1);
            slot.set(target);
            return target;
        }
        // Left or right click with empty hand — clear the slot
        slot.set(ItemStack.EMPTY);
        return ItemStack.EMPTY;
    }

    /**
     * Handle clicks on frequency slots (0, 1).
     * The item stays on the cursor (ghost slot behavior), allowing the same item
     * to be placed into multiple slots. Right-click or Q clears the slot.
     */
    protected void handleFrequencySlotClick(int slotId, int button, ClickType clickType, Player player) {
        ItemStack targetStack = processSlotUpdate(slotId, button, clickType);
        if (player.level().isClientSide()) {
            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                new com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkFrequencyPayload(this.pos, targetStack, slotId)
            );
        }
    }

    /**
     * Handle clicks on preset slots (2-9).
     * All writes go through GhostRecipeSlot.set() which calls the updateCallback,
     * so there is no need for a separate direct presetData.setStack() call.
     * The item stays on the cursor (ghost slot behavior).
     *
     * <p>JEI-standard behavior:
     * <ul>
     *   <li>Q (throw) → clears the slot</li>
     *   <li>Left/Right click with a grabbed item → places one copy</li>
     *   <li>Left/Right click with empty hand → clears the slot</li>
     * </ul>
     */
    protected boolean handlePresetSlotClick(int slotId, int button, ClickType clickType, Player player) {
        if (isPresetSlot(slotId)) {
            var slot = this.getSlot(slotId);

            // Q — always clear
            if (clickType == ClickType.THROW) {
                slot.set(ItemStack.EMPTY);
                return true;
            }

            // Left or right click with a grabbed item — place one copy
            ItemStack carried = getCarried();
            if (!carried.isEmpty()) {
                ItemStack placed = carried.copy();
                placed.setCount(1);
                slot.set(placed);
            } else {
                // Left or right click with empty hand — clear the slot
                slot.set(ItemStack.EMPTY);
            }
            return true;
        }
        return false;
    }

    // ==================== Common overrides ====================

    @Override
    public boolean stillValid(Player player) {
        // Vanilla's rule for a block-anchored container: within ~8 blocks of the block's centre.
        // This used to accept every player regardless of distance, which let them walk to the
        // far side of the world and keep clicking ghost slots. Every click still went through a
        // payload handler that
        // checked reach, so nothing unsafe happened, but the GUI should close like any other.
        //
        // Void links are anchored to a block position too (the claimed void link), so the same
        // rule applies; there is no "no position" case to special-case.
        //
        // Centre reference point and inclusive comparison, exactly as before; only the measurement
        // changes. A menu whose block is on a ship would otherwise be ~20.5M blocks away in plot
        // coordinates and close on the first tick.
        return SableHelper.distanceSquared(player.level(), player.position(), Vec3.atCenterOf(pos)) <= 64.0;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    /**
     * Get the preset data for this player (used by the GUI panel).
     */
    public FrequencyPresetData getPresetData() {
        return FrequencyPresetData.get(this.player);
    }

    public BlockPos getPos() {
        return this.pos;
    }

    /**
     * @return cell index for TinyRedstoneLink cells, or -1 for regular links.
     * Overridden by {@link TinyRedstoneLinkMenu} to return the actual cell index.
     */
    public int getCellIndex() {
        return -1;
    }

    /**
     * @return the side key for vector thruster slot targeting, or "" for regular links.
     * Overridden by {@link VectorThrusterLinkMenu} to return the actual side key.
     */
    public String getSideKey() {
        return "";
    }
}
