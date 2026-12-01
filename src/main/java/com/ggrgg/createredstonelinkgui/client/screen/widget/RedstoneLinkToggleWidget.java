package com.ggrgg.createredstonelinkgui.client.screen.widget;

import com.ggrgg.createredstonelinkgui.common.gui.LinkScreenGeometry;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import net.createmod.catnip.gui.widget.AbstractSimiWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A one-click S/R toggle switch following Create's widget pattern: a track with a sliding knob and
 * "S" / "R" labels either side.
 *
 * <p>Both the state source and the click action are injected. The redstone-link screen and the
 * TinyCreate screen used to carry a copy each — about 110 identical drawing lines, differing only
 * in why the knob is on one side and what a click does. A {@code BooleanSupplier} drives the knob
 * every frame so the widget reacts with zero latency to whatever the screen considers truth, and a
 * {@code Runnable} owns the click so the widget itself knows nothing about packets or block state.
 */
public class RedstoneLinkToggleWidget extends AbstractSimiWidget {

    // Sizes come from LinkScreenGeometry, which owns the clickable-region arithmetic; the drawing
    // below and the hit test above must agree, and they cannot if the numbers live twice.
    private static final int TRACK_WIDTH = LinkScreenGeometry.TRACK_WIDTH;
    private static final int TRACK_HEIGHT = LinkScreenGeometry.TRACK_HEIGHT;
    private static final int KNOB_SIZE = LinkScreenGeometry.KNOB_SIZE;

    private final BooleanSupplier isReceiver;
    private final Runnable onClick;
    private Font font;

    public RedstoneLinkToggleWidget(int x, int y, BooleanSupplier isReceiver, Runnable onClick) {
        super(x, y, 54, 16);
        this.isReceiver = isReceiver;
        this.onClick = onClick;
    }

    @Override
    public void doRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (!visible) return;

        if (font == null)
            font = Minecraft.getInstance().font;

        boolean recv = isReceiver.getAsBoolean();

        // Update tooltip based on current state
        toolTip = List.of(Component.translatable(recv ? "gui.createredstonelinkgui.receive" : "gui.createredstonelinkgui.send"));

        // === "S" label (left) ===
        graphics.drawString(font, "S", getX() + 3, getY() + 4, 0xFFFFFFFF);

        // === Track (centered vertically) ===
        int trackX = getX() + 13;
        int trackY = getY() + 6;
        graphics.fill(trackX, trackY, trackX + TRACK_WIDTH, trackY + TRACK_HEIGHT, 0xFF555555);
        graphics.fill(trackX, trackY, trackX + TRACK_WIDTH, trackY + 1, 0xFF777777);

        // === Knob (square) ===
        int knobX = recv ? trackX + TRACK_WIDTH - KNOB_SIZE : trackX;
        int knobY = trackY - 3;

        // Knob shadow
        graphics.fill(knobX + 1, knobY + 1, knobX + KNOB_SIZE + 1, knobY + KNOB_SIZE + 1, 0xFF333333);
        // Knob face
        graphics.fill(knobX, knobY, knobX + KNOB_SIZE, knobY + KNOB_SIZE, 0xFFC6C6C6);
        // Knob top-left highlight
        graphics.fill(knobX, knobY, knobX + KNOB_SIZE, knobY + 1, 0xFFE8E8E8);
        graphics.fill(knobX, knobY, knobX + 1, knobY + KNOB_SIZE, 0xFFE8E8E8);
        // Knob bottom-right shadow
        graphics.fill(knobX, knobY + KNOB_SIZE - 1, knobX + KNOB_SIZE, knobY + KNOB_SIZE, 0xFF888888);
        graphics.fill(knobX + KNOB_SIZE - 1, knobY, knobX + KNOB_SIZE, knobY + KNOB_SIZE, 0xFF888888);

        // === "R" label (right) — symmetric to "S" ===
        graphics.drawString(font, "R", getX() + 35, getY() + 4, 0xFFFFFFFF);
    }

    /**
     * Restrict hover area to track + knob only (not the full widget width).
     * Track is 18px wide starting at x+13, knob is 10px tall centered on the track.
     */
    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        if (!visible) return false;
        // Only the track and knob respond; the "S"/"R" labels and the gaps beside them must not.
        // The arithmetic lives in LinkScreenGeometry so it can be unit-tested (TST-04).
        return LinkScreenGeometry.toggleContains(mouseX, mouseY, getX(), getY());
    }

    @Override
    public void onClick(double mouseX, double mouseY) {
        onClick.run();
    }
}
