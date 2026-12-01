package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.network.CopyToPresetPayload;
import com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.network.PresetSyncPayload;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.LinkBehaviour;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * Covers the whole preset-sync data path (ROADMAP BUG-01).
 *
 * <p>The defect was that server-side preset writes never reached the client, so the panel's Paste
 * button — which reads the client's copy — never became clickable. Each test drives the real path:
 * a payload handler mutates the server attachment, {@link PresetSyncPayload#create} builds the
 * sync body, the body is encoded and decoded through the payload's codec, and
 * {@link PresetSyncPayload#applyTo} writes it into a second player standing in for the client.
 *
 * <p>The only hop not covered is {@code PacketDistributor.sendToPlayer} itself: NeoForge refuses
 * to send a custom payload to a connection that never negotiated it, and a gametest fixture player
 * has no negotiated payload set (which is also why Create's own packet throws here). That single
 * call is verified by inspection and by the manual procedure.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class PresetSyncGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    private static LinkBehaviour behaviourAt(GameTestHelper helper, BlockPos absPos) {
        return com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
            .get(helper.getLevel(), absPos, LinkBehaviour.TYPE);
    }

    /** Encodes and decodes the payload, so the test exercises the wire format too. */
    private static PresetSyncPayload overTheWire(PresetSyncPayload payload, RegistryAccess registries) {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(
            Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            PresetSyncPayload.CODEC.encode(buf, payload);
            return PresetSyncPayload.CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    @GameTest(template = TEMPLATE)
    public static void copyReachesTheOtherSideOfTheSync(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer author = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);
                ServerPlayer asClient = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);
                LinkBehaviour behaviour = behaviourAt(helper, absPos);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                FrequencyHelper.applyFrequencyChangeDirect(behaviour, true, redstone());

                CopyToPresetPayload.handleServer(
                    new CopyToPresetPayload(absPos, 1, -1, ""), new FakePayloadContext(author));

                RegistryAccess registries = helper.getLevel().registryAccess();
                helper.assertTrue(!FrequencyPresetData.get(author).getStack(1, 0).isEmpty(),
                    "Copy did not store the link's frequency on the server");

                // What the server would send, after the codec.
                PresetSyncPayload onTheWire =
                    overTheWire(PresetSyncPayload.create(author), registries);

                // Before the sync the receiver's copy is empty — this is the bug in one line.
                helper.assertTrue(FrequencyPresetData.get(asClient).getStack(1, 0).isEmpty(),
                    "precondition: an unsynced player has no presets");

                onTheWire.applyTo(asClient);

                helper.assertTrue(ItemStack.matches(redstone(), FrequencyPresetData.get(asClient).getStack(1, 0)),
                    "after sync the receiving side must show the copied frequency, "
                        + "otherwise the panel's Paste button never enables");
                helper.assertTrue(FrequencyPresetData.get(asClient).getStack(0, 0).isEmpty(),
                    "the sync must not invent rows that were not copied");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void syncReplacesStaleClientState(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer author = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);
                ServerPlayer asClient = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                // The client thinks row 0 holds stone; the server's truth is an empty attachment.
                FrequencyPresetData.get(asClient).setStack(0, 0, new ItemStack(Items.STONE));

                PresetSyncPayload.create(author).applyTo(asClient);

                helper.assertTrue(FrequencyPresetData.get(asClient).getStack(0, 0).isEmpty(),
                    "a sync must overwrite the receiver's stale copy, not merge into it");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void slotWriteAndSyncAgree(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer author = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);
                ServerPlayer asClient = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(2, 1, redstone()), new FakePayloadContext(author));

                PresetSyncPayload.create(author).applyTo(asClient);

                helper.assertTrue(ItemStack.matches(redstone(), FrequencyPresetData.get(asClient).getStack(2, 1)),
                    "a direct slot write must survive the round-trip to the client");
                helper.assertTrue(FrequencyPresetData.get(asClient).getStack(2, 0).isEmpty(),
                    "only the written slot should be populated");
            })
            .thenSucceed();
    }
}