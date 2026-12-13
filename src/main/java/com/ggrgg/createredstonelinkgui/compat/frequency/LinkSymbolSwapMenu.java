package com.ggrgg.createredstonelinkgui.compat.frequency;

import java.util.List;
import java.util.function.Supplier;

import com.ggrgg.createredstonelinkgui.common.network.SymbolTarget;

import maze.frequency.world.inventory.SymbolSwapMenu;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * Their symbol menu, with the pick routed somewhere other than the player's hand.
 *
 * <p>This works because their {@code SymbolSwapPacket} dispatches virtually:
 * {@code if (containerMenu instanceof SymbolSwapMenu menu) menu.swapSymbol(index)}. A subclass is
 * therefore called by their own packet, with their own screen in front of the player, and no mixin
 * or packet rewrite is needed.
 *
 * <p><b>The sentinel slot.</b> Their constructor takes the inventory slot to write. We pass
 * {@link FrequencyCompat#SENTINEL_SLOT}, which {@code Inventory#setItem} would reject — safe only
 * because this override replaces {@code swapSymbol} entirely and never calls {@code super}.
 * {@link FrequencyCompat} verifies at startup that this override really is the method that binds,
 * so a signature drift in their next release cannot quietly reach their {@code super} instead.
 */
public class LinkSymbolSwapMenu extends SymbolSwapMenu {

    private final SymbolTarget target;

    public LinkSymbolSwapMenu(MenuType<?> type, int id, Inventory inventory, ItemStack held,
                              Supplier<List<ItemStack>> symbolLoader, SymbolTarget target) {
        super(type, id, inventory, held, FrequencyCompat.SENTINEL_SLOT, symbolLoader);
        this.target = target;
    }

    @Override
    public void swapSymbol(int symbolIndex) {
        List<ItemStack> available = getAvailableSymbols();
        if (symbolIndex < 0 || symbolIndex >= available.size()) {
            return;
        }
        // Count is always one for a frequency; their own code preserves the held stack's count,
        // which is meaningless for a ghost slot.
        target.apply(available.get(symbolIndex).copyWithCount(1));
    }
}
