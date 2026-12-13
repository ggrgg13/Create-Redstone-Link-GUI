package com.ggrgg.createredstonelinkgui.compat.frequency;

import java.util.List;
import java.util.function.Supplier;

import com.ggrgg.createredstonelinkgui.common.network.SymbolTarget;

import maze.frequency.init.FrequencyModItems;
import maze.frequency.init.FrequencyModMenus;
import maze.frequency.item.ISymbolItem;
import maze.frequency.world.inventory.SymbolSwapMenu;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/**
 * Every reference to Frequency Create's types lives here, and this class is only ever loaded after
 * {@link FrequencyCompat} has passed its version and shape checks. That is the whole point of the
 * split: a class file that names their types cannot be loaded without them, so it must not be
 * reachable from anything that runs when the gate is closed.
 */
final class FrequencySymbolsBridge {

    /** Registry ids are {@code <tier>_symbol_<rest>}; order matches their four menu types. */
    private static final String[] TIER_PREFIXES = {
        "brass_symbol_", "andesite_symbol_", "copper_symbol_", "creative_symbol_"
    };

    private FrequencySymbolsBridge() {
    }

    static boolean isSymbol(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof ISymbolItem;
    }

    static List<ItemStack> symbols(int tier) {
        return switch (tier) {
            case 1 -> FrequencyModItems.getAllAndesiteSymbolStacks();
            case 2 -> FrequencyModItems.getAllCopperSymbolStacks();
            case 3 -> FrequencyModItems.getAllCreativeSymbolStacks();
            default -> FrequencyModItems.getAllBrassSymbolStacks();
        };
    }

    static List<ItemStack> selectableSymbols() {
        List<ItemStack> all = new java.util.ArrayList<>();
        for (int tier = 0; tier < TIER_PREFIXES.length; tier++) {
            for (ItemStack stack : symbols(tier)) {
                if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("symbol_empty")) {
                    continue;
                }
                all.add(stack);
            }
        }
        return List.copyOf(all);
    }

    static int tierOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return -1;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        for (int tier = 0; tier < TIER_PREFIXES.length; tier++) {
            if (path.startsWith(TIER_PREFIXES[tier])) {
                return tier;
            }
        }
        return -1;
    }

    private static MenuType<?> menuType(int tier) {
        return switch (tier) {
            case 1 -> FrequencyModMenus.ANDESITE_SYMBOL_SWAP.get();
            case 2 -> FrequencyModMenus.COPPER_SYMBOL_SWAP.get();
            case 3 -> FrequencyModMenus.CREATIVE_SYMBOL_SWAP.get();
            default -> FrequencyModMenus.BRASS_SYMBOL_SWAP.get();
        };
    }

    private static Supplier<List<ItemStack>> loader(int tier) {
        return switch (tier) {
            case 1 -> FrequencyModItems::getAllAndesiteSymbolStacks;
            case 2 -> FrequencyModItems::getAllCopperSymbolStacks;
            case 3 -> FrequencyModItems::getAllCreativeSymbolStacks;
            default -> FrequencyModItems::getAllBrassSymbolStacks;
        };
    }

    /**
     * Opens their screen with our menu subclass as the container menu.
     *
     * <p>{@code getType()} still returns <em>their</em> {@code MenuType}, so the client builds
     * <em>their</em> screen — layout, categories and atlases included. The extra data must match
     * exactly what their {@code BaseSymbolItem#use} writes, because their client-side menu
     * constructor decodes it: an {@code ItemStack} then an {@code int}. The int is our sentinel
     * slot; {@link LinkSymbolSwapMenu} never lets it reach the inventory.
     */
    static boolean openPicker(ServerPlayer player, SymbolTarget target, ItemStack current, int tier) {
        ItemStack shown = shownStack(current, tier);
        if (shown.isEmpty()) {
            // No symbols for this tier: nothing to show, and their codec cannot carry an empty
            // stack. Refusing to open is the honest outcome.
            return false;
        }
        return player.openMenu(new SimpleMenuProvider(
                (id, inventory, p) -> createMenu(id, player, target, shown, tier),
                Component.translatable("gui.frequency.symbol_swap.title")),
            buf -> {
                ItemStack.STREAM_CODEC.encode(buf, shown);
                buf.writeInt(FrequencyCompat.SENTINEL_SLOT);
            })
            .isPresent();
    }

    /**
     * Builds the menu without sending anything. Split out so the audit gametest can drive
     * {@code swapSymbol} directly: a gametest fixture player has no negotiated payload set, and
     * NeoForge refuses to send the open-screen payload to such a connection.
     */
    static LinkSymbolSwapMenu createMenu(int containerId, ServerPlayer player, SymbolTarget target,
                                         ItemStack shown, int tier) {
        return new LinkSymbolSwapMenu(menuType(tier), containerId, player.getInventory(),
            shown, loader(tier), target);
    }

    /**
     * The stack their client-side menu constructor will decode. It uses the non-optional
     * {@code ItemStack} codec and throws on an empty stack, so an empty slot needs a stand-in — the
     * value only drives the "currently selected" highlight, since the pick is index-based.
     */
    static ItemStack shownStack(ItemStack current, int tier) {
        if (!current.isEmpty()) {
            return current;
        }
        List<ItemStack> all = loader(tier).get();
        return all.isEmpty() ? ItemStack.EMPTY : all.get(0);
    }
}
