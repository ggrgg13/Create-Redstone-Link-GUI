package com.ggrgg.createredstonelinkgui.common.gui;

/**
 * Hit-testing and layout arithmetic for the link screens, with no Minecraft client types.
 *
 * <p>This exists so the GUI's <em>geometry</em> is testable. The screens themselves cannot be
 * instantiated outside a client, which is why hit-testing bugs - the classic off-by-one where a
 * click landing on the last pixel of a slot does nothing - had no automated coverage at all
 * (ROADMAP TST-04). The maths is the part that breaks, and the maths does not need a window.
 *
 * <p>Client classes are expected to delegate here rather than restate the numbers. Anything added
 * to this class must stay free of {@code net.minecraft.client.*}: it is under {@code common/}, so
 * it loads on a dedicated server, where a client reference is an immediate crash (AUD-05).
 */
public final class LinkScreenGeometry {

    // ==================== Frequency slots ====================

    /** Slot edge length in pixels. */
    public static final int SLOT_SIZE = 16;
    /** Slot 0's X offset from the screen's {@code leftPos}. */
    public static final int SLOT1_OFFSET_X = 101;
    /** Slot 1's X offset from {@code leftPos}. */
    public static final int SLOT2_OFFSET_X = 137;
    /** Both slots' Y offset from {@code contentTop}. */
    public static final int SLOT_OFFSET_Y = 28; // SLOT_UV_Y(188) - UV_OFFSET_Y(160)

    // ==================== S/R toggle ====================

    /** Track width. */
    public static final int TRACK_WIDTH = 18;
    /** Track height. */
    public static final int TRACK_HEIGHT = 4;
    /** Knob edge length; also the height of the clickable area, since the knob is taller. */
    public static final int KNOB_SIZE = 10;
    /** Track X offset within the widget. */
    public static final int TRACK_OFFSET_X = 13;
    /** Clickable Y offset within the widget - the knob overhangs the track, so it starts higher. */
    public static final int HIT_OFFSET_Y = 3;

    private LinkScreenGeometry() {
    }

    /**
     * @return the frequency slot index (0 or 1) under the cursor, or {@code -1} for none.
     */
    public static int frequencySlotAt(double mouseX, double mouseY, int leftPos, int contentTop) {
        if (inside(mouseX, mouseY, leftPos + SLOT1_OFFSET_X, contentTop + SLOT_OFFSET_Y, SLOT_SIZE, SLOT_SIZE)) {
            return 0;
        }
        if (inside(mouseX, mouseY, leftPos + SLOT2_OFFSET_X, contentTop + SLOT_OFFSET_Y, SLOT_SIZE, SLOT_SIZE)) {
            return 1;
        }
        return -1;
    }

    /**
     * @return the S/R toggle's clickable region test. Only the track and knob respond - the "S"
     *         and "R" labels and the empty space beside them must not.
     */
    public static boolean toggleContains(double mouseX, double mouseY, int widgetX, int widgetY) {
        return inside(mouseX, mouseY,
            widgetX + TRACK_OFFSET_X, widgetY + HIT_OFFSET_Y,
            TRACK_WIDTH, KNOB_SIZE);
    }

    /**
     * Clamps the preset panel's X into the window.
     *
     * <p>The panel hangs off the left edge of a 256px-wide GUI, so at GUI scale 1 on a narrow
     * window its preferred X is negative and it would be unreachable. Overlapping the GUI is the
     * acceptable outcome; being off-screen is not.
     */
    public static int clampPanelX(int preferredX, int panelWidth, int screenWidth) {
        int max = Math.max(0, screenWidth - panelWidth);
        return Math.max(0, Math.min(preferredX, max));
    }

    /** Half-open rectangle test, matching vanilla's {@code Rect2i#contains}. */
    private static boolean inside(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseY >= y && mouseX < x + width && mouseY < y + height;
    }
}