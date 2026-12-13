package com.ggrgg.createredstonelinkgui.compat.frequency;

import net.minecraft.world.item.ItemStack;

/**
 * "Is this item one of Frequency Create's symbol items?"
 *
 * <p>Delegates to {@link FrequencyCompat}, which answers {@code false} when the mod is absent, its
 * version is not one we were built against, or its API moved. Before CMP-01 this scanned registry
 * ids for a {@code symbol_} prefix — a copy of upstream's naming scheme that broke silently when
 * v0.1.6 renamed every item, and which could never see a new tier. The gate now asks the mod's own
 * marker interface, so a rename cannot fool it.
 */
public final class FrequencyItemHelper {

    private FrequencyItemHelper() {
    }

    public static boolean isFrequencySymbol(ItemStack stack) {
        return FrequencyCompat.isSymbol(stack);
    }
}
