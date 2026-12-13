package com.ggrgg.createredstonelinkgui.common.network;

import net.minecraft.world.item.ItemStack;

/**
 * One frequency slot that a Frequency Create symbol can be written into, resolved on the server.
 *
 * <p>Why this indirection exists: Frequency Create's own symbol menu can only replace the item in
 * the player's inventory slot ({@code SymbolSwapMenu#swapSymbol} writes
 * {@code player.getInventory().setItem(heldSlot, ...)}). Its screen is reusable, its write target
 * is not, so the compat supplies this instead — the pick is routed to whatever slot the player
 * actually opened the picker for.
 *
 * <p>Implementations run on the server thread (Frequency Create dispatches its packet through
 * {@code context.enqueueWork}), and every {@link #apply} re-checks permission because the player
 * can walk away while the menu is open — their menu's {@code stillValid} always answers true.
 */
public interface SymbolTarget {

    /** The symbol currently in the slot, for the picker's highlight and the tier default. */
    ItemStack current();

    /** @return true if the symbol was written. Never throws; a failure is "no". */
    boolean apply(ItemStack symbol);
}
