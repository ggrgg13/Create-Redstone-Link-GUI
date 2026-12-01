package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkFrequencyPayload;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Headless coverage for the client-&gt;server payload handlers: the write path a real client uses,
 * and the guards that decide whether a payload is honoured.
 *
 * <p>Contains the first automated evidence for the reflection policy in {@code AGENTS.md}:
 * {@code FrequencyHelper} resolves {@code LinkBehaviour#setFrequency} at runtime, and these tests
 * fail if that resolution silently breaks (a resolution failure is swallowed by design, so only
 * an end-to-end assert can see it).
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkPayloadGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);
    /** The handlers reject writes further than 8 blocks (distanceToSqr &gt; 64.0). */
    private static final double GUARD_BLOCK_DISTANCE = 8.0;

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    /** See {@link TestPlayers} for why the player is built by hand. */
    private static ServerPlayer playerAt(GameTestHelper helper, BlockPos absPos) {
        return TestPlayers.serverPlayerAt(helper, absPos);
    }

    @GameTest(template = TEMPLATE)
    public static void frequencyPayloadWritesLinkBehaviour(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                var behaviour = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
                    .get(player.level(), absPos, com.simibubi.create.content.redstone.link.LinkBehaviour.TYPE);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));

                helper.assertTrue(ItemStack.matches(redstone(), FrequencyHelper.getFrequencyItem(behaviour, 0)),
                    "payload handler did not write the first frequency (reflection path broken?)");
                helper.assertTrue(FrequencyHelper.getFrequencyItem(behaviour, 1).isEmpty(),
                    "writing slot 0 must not touch slot 1");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void frequencyPayloadRejectsDistantPlayer(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                var behaviour = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
                    .get(player.level(), absPos, com.simibubi.create.content.redstone.link.LinkBehaviour.TYPE);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                // Too far: the write must be rejected.
                player.setPos(absPos.getX() + GUARD_BLOCK_DISTANCE + 4.0, absPos.getY(), absPos.getZ());
                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));
                helper.assertTrue(FrequencyHelper.getFrequencyItem(behaviour, 0).isEmpty(),
                    "a player beyond the reach guard must not be able to set a frequency");

                // Back in range: the same payload must now apply, proving the guard is the only
                // thing that rejected it.
                player.setPos(absPos.getX() + 0.5, absPos.getY() + 0.5, absPos.getZ() + 0.5);
                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));
                helper.assertTrue(ItemStack.matches(redstone(), FrequencyHelper.getFrequencyItem(behaviour, 0)),
                    "the same payload must apply once the player is in range");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void frequencyPayloadOnNonLinkBlockIsIgnored(GameTestHelper helper) {
        helper.setBlock(LINK_POS, net.minecraft.world.level.block.Blocks.STONE);

        helper.startSequence()
            .thenIdle(1)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);

                // Must not throw: the handler walks a chain of optional behaviour lookups.
                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void presetSlotPayloadWritesAttachment(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(1, 0, redstone()),
                    new FakePayloadContext(player));

                FrequencyPresetData data = FrequencyPresetData.get(player);
                helper.assertTrue(ItemStack.matches(redstone(), data.getStack(1, 0)),
                    "payload did not write preset row 1 slot 0");
                helper.assertTrue(data.getStack(1, 1).isEmpty(), "slot 1 of the same row must stay empty");
                helper.assertTrue(data.getStack(0, 0).isEmpty(), "row 0 must stay empty (row isolation)");
            })
            .thenSucceed();
    }

    /**
     * Clearing a preset slot travels as an empty stack. The handler must treat that as a clear
     * rather than as "no change" or as an error.
     */
    @GameTest(template = TEMPLATE)
    public static void presetSlotPayloadClearsSlot(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(0, 0, redstone()),
                    new FakePayloadContext(player));
                helper.assertTrue(!FrequencyPresetData.get(player).getStack(0, 0).isEmpty(),
                    "precondition: preset slot filled");

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(0, 0, ItemStack.EMPTY),
                    new FakePayloadContext(player));
                helper.assertTrue(FrequencyPresetData.get(player).getStack(0, 0).isEmpty(),
                    "an empty stack must clear the preset slot");
            })
            .thenSucceed();
    }

    /**
     * The attachment is per-player: two players opening the same link must not share presets.
     */
    @GameTest(template = TEMPLATE)
    public static void presetsArePerPlayer(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer first = playerAt(helper, absPos);
                ServerPlayer second = playerAt(helper, absPos);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(0, 0, redstone()),
                    new FakePayloadContext(first));

                helper.assertTrue(!FrequencyPresetData.get(first).getStack(0, 0).isEmpty(),
                    "the writing player should see their preset");
                helper.assertTrue(FrequencyPresetData.get(second).getStack(0, 0).isEmpty(),
                    "a different player must not inherit the preset");
            })
            .thenSucceed();
    }
}