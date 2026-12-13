package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;

import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client -> Server: Update a single preset slot in the player's attachment.
 */
public record PresetSlotUpdatePayload(int presetIndex, int slotIndex, ItemStack stack) implements CustomPacketPayload {

    public static final Type<PresetSlotUpdatePayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "preset_slot_update")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, PresetSlotUpdatePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.INT, PresetSlotUpdatePayload::presetIndex,
        ByteBufCodecs.INT, PresetSlotUpdatePayload::slotIndex,
        ItemStack.OPTIONAL_STREAM_CODEC, PresetSlotUpdatePayload::stack,
        PresetSlotUpdatePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleServer(PresetSlotUpdatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            ServerPlayer player = (ServerPlayer) context.player();
            // No block is involved — this writes only the sender's own attachment — so the
            // distance and world-permission checks do not apply. A spectator still must not be
            // able to mutate server-side player data.
            if (!PayloadGuards.notSpectator(player)) return;
            // Each accepted update writes the attachment and echoes the full preset set back, so
            // a client in a loop makes the server do both as fast as the link allows. One per
            // tick is far above any human click rate; anything faster is not a real player.
            if (!PacketThrottle.allow(player)) {
                CreateRedstoneLinkGUI.LOGGER.debug(
                    "[preset] dropping preset_slot_update from {} - rate limited", player.getGameProfile().getName());
                return;
            }
            applyCore(player, payload.presetIndex(), payload.slotIndex(), payload.stack());
        });
    }

    /** Guarded entry point for the Frequency Create symbol picker (CMP-01). */
    public static boolean applyFromPicker(ServerPlayer player, int presetIndex, int slotIndex, ItemStack stack) {
        if (!PayloadGuards.notSpectator(player)) return false;
        if (!PacketThrottle.allow(player)) return false;
        return applyCore(player, presetIndex, slotIndex, stack);
    }

    /** The write itself, without permission checks. */
    static boolean applyCore(ServerPlayer player, int presetIndex, int slotIndex, ItemStack stack) {
        FrequencyPresetData data = FrequencyPresetData.get(player);
        data.setStack(presetIndex, slotIndex, stack);
        // Echo the authoritative state back so the panel's copy cannot drift from the
        // server's, e.g. when the server rejects an out-of-range slot index.
        PresetSyncPayload.send(player);
        return true;
    }
}
