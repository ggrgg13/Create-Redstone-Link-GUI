package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server -&gt; client: push the authoritative preset attachment to its owner.
 *
 * <p>The preset attachment is registered without {@code .sync(...)}, so the client keeps its own
 * empty copy. Server-side mutations (Copy, paste bookkeeping, direct slot writes) therefore never
 * reached the panel: {@code FrequencyPresetPanel#refreshPasteCache} decides whether a row's Paste
 * button is clickable by reading the <em>client</em> copy, so after a Copy the button stayed
 * disabled and the row never rendered. See {@code CODE-REVIEW.md} A-02.
 *
 * <p>The body is the attachment's own {@link FrequencyPresetData#serializeNBT} form rather than
 * the clipboard-shaped {@code toTagList}: it is the canonical representation, it round-trips
 * through code the unit suite already covers, and it needs no second conversion on either side.
 *
 * <p>Split into {@link #create}, {@link #applyTo} and {@link #send} on purpose. Only {@code send}
 * needs a live connection; the other two are ordinary methods, so a gametest can drive the whole
 * data path (build the body, round-trip it through the codec, apply it to a player) without a
 * client.
 */
public record PresetSyncPayload(CompoundTag presets) implements CustomPacketPayload {

    public static final Type<PresetSyncPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "preset_sync")
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, PresetSyncPayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.COMPOUND_TAG, PresetSyncPayload::presets,
        PresetSyncPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    /** Builds the sync body for a player's current presets. */
    public static PresetSyncPayload create(ServerPlayer player) {
        return new PresetSyncPayload(
            FrequencyPresetData.get(player).serializeNBT(player.level().registryAccess()));
    }

    /**
     * Replaces the receiver's preset attachment with this body.
     *
     * <p>{@code player.level().registryAccess()} is available on both sides, so this needs no
     * client-only type and stays in {@code common/}.
     */
    public void applyTo(Player player) {
        FrequencyPresetData.get(player).deserializeNBT(player.level().registryAccess(), this.presets);
    }

    /**
     * Sends the player's current presets to their client. Call after every server-side mutation of
     * the attachment, and when a menu opens, so the panel never renders stale data.
     *
     * <p>Guarded on {@code hasChannel}: a custom payload may only be sent to a connection that
     * negotiated it, and NeoForge enforces that by throwing. Sending only when the peer declared
     * the channel is the idiomatic way to ship an optional server-&gt;client payload — a client
     * without it simply does not get preset sync, instead of crashing the server.
     */
    public static void send(ServerPlayer player) {
        if (player.connection == null || !player.connection.hasChannel(TYPE)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, create(player));
    }

    public static void handleClient(PresetSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player == null) {
                return;
            }
            payload.applyTo(player);
        });
    }
}