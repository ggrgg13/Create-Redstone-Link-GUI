package com.ggrgg.createredstonelinkgui.compat.frequency;

import java.lang.reflect.Method;
import java.util.List;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;
import com.ggrgg.createredstonelinkgui.common.network.SymbolTarget;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/**
 * The version gate, and the only place this mod may decide to touch Frequency Create's classes.
 *
 * <p><b>The contract: the worst case is a picker that does not open.</b> A minor version mismatch
 * must not be able to crash the game, and the natural failure modes all do:
 *
 * <ul>
 *   <li>a moved class throws {@link NoClassDefFoundError};</li>
 *   <li>a changed signature throws {@link NoSuchMethodError};</li>
 *   <li>both are {@link LinkageError}, which is an {@code Error} — {@code catch (Exception)} does
 *       not see them at all.</li>
 * </ul>
 *
 * <p>So nothing of theirs is touched until this class says so. The gate runs in this order:
 *
 * <ol>
 *   <li><b>Presence</b> — {@link ModList} only, no class references.</li>
 *   <li><b>Version</b> — only versions this build was compiled and tested against, listed in
 *       {@link #SUPPORTED_VERSIONS}. Deliberately exact: a newer build may change the extra-data
 *       shape the client menu constructor decodes, which no reflection can verify, and a client
 *       desync is worse than a disabled convenience.</li>
 *   <li><b>Shape</b> — the classes and members we compile against, probed <em>by name</em>, so a
 *       fork that kept the version number is caught before anything loads.</li>
 *   <li><b>Binding</b> — our {@code swapSymbol} override must actually be the one that runs. If a
 *       signature drifted, the override would silently not bind and their {@code super} would run
 *       with our sentinel slot index, which is an {@code IndexOutOfBoundsException} on the server
 *       thread — the one crash this design could otherwise still produce.</li>
 * </ol>
 *
 * <p>Everything that can throw is wrapped in {@code catch (Throwable)} and disables the feature for
 * the session with a single WARN. Callers get {@code false} / empty and a click that does nothing.
 */
public final class FrequencyCompat {

    public static final String MODID = "frequency";

    /**
     * Versions this compat was built and tested against. Keep in sync with
     * {@code docs/COMPAT-VERSIONS.md} — widening this without a tested diff is guessing at a wire
     * format.
     */
    private static final List<String> SUPPORTED_VERSIONS = List.of("0.2.1");

    private static final String MENU_CLASS = "maze.frequency.world.inventory.SymbolSwapMenu";
    private static final String ITEMS_CLASS = "maze.frequency.init.FrequencyModItems";
    private static final String MENUS_CLASS = "maze.frequency.init.FrequencyModMenus";
    private static final String SYMBOL_ITEM_INTERFACE = "maze.frequency.item.ISymbolItem";

    private static final String[] MENU_TYPE_FIELDS = {
        "BRASS_SYMBOL_SWAP", "ANDESITE_SYMBOL_SWAP", "COPPER_SYMBOL_SWAP", "CREATIVE_SYMBOL_SWAP"
    };

    private static final String[] SYMBOL_GETTERS = {
        "getAllBrassSymbolStacks", "getAllAndesiteSymbolStacks",
        "getAllCopperSymbolStacks", "getAllCreativeSymbolStacks"
    };

    /** Sentinel for their {@code heldSlot}: our override never lets it reach {@code Inventory}. */
    static final int SENTINEL_SLOT = -1;

    private static volatile boolean checked;
    private static volatile boolean available;
    private static volatile String state = "unchecked";

    private FrequencyCompat() {
    }

    /**
     * @return true if {@code version} is one this build was tested against. A build suffix such as
     *         {@code 0.2.1+mc1.21.1} is accepted; a different patch or minor is not.
     */
    public static boolean isSupportedVersion(String version) {
        if (version == null) {
            return false;
        }
        String trimmed = version.trim();
        for (String supported : SUPPORTED_VERSIONS) {
            if (trimmed.equals(supported)
                || trimmed.startsWith(supported + "+")
                || trimmed.startsWith(supported + "-")) {
                return true;
            }
        }
        return false;
    }

    /** Human-readable gate state, for the audit gametest and log lines. */
    public static String describeState() {
        check();
        return state;
    }

    public static boolean isAvailable() {
        check();
        return available;
    }

    private static synchronized void check() {
        if (checked) {
            return;
        }
        try {
            if (ModList.get() == null || !ModList.get().isLoaded(MODID)) {
                state = "absent";
                return;
            }
            String version = installedVersion();
            if (!isSupportedVersion(version)) {
                state = "unsupported version '" + version + "'";
                warnDisabled(state + " - this build supports " + SUPPORTED_VERSIONS);
                return;
            }
            String missing = probe();
            if (missing != null) {
                state = "shape mismatch: " + missing;
                warnDisabled(state + " (installed " + version + ")");
                return;
            }
            String unbound = overrideBinding();
            if (unbound != null) {
                state = "override does not bind: " + unbound;
                warnDisabled(state + " (installed " + version + ")");
                return;
            }
            available = true;
            state = "active (" + version + ")";
        } catch (Throwable t) {
            // Throwable on purpose: LinkageError is what an API drift actually throws.
            state = "error: " + t.getClass().getSimpleName() + ": " + t.getMessage();
            warnDisabled(state);
        } finally {
            checked = true;
        }
    }

    private static String installedVersion() {
        try {
            return ModList.get().getModContainerById(MODID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("");
        } catch (Throwable t) {
            return "";
        }
    }

    /**
     * Verifies every class and member the compat compiles against, without initialising anything.
     *
     * @return null when the shape matches, otherwise the first missing member.
     */
    private static String probe() {
        ClassLoader loader = FrequencyCompat.class.getClassLoader();
        try {
            Class<?> menu = Class.forName(MENU_CLASS, false, loader);
            menu.getConstructor(net.minecraft.world.inventory.MenuType.class, int.class,
                net.minecraft.world.entity.player.Inventory.class, ItemStack.class, int.class,
                java.util.function.Supplier.class);
            menu.getMethod("swapSymbol", int.class);
            menu.getMethod("getAvailableSymbols");

            Class.forName(SYMBOL_ITEM_INTERFACE, false, loader);

            Class<?> items = Class.forName(ITEMS_CLASS, false, loader);
            for (String getter : SYMBOL_GETTERS) {
                Method method = items.getMethod(getter);
                if (!List.class.isAssignableFrom(method.getReturnType())) {
                    return ITEMS_CLASS + "#" + getter + " no longer returns a List";
                }
            }

            Class<?> menus = Class.forName(MENUS_CLASS, false, loader);
            for (String field : MENU_TYPE_FIELDS) {
                menus.getField(field);
            }
            return null;
        } catch (NoSuchMethodException | NoSuchFieldException e) {
            return e.getMessage();
        } catch (ClassNotFoundException e) {
            return e.getMessage();
        } catch (LinkageError e) {
            return e.toString();
        }
    }

    private static String overrideBinding() {
        try {
            Method swap = LinkSymbolSwapMenu.class.getMethod("swapSymbol", int.class);
            if (swap.getDeclaringClass() != LinkSymbolSwapMenu.class) {
                return "swapSymbol(int) resolves to " + swap.getDeclaringClass().getName();
            }
            return null;
        } catch (Throwable t) {
            return t.getClass().getSimpleName() + ": " + t.getMessage();
        }
    }

    private static void warnDisabled(String reason) {
        CreateRedstoneLinkGUI.LOGGER.warn(
            "[Frequency] symbol picker disabled - {}. The rest of this mod is unaffected; links keep"
                + " their current frequencies.", reason);
    }

    /** Sticky failure: one WARN, feature off for the session. Used by every gated entry point. */
    static void disable(String where, Throwable t) {
        available = false;
        state = "failed in " + where + ": " + t.getClass().getSimpleName() + ": " + t.getMessage();
        warnDisabled(state);
    }

    // ------------------------------------------------------------------ gated entry points

    /** @return true if {@code stack} is one of their symbol items. Never throws. */
    public static boolean isSymbol(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isAvailable()) {
            return false;
        }
        try {
            return FrequencySymbolsBridge.isSymbol(stack);
        } catch (Throwable t) {
            disable("isSymbol", t);
            return false;
        }
    }

    /** All symbol stacks for {@code tier} (0 brass, 1 andesite, 2 copper, 3 creative). */
    public static List<ItemStack> symbols(int tier) {
        if (!isAvailable()) {
            return List.of();
        }
        try {
            return FrequencySymbolsBridge.symbols(tier);
        } catch (Throwable t) {
            disable("symbols", t);
            return List.of();
        }
    }

    /**
     * Every symbol item across all four tiers, in upstream's own order, minus the blank
     * {@code *_symbol_empty} entries — those are already exposed by the creative tab, and the JEI
     * and EMI lists would otherwise show them twice.
     */
    public static List<ItemStack> selectableSymbols() {
        if (!isAvailable()) {
            return List.of();
        }
        try {
            return FrequencySymbolsBridge.selectableSymbols();
        } catch (Throwable t) {
            disable("selectableSymbols", t);
            return List.of();
        }
    }

    /** Tier of {@code stack}, or -1 when it is not a symbol. */
    public static int tierOf(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !isAvailable()) {
            return -1;
        }
        try {
            return FrequencySymbolsBridge.tierOf(stack);
        } catch (Throwable t) {
            disable("tierOf", t);
            return -1;
        }
    }

    /**
     * Opens their symbol screen on {@code player}, with our menu subclass as the container so their
     * own {@code SymbolSwapPacket} routes the pick into {@code target}.
     *
     * @return false when the gate is closed or the open failed — the caller does nothing else.
     */
    public static boolean openPicker(ServerPlayer player, SymbolTarget target, ItemStack current) {
        if (!isAvailable() || player == null || target == null) {
            return false;
        }
        try {
            return FrequencySymbolsBridge.openPicker(player, target, current, tierFor(player, current));
        } catch (Throwable t) {
            disable("openPicker", t);
            return false;
        }
    }

    /**
     * Builds their menu with our write target, without opening it. Used by the audit gametest,
     * which cannot send the open-screen payload from a fixture connection.
     *
     * @return their menu, or null when the gate is closed or construction failed.
     */
    public static Object createPickerMenu(ServerPlayer player, SymbolTarget target, ItemStack current) {
        if (!isAvailable() || player == null || target == null) {
            return null;
        }
        try {
            int tier = tierFor(player, current);
            ItemStack shown = FrequencySymbolsBridge.shownStack(current, tier);
            if (shown.isEmpty()) {
                return null;
            }
            return FrequencySymbolsBridge.createMenu(0, player, target, shown, tier);
        } catch (Throwable t) {
            disable("createPickerMenu", t);
            return null;
        }
    }

    /**
     * Tier to show first: the slot's own symbol, else the symbol the player is holding (their own
     * interaction is driven by the held item's tier), else brass.
     */
    private static int tierFor(ServerPlayer player, ItemStack current) {
        int tier = tierOf(current);
        if (tier >= 0) {
            return tier;
        }
        ItemStack held = player.getMainHandItem();
        tier = tierOf(held);
        return tier >= 0 ? tier : 0;
    }

    /** Distance/permission gate used by the picker request; kept here so the payload stays thin. */
    public static boolean mayOpenFor(ServerPlayer player, BlockPos pos) {
        return com.ggrgg.createredstonelinkgui.common.network.PayloadGuards.withinReach(player, pos)
            && com.ggrgg.createredstonelinkgui.common.network.PayloadGuards.canModifyBlock(player, pos);
    }
}
