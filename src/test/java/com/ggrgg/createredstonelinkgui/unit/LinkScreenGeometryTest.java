package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.ggrgg.createredstonelinkgui.common.gui.LinkScreenGeometry;

import org.junit.jupiter.api.Test;

/**
 * Covers the link screens' hit-testing and layout arithmetic (ROADMAP TST-04).
 *
 * <p>These are the assertions the scripted client harness would have made about clicks, minus the
 * client: which slot a cursor is over, whether the S/R toggle responds, and where the preset panel
 * sits on a narrow window. The arithmetic is where these bugs live - an off-by-one at a boundary
 * makes the last row of pixels of a slot dead, which is invisible in a screenshot and annoying in
 * play.
 *
 * <p>Boundaries are asserted explicitly in both directions, because the half-open convention
 * ({@code >= start}, {@code < start + size}) is the whole point.
 */
class LinkScreenGeometryTest {

    private static final int LEFT_POS = 40;
    private static final int CONTENT_TOP = 20;

    // ==================== Frequency slots ====================

    @Test
    void theFirstSlotRespondsThroughoutItsArea() {
        int slotX = LEFT_POS + LinkScreenGeometry.SLOT1_OFFSET_X;
        int slotY = CONTENT_TOP + LinkScreenGeometry.SLOT_OFFSET_Y;
        int size = LinkScreenGeometry.SLOT_SIZE;

        assertEquals(0, LinkScreenGeometry.frequencySlotAt(slotX, slotY, LEFT_POS, CONTENT_TOP),
            "top-left corner is inside");
        assertEquals(0, LinkScreenGeometry.frequencySlotAt(slotX + size - 1, slotY + size - 1, LEFT_POS, CONTENT_TOP),
            "bottom-right pixel is still inside - a half-open rect must include size-1");
    }

    @Test
    void justOutsideTheFirstSlotIsNotAHit() {
        int slotX = LEFT_POS + LinkScreenGeometry.SLOT1_OFFSET_X;
        int slotY = CONTENT_TOP + LinkScreenGeometry.SLOT_OFFSET_Y;
        int size = LinkScreenGeometry.SLOT_SIZE;

        assertEquals(-1, LinkScreenGeometry.frequencySlotAt(slotX - 1, slotY, LEFT_POS, CONTENT_TOP),
            "one pixel left of the slot");
        assertEquals(-1, LinkScreenGeometry.frequencySlotAt(slotX + size, slotY, LEFT_POS, CONTENT_TOP),
            "one pixel right of the slot - exactly size pixels away");
        assertEquals(-1, LinkScreenGeometry.frequencySlotAt(slotX, slotY - 1, LEFT_POS, CONTENT_TOP),
            "one pixel above the slot");
        assertEquals(-1, LinkScreenGeometry.frequencySlotAt(slotX, slotY + size, LEFT_POS, CONTENT_TOP),
            "one pixel below the slot");
    }

    @Test
    void theTwoSlotsDoNotOverlapOrShareAPixel() {
        int slot1X = LEFT_POS + LinkScreenGeometry.SLOT1_OFFSET_X;
        int slot2X = LEFT_POS + LinkScreenGeometry.SLOT2_OFFSET_X;
        int y = CONTENT_TOP + LinkScreenGeometry.SLOT_OFFSET_Y;

        assertTrue(slot2X >= slot1X + LinkScreenGeometry.SLOT_SIZE,
            "slot 2 must start at or after the end of slot 1, or clicks would be ambiguous");
        assertEquals(0, LinkScreenGeometry.frequencySlotAt(slot1X + LinkScreenGeometry.SLOT_SIZE - 1, y, LEFT_POS, CONTENT_TOP));
        assertEquals(1, LinkScreenGeometry.frequencySlotAt(slot2X, y, LEFT_POS, CONTENT_TOP));
    }

    @Test
    void theGapBetweenTheSlotsIsNotAHit() {
        int gapX = LEFT_POS + LinkScreenGeometry.SLOT1_OFFSET_X + LinkScreenGeometry.SLOT_SIZE;
        int y = CONTENT_TOP + LinkScreenGeometry.SLOT_OFFSET_Y;

        assertEquals(-1, LinkScreenGeometry.frequencySlotAt(gapX, y, LEFT_POS, CONTENT_TOP),
            "the space between the two slots belongs to neither");
    }

    // ==================== S/R toggle ====================

    @Test
    void theToggleRespondsOnItsTrackAndKnob() {
        int widgetX = 100;
        int widgetY = 50;
        int trackX = widgetX + LinkScreenGeometry.TRACK_OFFSET_X;
        int hitY = widgetY + LinkScreenGeometry.HIT_OFFSET_Y;

        assertTrue(LinkScreenGeometry.toggleContains(trackX, hitY, widgetX, widgetY),
            "top-left of the track");
        assertTrue(LinkScreenGeometry.toggleContains(
                trackX + LinkScreenGeometry.TRACK_WIDTH - 1,
                hitY + LinkScreenGeometry.KNOB_SIZE - 1, widgetX, widgetY),
            "bottom-right of the knob's overhang");
    }

    @Test
    void theToggleIgnoresItsLabelsAndSurroundingSpace() {
        int widgetX = 100;
        int widgetY = 50;

        assertFalse(LinkScreenGeometry.toggleContains(widgetX + 3, widgetY + 4, widgetX, widgetY),
            "the 'S' label must not be clickable");
        assertFalse(LinkScreenGeometry.toggleContains(widgetX + 35, widgetY + 4, widgetX, widgetY),
            "the 'R' label must not be clickable");
        assertFalse(LinkScreenGeometry.toggleContains(
                widgetX + LinkScreenGeometry.TRACK_OFFSET_X + LinkScreenGeometry.TRACK_WIDTH, widgetY + 4, widgetX, widgetY),
            "one pixel right of the track");
        assertFalse(LinkScreenGeometry.toggleContains(
                widgetX + LinkScreenGeometry.TRACK_OFFSET_X, widgetY + LinkScreenGeometry.HIT_OFFSET_Y - 1, widgetX, widgetY),
            "one pixel above the clickable area");
    }

    // ==================== Panel clamp ====================

    @Test
    void aWideWindowLeavesThePanelAlone() {
        assertEquals(120, LinkScreenGeometry.clampPanelX(120, 111, 800));
    }

    @Test
    void aNarrowWindowPullsThePanelInside() {
        assertEquals(0, LinkScreenGeometry.clampPanelX(-71, 111, 200),
            "a negative preferred X must clamp to the left edge, not stay off-screen");
    }

    @Test
    void thePanelIsNeverPushedPastTheRightEdge() {
        assertEquals(189, LinkScreenGeometry.clampPanelX(500, 111, 300),
            "the panel's right edge must not pass the window width");
    }

    @Test
    void aWindowNarrowerThanThePanelStillYieldsAZeroOrigin() {
        assertEquals(0, LinkScreenGeometry.clampPanelX(50, 111, 60),
            "there is no way to fit the panel; pinning it at 0 is the only usable answer");
    }
}