package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public record RedstoneLinkFrequencyPayload(BlockPos pos, ItemStack selectedItem, int slotIndex) implements CustomPacketPayload {
    
    public static final Type<RedstoneLinkFrequencyPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "link_frequency"));

    public static final StreamCodec<RegistryFriendlyByteBuf, RedstoneLinkFrequencyPayload> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, RedstoneLinkFrequencyPayload::pos,
            ItemStack.OPTIONAL_STREAM_CODEC, RedstoneLinkFrequencyPayload::selectedItem,
            ByteBufCodecs.INT, RedstoneLinkFrequencyPayload::slotIndex,
            RedstoneLinkFrequencyPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(RedstoneLinkFrequencyPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            BlockPos pos = payload.pos();

            if (!PayloadGuards.withinReach(player, pos)) return;
            if (!PayloadGuards.canModifyBlock(player, pos)) return;

            applyCore(player, pos, payload.slotIndex(), payload.selectedItem());
        });
    }

    /**
     * Guarded entry point for the Frequency Create symbol picker (CMP-01). That path reaches this
     * slot through their menu instead of our handler, so it re-runs the same two checks rather than
     * trusting the click that opened the picker — the player can walk away while it is open, and
     * their menu's {@code stillValid} always answers true.
     */
    public static boolean applyFromPicker(ServerPlayer player, BlockPos pos, int slotIndex, ItemStack selectedItem) {
        if (!PayloadGuards.withinReach(player, pos)) return false;
        if (!PayloadGuards.canModifyBlock(player, pos)) return false;
        return applyCore(player, pos, slotIndex, selectedItem);
    }

    /** The write itself, without permission checks. */
    static boolean applyCore(ServerPlayer player, BlockPos pos, int slotIndex, ItemStack selectedItem) {
        Level level = player.level();
        var be = level.getBlockEntity(pos);
        if (be == null) {
            return false;
        }
        LinkBehaviour behaviour = BlockEntityBehaviour.get(be, LinkBehaviour.TYPE);
        if (behaviour != null) {
            // LinkBehaviour#setFrequency already re-keys the network and calls sendData(),
            // so only the dirty flag is ours to set. Sending a block update here as well
            // would be a second sync of the same change.
            FrequencyHelper.applyFrequencyChangeDirect(behaviour, slotIndex == 0, selectedItem);
            be.setChanged();
            return true;
        }
        // Try VoidLinkBehaviour (Create Utilities)
        Object vlb = com.ggrgg.createredstonelinkgui.common.VoidLinkHelper.getBehaviour(level, pos);
        if (vlb == null) {
            return false;
        }
        // Ownership check — non-owners cannot change frequencies
        if (!com.ggrgg.createredstonelinkgui.common.VoidLinkHelper.canInteract(vlb, player)) {
            return false;
        }
        FrequencyHelper.applyFrequencyChangeDirect(vlb, slotIndex == 0, selectedItem);
        be.setChanged();
        level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);
        return true;
    }
}