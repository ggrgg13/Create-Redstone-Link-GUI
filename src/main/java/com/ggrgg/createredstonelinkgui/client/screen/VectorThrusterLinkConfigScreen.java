package com.ggrgg.createredstonelinkgui.client.screen;

import com.ggrgg.createredstonelinkgui.common.menu.VectorThrusterLinkMenu;
import com.ggrgg.createredstonelinkgui.common.network.OpenLinkMenuPayload;
import com.ggrgg.createredstonelinkgui.common.network.OpenSymbolPickerPayload;
import com.ggrgg.createredstonelinkgui.common.network.VectorThrusterFrequencyPayload;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class VectorThrusterLinkConfigScreen extends AbstractLinkConfigScreen<VectorThrusterLinkMenu> {

    private static final ResourceLocation OVERLAY_TEXTURE =
            ResourceLocation.parse("createredstonelinkgui:textures/redstone_link.png");

    public VectorThrusterLinkConfigScreen(VectorThrusterLinkMenu menu, Inventory playerInv, Component title) {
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

    /**
     * One thruster block exposes four independent frequency pairs, so the picker request carries the
     * side key; the base class owns the click handling.
     */
    @Override
    protected OpenSymbolPickerPayload pickerRequest(int kind, int slotIndex) {
        if (kind == OpenSymbolPickerPayload.KIND_PRESET) {
            return super.pickerRequest(kind, slotIndex);
        }
        return new OpenSymbolPickerPayload(this.menu.getPos(), OpenSymbolPickerPayload.KIND_VECTOR,
            slotIndex, 0, false, this.menu.getSideKey());
    }

    /** Reopens this face's menu, which needs the side key to resolve the right behaviour. */
    @Override
    protected void reopenAfterPicker() {
        PacketDistributor.sendToServer(new OpenLinkMenuPayload(this.menu.getPos(), this.menu.getSideKey()));
    }

    @Override
    protected void applyFrequencyChange(int slotIndex, boolean isFirst, ItemStack stack) {
        // Send to server via VectorThrusterFrequencyPayload
        Object behaviour = this.menu.getBehaviour();
        if (behaviour != null) {
            // Apply locally for immediate feedback
            com.ggrgg.createredstonelinkgui.compat.propulsion.VectorThrusterHelper.setFrequency(behaviour, isFirst, stack);
        }
    }

    @Override
    public void updateFrequencySlot(int slotIndex, ItemStack stack) {
        // Override to send VectorThrusterFrequencyPayload instead of RedstoneLinkFrequencyPayload
        applyFrequencyChange(slotIndex, slotIndex == 0, stack);
        net.neoforged.neoforge.network.PacketDistributor.sendToServer(
            new VectorThrusterFrequencyPayload(this.menu.getPos(), stack, slotIndex, this.menu.getSideKey()));
    }

    @Override
    protected boolean hasMoveButton() {
        return true;
    }
}
