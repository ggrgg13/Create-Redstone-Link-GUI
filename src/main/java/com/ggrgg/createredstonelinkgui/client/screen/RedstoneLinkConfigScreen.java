package com.ggrgg.createredstonelinkgui.client.screen;

import com.ggrgg.createredstonelinkgui.client.screen.widget.RedstoneLinkToggleWidget;
import com.ggrgg.createredstonelinkgui.common.menu.RedstoneLinkMenu;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkModeTogglePayload;
import com.ggrgg.createredstonelinkgui.common.network.PayloadGuards;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlock;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

public class RedstoneLinkConfigScreen extends AbstractLinkConfigScreen<RedstoneLinkMenu> {

    private static final ResourceLocation OVERLAY_TEXTURE =
            ResourceLocation.parse("createredstonelinkgui:textures/redstone_link.png");

    public RedstoneLinkConfigScreen(RedstoneLinkMenu menu, Inventory playerInv, Component title) {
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
    protected void addExtraWidgets(int contentLeft, int contentTop) {
        // S/R toggle
        if (this.menu.isRedstoneLink()) {
            this.addRenderableWidget(new RedstoneLinkToggleWidget(
                contentLeft + 65, contentTop + 64,
                // Knob position: the live client block state, so the visual tracks the server.
                () -> {
                    var level = this.minecraft.level;
                    if (level != null) {
                        var state = level.getBlockState(this.menu.getPos());
                        if (state.getBlock() instanceof RedstoneLinkBlock) {
                            return state.getValue(RedstoneLinkBlock.RECEIVER);
                        }
                    }
                    return false;
                },
                // Click: ask the server, then flip the client block state immediately for
                // zero-latency feedback. The server's answer overwrites it moments later.
                //
                // The optimistic flip is skipped when the client already knows the edit will be
                // refused (spectator, adventure mode). Otherwise a denied toggle would latch a
                // state the server never had, and nothing would correct it - SEC-01 introduced
                // exactly that case, because a denied payload now sends no reply. Sending the
                // packet anyway is deliberate: only the server decides, and the client's view of
                // spawn protection is not trustworthy.
                () -> {
                    var pos = this.menu.getPos();
                    PacketDistributor.sendToServer(new RedstoneLinkModeTogglePayload(pos));
                    var level = this.minecraft.level;
                    if (level == null || this.minecraft.player == null) return;
                    if (!PayloadGuards.canEdit(this.minecraft.player, pos)) return;
                    var state = level.getBlockState(pos);
                    if (state.getBlock() instanceof RedstoneLinkBlock) {
                        level.setBlock(pos, state.cycle(RedstoneLinkBlock.RECEIVER), 0);
                    }
                }
            ));
        }
    }
}
