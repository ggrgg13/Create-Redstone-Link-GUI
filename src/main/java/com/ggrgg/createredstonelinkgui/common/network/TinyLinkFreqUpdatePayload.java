package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.TinyRedstoneCreateCompatibility;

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

/**
 * Client -> Server: Update frequencies and/or transmitter mode for a TinyRedstoneLink cell.
 * Sent by TinyRedstoneLinkMenu when the player clicks a frequency slot or toggles TX/RX.
 */
public record TinyLinkFreqUpdatePayload(BlockPos pos, int cellIndex, boolean transmitter,
                                         ItemStack freq1, ItemStack freq2) implements CustomPacketPayload {

    public static final Type<TinyLinkFreqUpdatePayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "tiny_link_freq_update")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, TinyLinkFreqUpdatePayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, TinyLinkFreqUpdatePayload::pos,
        ByteBufCodecs.INT, TinyLinkFreqUpdatePayload::cellIndex,
        ByteBufCodecs.BOOL, TinyLinkFreqUpdatePayload::transmitter,
        ItemStack.OPTIONAL_STREAM_CODEC, TinyLinkFreqUpdatePayload::freq1,
        ItemStack.OPTIONAL_STREAM_CODEC, TinyLinkFreqUpdatePayload::freq2,
        TinyLinkFreqUpdatePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(TinyLinkFreqUpdatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            Level level = player.level();
            BlockPos pos = payload.pos();

            if (!PayloadGuards.withinReach(player, pos)) return;
            if (!PayloadGuards.canModifyBlock(player, pos)) return;

            applyCore(level, pos, payload.cellIndex(), payload.transmitter(), payload.freq1(), payload.freq2());
        });
    }

    /**
     * Guarded entry point for the Frequency Create symbol picker (CMP-01).
     *
     * <p>Only one of the cell's two frequencies changes here, so the other is read back from the
     * cell rather than trusted from the client — the picker payload carries a single symbol.
     */
    public static boolean applyFromPicker(ServerPlayer player, BlockPos pos, int cellIndex,
                                          boolean transmitter, int slotIndex, ItemStack symbol) {
        if (!PayloadGuards.withinReach(player, pos)) return false;
        if (!PayloadGuards.canModifyBlock(player, pos)) return false;

        Level level = player.level();
        Object cell = TinyRedstoneCreateCompatibility.findCell(level, pos, cellIndex);
        if (cell == null) return false;

        ItemStack first = slotIndex == 0 ? symbol : TinyRedstoneCreateCompatibility.getFreq1(cell);
        ItemStack second = slotIndex == 0 ? TinyRedstoneCreateCompatibility.getFreq2(cell) : symbol;
        return applyCore(level, pos, cellIndex, transmitter, first, second);
    }

    /** The write itself, without permission checks. */
    static boolean applyCore(Level level, BlockPos pos, int cellIndex, boolean transmitter,
                             ItemStack freq1, ItemStack freq2) {
        Object cell = TinyRedstoneCreateCompatibility.findCell(level, pos, cellIndex);
        if (cell == null) return false;

        TinyRedstoneCreateCompatibility.updateFrequencies(cell, freq1, freq2);
        TinyRedstoneCreateCompatibility.updateTransmitter(cell, transmitter);

        var be = level.getBlockEntity(pos);
        if (be != null) {
            TinyRedstoneCreateCompatibility.flagSync(be);
            be.setChanged();
            level.sendBlockUpdated(pos, be.getBlockState(), be.getBlockState(), 3);
        }
        return true;
    }
}