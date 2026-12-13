package com.ggrgg.createredstonelinkgui.client.screen;

import com.ggrgg.createredstonelinkgui.client.screen.widget.RedstoneLinkToggleWidget;
import com.ggrgg.createredstonelinkgui.common.menu.TinyRedstoneLinkMenu;
import com.ggrgg.createredstonelinkgui.common.network.OpenSymbolPickerPayload;
import com.ggrgg.createredstonelinkgui.common.network.TinyLinkScreenSwapPayload;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Config screen for TinyRedstoneLink cells (from TinyCreate mod).
 * Uses the same overlay texture as the regular RedstoneLinkConfigScreen,
 * with a TX/RX toggle widget that sends updates via TinyLinkFreqUpdatePayload.
 */
public class TinyRedstoneLinkConfigScreen extends AbstractLinkConfigScreen<TinyRedstoneLinkMenu> {

    private static final ResourceLocation OVERLAY_TEXTURE =
            ResourceLocation.parse("createredstonelinkgui:textures/redstone_link_no_move.png");

    public TinyRedstoneLinkConfigScreen(TinyRedstoneLinkMenu menu, Inventory playerInv, Component title) {
        super(menu, playerInv, title);
    }

    @Override
    protected ResourceLocation getOverlayTexture() {
        return OVERLAY_TEXTURE;
    }

    @Override
    protected int getBlockPreviewX() {
        return 215;
    }

    @Override
    protected int getBlockPreviewY() {
        return 30;
    }

    @Override
    protected boolean hasMoveButton() {
        return false;
    }

    @Override
    protected void addExtraWidgets(int contentLeft, int contentTop) {
        // TX/RX toggle — always shown for TinyRedstoneLink cells. The menu holds the state and
        // sends the update packet, so the click action is a single call.
        this.addRenderableWidget(new RedstoneLinkToggleWidget(
            contentLeft + 65, contentTop + 64,
            () -> !this.menu.isTransmitter(),
            () -> this.menu.setTransmitter(!this.menu.isTransmitter())
        ));
    }

    /**
     * No {@code renderBg} override: this screen uses {@code redstone_link_no_move.png}, a variant
     * of the shared overlay with the Move glyph painted out. The old override filled an 18x18
     * rectangle over the button every frame to hide a texture that was baked in - drawing a
     * rectangle over UI artwork is a symptom, not a fix. The glyph occupied exactly the rect the
     * fill covered, so the variant is pixel-identical to what the fill produced.
     */

    /**
     * A TinyCreate cell is not a block behaviour, so the picker request carries the cell index and
     * transmitter flag; the base class handles the click itself.
     */
    @Override
    protected OpenSymbolPickerPayload pickerRequest(int kind, int slotIndex) {
        if (kind == OpenSymbolPickerPayload.KIND_PRESET) {
            return super.pickerRequest(kind, slotIndex);
        }
        return new OpenSymbolPickerPayload(this.menu.getPos(), OpenSymbolPickerPayload.KIND_TINY,
            slotIndex, this.menu.getCellIndex(), this.menu.isTransmitter(), "");
    }

    /**
     * Reopens the cell's menu through the swap payload, which is how this screen has always been
     * restored — the cell lives in a panel, not at the block position.
     */
    @Override
    protected void reopenAfterPicker() {
        PacketDistributor.sendToServer(new TinyLinkScreenSwapPayload(
            this.menu.getPos(),
            this.menu.getCellIndex(),
            this.menu.isTransmitter(),
            this.menu.getSlot(0).getItem(),
            this.menu.getSlot(1).getItem()));
    }

    /**
     * Override frequency update to use TinyLinkFreqUpdatePayload instead of
     * the base class's RedstoneLinkFrequencyPayload (which targets LinkBehaviour).
     * Both JEI and EMI drag-drop call this method.
     */
    @Override
    public void updateFrequencySlot(int slotIndex, ItemStack stack) {
        this.menu.getSlot(slotIndex).set(stack);
        // sendUpdateToServer() is called automatically by the ghost slot callback
    }

}
