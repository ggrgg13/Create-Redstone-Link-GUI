package com.ggrgg.createredstonelinkgui.common.frequency;

import java.util.List;

/**
 * The Frequency Create symbol item names, in the order that mod's own symbol menu used.
 *
 * <p><b>Targets Frequency Create v0.1.5</b> ({@code 29bbc50}) and nothing newer — this list is
 * byte-identical to that tag's {@code FrequencyModItems.SYMBOL_NAMES}. v0.1.6 tiered every symbol
 * ({@code symbol_a} became {@code brass_symbol_a}, with andesite, copper and creative families),
 * so this is a record of the old scheme, not a live mirror of upstream. See
 * {@code docs/COMPAT-VERSIONS.md}.
 *
 * <p>Single source of truth: the symbol picker and both the JEI and EMI plugins read from here.
 * They previously each carried their own copy of this 69-entry list, which is exactly the sort of
 * duplication that goes stale one entry at a time — adding a symbol to Frequency Create meant
 * remembering three files.
 *
 * <p>Client-free by design: {@code compat.jei} and {@code compat.emi} are loaded on the client, but
 * the picker and the plugins must not drag client classes into anything shared, so this holds
 * strings and nothing else.
 */
public final class FrequencySymbols {

    /** Registry namespace the symbols live under. */
    public static final String NAMESPACE = "frequency";

    /** Item name ids without the namespace, in display order. */
    public static final List<String> ALL = List.of(
        "symbol_1", "symbol_2", "symbol_3", "symbol_4", "symbol_5",
        "symbol_6", "symbol_7", "symbol_8", "symbol_9", "symbol_0",
        "symbol_a", "symbol_b", "symbol_c", "symbol_d", "symbol_e",
        "symbol_f", "symbol_g", "symbol_h", "symbol_i", "symbol_j",
        "symbol_k", "symbol_l", "symbol_m", "symbol_n", "symbol_o",
        "symbol_p", "symbol_q", "symbol_r", "symbol_s", "symbol_t",
        "symbol_u", "symbol_v", "symbol_w", "symbol_x", "symbol_y",
        "symbol_z",
        "symbol_a_small", "symbol_b_small", "symbol_c_small", "symbol_d_small", "symbol_e_small",
        "symbol_f_small", "symbol_g_small", "symbol_h_small", "symbol_i_small", "symbol_j_small",
        "symbol_k_small", "symbol_l_small", "symbol_m_small", "symbol_n_small", "symbol_o_small",
        "symbol_p_small", "symbol_q_small", "symbol_r_small", "symbol_s_small", "symbol_t_small",
        "symbol_u_small", "symbol_v_small", "symbol_w_small", "symbol_x_small", "symbol_y_small",
        "symbol_z_small",
        "symbol_up_arrow", "symbol_down_arrow", "symbol_left_arrow", "symbol_right_arrow",
        "symbol_darrow_up", "symbol_darrow_down", "symbol_darrow_left", "symbol_darrow_right",
        "symbol_skull",
        "symbol_creeperhead",
        "symbol_empty"
    );

    /**
     * Everything except {@code symbol_empty}, which the creative tab already exposes — the JEI and
     * EMI ingredient lists use this so the blank symbol is not listed twice.
     */
    public static final List<String> SELECTABLE =
        ALL.stream().filter(name -> !name.equals("symbol_empty")).toList();

    private FrequencySymbols() {
    }
}