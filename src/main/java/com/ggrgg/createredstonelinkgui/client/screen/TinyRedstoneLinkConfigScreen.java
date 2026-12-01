package com.ggrgg.createredstonelinkgui.client.screen;

import com.ggrgg.createredstonelinkgui.client.screen.widget.RedstoneLinkToggleWidget;
import com.ggrgg.createredstonelinkgui.common.menu.TinyRedstoneLinkMenu;
import com.ggrgg.createredstonelinkgui.common.network.TinyLinkScreenSwapPayload;
import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyItemHelper;
import com.ggrgg.createredstonelinkgui.compat.frequency.SymbolPickerScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * Config screen for TinyRedstoneLink cells (from TinyCreate mod).
 * Uses the same overlay texture as the regular RedstoneLinkConfigScreen,
 * with a TX/RX toggle widget that sends updates via TinyLinkFreqUpdatePayload.
 */
public class TinyRedstoneLinkConfigScreen extends AbstractLinkConfigScreen<TinyRedstoneLinkMenu> {

    private static final ResourceLocation OVERLAY_TEXTURE =
            ResourceLocation.parse("createredstonelinkgui:textures/redstone_link.png");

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
     * Override renderBg to cover the Move icon baked into the overlay texture.
     * The Move button is at (contentLeft + 10, contentTop + 63) — we fill it with
     * the same background color as the overlay to visually hide it.
     */
    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);

        int x = (this.width - this.imageWidth) / 2;
        int y = (this.height - this.imageHeight) / 2;
        int contentLeft = x + (this.imageWidth - OVERLAY_WIDTH) / 2 + 3;
        int contentTop = y + CONTENT_TOP_OFFSET;

        // Cover the Move icon area — matches the overlay background color #C6C6C6
        int moveX = contentLeft + 10;
        int moveY = contentTop + 63;
        graphics.fill(moveX, moveY, moveX + ICON_SIZE, moveY + ICON_SIZE, 0xFFC6C6C6);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Handle middle-click on frequency slots for TinyRedstoneLink cells
        if (button == 2) {
            int slot = hitTestFrequencySlot(mouseX, mouseY);
            if (slot >= 0) {
                ItemStack current = this.menu.getSlot(slot).getItem();
                if (FrequencyItemHelper.isFrequencySymbol(current)) {
                    Minecraft.getInstance().setScreen(new SymbolPickerScreen(
                        this.menu.getPos(),
                        // onPick: update local slot and send TinyLinkFreqUpdatePayload
                        picked -> {
                            this.menu.getSlot(slot).set(picked);
                            this.menu.sendUpdateToServer();
                        },
                        // onClose: reopen the TinyRedstoneLinkMenu via swap payload
                        () -> {
                            net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                                new TinyLinkScreenSwapPayload(
                                    this.menu.getPos(),
                                    this.menu.getCellIndex(),
                                    this.menu.isTransmitter(),
                                    this.menu.getSlot(0).getItem(),
                                    this.menu.getSlot(1).getItem()));
                        }
                    ));
                    return true;
                }
                return true; // consume click even if not a frequency symbol
            }
        }
        // Fall through to the base class for preset panel handling
        return super.mouseClicked(mouseX, mouseY, button);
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
