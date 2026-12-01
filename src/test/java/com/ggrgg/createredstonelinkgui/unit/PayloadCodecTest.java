package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.ggrgg.createredstonelinkgui.common.network.CopyToPresetPayload;
import com.ggrgg.createredstonelinkgui.common.network.OpenLinkMenuPayload;
import com.ggrgg.createredstonelinkgui.common.network.PasteFromPresetPayload;
import com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.network.PresetSyncPayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkFrequencyPayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkModeTogglePayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkMovePayload;
import com.ggrgg.createredstonelinkgui.common.network.TinyLinkFreqUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.network.TinyLinkScreenSwapPayload;
import com.ggrgg.createredstonelinkgui.common.network.VectorThrusterFrequencyPayload;
import com.ggrgg.createredstonelinkgui.common.network.VoidLinkClaimPayload;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.connection.ConnectionType;

import org.junit.jupiter.api.Test;


/**
 * Round-trips every payload codec and checks the wire format is exactly as wide as the codec
 * claims. A codec that writes more than it reads (or vice versa) desyncs the whole connection,
 * which surfaces in-game as an unrelated-looking disconnect.
 *
 * <p>These tests deliberately do not assert validation: the codecs are pure transport and
 * accept any int. Validation belongs in the {@code handleServer} methods, and is covered by the
 * gametests in {@code com.ggrgg.createredstonelinkgui.gametest}.
 */
class PayloadCodecTest {

    /** A provider view over every built-in registry — enough for ItemStack serialisation. */
    private static final RegistryAccess REGISTRIES =
        RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    private static <T> T roundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T value) {
        // NEOFORGE mirrors a real modded connection, so component encoding matches production.
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
            Unpooled.buffer(), REGISTRIES, ConnectionType.NEOFORGE);
        try {
            codec.encode(buf, value);
            T decoded = codec.decode(buf);
            assertEquals(0, buf.readableBytes(),
                "codec left bytes unread — encode writes more than decode consumes");
            return decoded;
        } finally {
            buf.release();
        }
    }

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    @Test
    void redstoneLinkFrequencyPayloadRoundTrips() {
        BlockPos pos = new BlockPos(12, 64, -30);
        RedstoneLinkFrequencyPayload payload =
            new RedstoneLinkFrequencyPayload(pos, redstone(), 1);

        RedstoneLinkFrequencyPayload decoded =
            roundTrip(RedstoneLinkFrequencyPayload.CODEC, payload);

        assertEquals(pos, decoded.pos());
        assertTrue(ItemStack.matches(payload.selectedItem(), decoded.selectedItem()));
        assertEquals(1, decoded.slotIndex());
    }

    @Test
    void presetSlotUpdatePayloadRoundTripsEmptyStackAsEmpty() {
        PresetSlotUpdatePayload payload = new PresetSlotUpdatePayload(3, 1, ItemStack.EMPTY);

        PresetSlotUpdatePayload decoded = roundTrip(PresetSlotUpdatePayload.CODEC, payload);

        assertEquals(3, decoded.presetIndex());
        assertEquals(1, decoded.slotIndex());
        assertTrue(decoded.stack().isEmpty(), "clearing a slot must decode to EMPTY, not minecraft:air");
    }

    @Test
    void copyToPresetPayloadRoundTrips() {
        CopyToPresetPayload payload = new CopyToPresetPayload(new BlockPos(-7, 5, 9), 2, -1, "north");

        CopyToPresetPayload decoded = roundTrip(CopyToPresetPayload.CODEC, payload);

        assertEquals(payload.pos(), decoded.pos());
        assertEquals(2, decoded.presetIndex());
        assertEquals(-1, decoded.cellIndex());
        assertEquals("north", decoded.sideKey());
    }

    @Test
    void pasteFromPresetPayloadRoundTrips() {
        PasteFromPresetPayload payload = new PasteFromPresetPayload(new BlockPos(0, 70, 0), 0, 4, "down");

        PasteFromPresetPayload decoded = roundTrip(PasteFromPresetPayload.CODEC, payload);

        assertEquals(payload.pos(), decoded.pos());
        assertEquals(0, decoded.presetIndex());
        assertEquals(4, decoded.cellIndex());
        assertEquals("down", decoded.sideKey());
    }

    @Test
    void openLinkMenuPayloadRoundTrips() {
        OpenLinkMenuPayload decoded =
            roundTrip(OpenLinkMenuPayload.CODEC, new OpenLinkMenuPayload(new BlockPos(1, 2, 3), "west"));

        assertEquals(new BlockPos(1, 2, 3), decoded.pos());
        assertEquals("west", decoded.sideKey());
    }

    @Test
    void modeToggleAndClaimPayloadsRoundTrip() {
        BlockPos pos = new BlockPos(4, 5, 6);

        assertEquals(pos, roundTrip(RedstoneLinkModeTogglePayload.CODEC,
            new RedstoneLinkModeTogglePayload(pos)).pos());
        assertEquals(pos, roundTrip(VoidLinkClaimPayload.CODEC,
            new VoidLinkClaimPayload(pos)).pos());
    }

    @Test
    void redstoneLinkMovePayloadRoundTripsDirection() {
        RedstoneLinkMovePayload payload =
            new RedstoneLinkMovePayload(new BlockPos(0, 64, 0), new BlockPos(3, 64, -2), Direction.EAST);

        RedstoneLinkMovePayload decoded = roundTrip(RedstoneLinkMovePayload.CODEC, payload);

        assertEquals(payload.sourcePos(), decoded.sourcePos());
        assertEquals(payload.targetPos(), decoded.targetPos());
        assertEquals(Direction.EAST, decoded.clickedFace());
    }

    @Test
    void tinyLinkFreqUpdatePayloadRoundTrips() {
        TinyLinkFreqUpdatePayload payload = new TinyLinkFreqUpdatePayload(
            new BlockPos(8, 12, 8), 5, true, redstone(), ItemStack.EMPTY);

        TinyLinkFreqUpdatePayload decoded = roundTrip(TinyLinkFreqUpdatePayload.CODEC, payload);

        assertEquals(payload.pos(), decoded.pos());
        assertEquals(5, decoded.cellIndex());
        assertTrue(decoded.transmitter());
        assertTrue(ItemStack.matches(payload.freq1(), decoded.freq1()));
        assertTrue(decoded.freq2().isEmpty());
    }

    @Test
    void tinyLinkScreenSwapPayloadRoundTrips() {
        TinyLinkScreenSwapPayload payload = new TinyLinkScreenSwapPayload(
            new BlockPos(2, 3, 4), 1, false, ItemStack.EMPTY, redstone());

        TinyLinkScreenSwapPayload decoded = roundTrip(TinyLinkScreenSwapPayload.CODEC, payload);

        assertEquals(payload.pos(), decoded.pos());
        assertEquals(1, decoded.cellIndex());
        assertTrue(!decoded.transmitter());
        assertTrue(decoded.freq1().isEmpty());
        assertTrue(ItemStack.matches(payload.freq2(), decoded.freq2()));
    }

    @Test
    void vectorThrusterFrequencyPayloadRoundTrips() {
        VectorThrusterFrequencyPayload payload = new VectorThrusterFrequencyPayload(
            new BlockPos(10, 20, 30), redstone(), 0, "up");

        VectorThrusterFrequencyPayload decoded =
            roundTrip(VectorThrusterFrequencyPayload.CODEC, payload);

        assertEquals(payload.pos(), decoded.pos());
        assertTrue(ItemStack.matches(payload.selectedItem(), decoded.selectedItem()));
        assertEquals(0, decoded.slotIndex());
        assertEquals("up", decoded.sideKey());
    }

    /**
     * The codecs are transport, not validation. Documenting that here means a future
     * "hardening" change that starts rejecting values at the codec layer has to update this
     * test deliberately rather than silently breaking the handler-side checks.
     */
    @Test
    void codecsDoNotValidateIndexRanges() {
        PresetSlotUpdatePayload decoded = roundTrip(PresetSlotUpdatePayload.CODEC,
            new PresetSlotUpdatePayload(-5, 42, ItemStack.EMPTY));

        assertEquals(-5, decoded.presetIndex());
        assertEquals(42, decoded.slotIndex());
    }

    /**
     * Every payload is registered by {@code TYPE}, so a duplicate id would silently make one
     * packet unreachable and the other undecodable. Assert the ids are distinct and namespaced.
     */
    @Test
    void allPayloadTypeIdsAreDistinctAndNamespaced() {
        List<CustomPacketPayload.Type<?>> types = List.of(
            CopyToPresetPayload.TYPE,
            OpenLinkMenuPayload.TYPE,
            PasteFromPresetPayload.TYPE,
            PresetSlotUpdatePayload.TYPE,
            PresetSyncPayload.TYPE,
            RedstoneLinkFrequencyPayload.TYPE,
            RedstoneLinkModeTogglePayload.TYPE,
            RedstoneLinkMovePayload.TYPE,
            TinyLinkFreqUpdatePayload.TYPE,
            TinyLinkScreenSwapPayload.TYPE,
            VectorThrusterFrequencyPayload.TYPE,
            VoidLinkClaimPayload.TYPE);

        assertEquals(12, types.size(), "payload count changed — update this list and the docs");
        assertEquals(12, types.stream().map(CustomPacketPayload.Type::id).distinct().count(),
            "duplicate payload id — one of these packets can never be received");
        for (CustomPacketPayload.Type<?> type : types) {
            assertEquals("createredstonelinkgui", type.id().getNamespace());
        }
    }

    @Test
    void presetSyncPayloadRoundTripsTheWholeAttachment() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(0, 0, redstone());
        data.setStack(3, 1, new ItemStack(Items.STONE));
        CompoundTag body = data.serializeNBT(REGISTRIES);

        PresetSyncPayload decoded = roundTrip(PresetSyncPayload.CODEC, new PresetSyncPayload(body));

        FrequencyPresetData restored = new FrequencyPresetData();
        restored.deserializeNBT(REGISTRIES, decoded.presets());

        assertTrue(ItemStack.matches(redstone(), restored.getStack(0, 0)),
            "first row did not survive the sync payload");
        assertTrue(ItemStack.matches(new ItemStack(Items.STONE), restored.getStack(3, 1)),
            "last row did not survive the sync payload");
        assertTrue(restored.getStack(1, 0).isEmpty(), "untouched rows must stay empty");
    }
}
