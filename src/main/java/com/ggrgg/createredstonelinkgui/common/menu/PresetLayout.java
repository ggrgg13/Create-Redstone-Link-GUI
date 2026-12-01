package com.ggrgg.createredstonelinkgui.common.menu;

/**
 * Geometry shared between the preset panel (rendered on the client) and the menu's ghost slots
 * (defined in {@code common}, which cannot import a client class).
 *
 * <p>This exists because those two used to agree only by convention: {@code AbstractLinkMenu}
 * restated the panel's numbers with a "MUST MATCH" comment and an explanation of how to derive
 * them. That comment was correct about <em>why</em> the duplication had to exist, but a comment
 * does not stop anyone editing one side. Now both read the same constants, so a slot cannot drift
 * away from the box drawn around it.
 *
 * <p>Client-free on purpose — no {@code Screen}, no {@code GuiGraphics}, nothing that would crash
 * a dedicated server.
 */
public final class PresetLayout {

    /** Panel X offset from the screen's {@code leftPos}. */
    public static final int PANEL_OFFSET = 40 - 111; // = -71
    /** First preset slot's X, relative to the panel origin. */
    public static final int SLOT_X = 6;
    /** Preset slot Y offset within a row. */
    public static final int SLOT_Y_OFFSET = 8;
    /** Horizontal distance between the two slots of a row. */
    public static final int SLOT_SPACING_X = 26;
    /** Header height above the first row. */
    public static final int HEADER_H = 36;
    /** Vertical distance between rows. */
    public static final int ROW_H = 31;
    /** Panel width. */
    public static final int PANEL_WIDTH = 111;

    // ==================== Derived ====================

    /** Slot X relative to {@code leftPos} — what the menu needs. */
    public static final int SLOT_X_START = PANEL_OFFSET + SLOT_X; // -65
    /**
     * Slot Y relative to {@code topPos}. The leading 8 is the panel's own top offset, matching the
     * panel drawing code ({@code panelY = topPos + 8}).
     */
    public static final int SLOT_Y_START = 8 + HEADER_H + SLOT_Y_OFFSET; // 52
    /** Vertical distance between rows, as the menu needs it. */
    public static final int SLOT_SPACING_Y = ROW_H; // 31

    private PresetLayout() {
    }
}