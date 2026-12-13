package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyCompat;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -&gt; server: open Frequency Create's symbol picker for one of our slots (CMP-01).
 *
 * <p>Replaces the local copy of their screen. The server opens <em>their</em> menu with our
 * subclass as the container, so their own {@code SymbolSwapPacket} routes the pick into
 * {@link SymbolTargets} — the slot the player actually clicked, not their inventory.
 *
 * <p>One payload for four targets because they differ only in how the picked symbol is written:
 * a Create link, a preset row, a TinyCreate cell, or a vector thruster face. {@link #kind} picks
 * the target and the remaining fields are that target's coordinates.
 */
public record OpenSymbolPickerPayload(BlockPos pos, int kind, int slotIndex, int cellIndex,
                                     boolean transmitter, String sideKey) implements CustomPacketPayload {

    /** A Create redstone link (or Create Utilities void link) at {@link #pos}. */
    public static final int KIND_LINK = 0;
    /** A preset slot: {@link #slotIndex} is {@code row * 2 + column}. */
    public static final int KIND_PRESET = 1;
    /** A TinyCreate cell: {@link #cellIndex}, {@link #transmitter}, {@link #slotIndex} 0/1. */
    public static final int KIND_TINY = 2;
    /** A vector thruster face: {@link #sideKey}, {@link #slotIndex} 0/1. */
    public static final int KIND_VECTOR = 3;

    public static final Type<OpenSymbolPickerPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "open_symbol_picker")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, OpenSymbolPickerPayload> CODEC = StreamCodec.composite(
        BlockPos.STREAM_CODEC, OpenSymbolPickerPayload::pos,
        ByteBufCodecs.INT, OpenSymbolPickerPayload::kind,
        ByteBufCodecs.INT, OpenSymbolPickerPayload::slotIndex,
        ByteBufCodecs.INT, OpenSymbolPickerPayload::cellIndex,
        ByteBufCodecs.BOOL, OpenSymbolPickerPayload::transmitter,
        ByteBufCodecs.STRING_UTF8, OpenSymbolPickerPayload::sideKey,
        OpenSymbolPickerPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(OpenSymbolPickerPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();

            // Opening a picker is a read of server state, but it hands the player a menu that can
            // write, so it takes the same gate as the write itself. Presets touch no block, so
            // they only need the spectator check — the same split as their own handlers.
            if (payload.kind() == KIND_PRESET) {
                if (!PayloadGuards.notSpectator(player)) return;
            } else {
                if (!PayloadGuards.withinReach(player, payload.pos())) return;
                if (!PayloadGuards.canModifyBlock(player, payload.pos())) return;
            }

            SymbolTarget target = SymbolTargets.create(player, payload);
            if (target == null) return;

            // Gated: false means Frequency Create is absent, unsupported, or its API moved. The
            // click then does nothing, which is the whole failure contract.
            FrequencyCompat.openPicker(player, target, target.current());
        });
    }
}
