package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.network.PayloadGuards;
import com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkFrequencyPayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkModeTogglePayload;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkMovePayload;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.LinkBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Permission coverage for the payload handlers (ROADMAP SEC-01).
 *
 * <p>These features never perform a vanilla block interaction, so the server does no vetting on
 * their behalf: without an explicit gate, a spectator or adventure-mode player can rewrite
 * frequencies and relocate links, and protection mods never see an event to cancel. Each test
 * below is a negative case — the action must be a no-op — paired with a positive control proving
 * the same payload does work for a normal player, so a test cannot pass merely because the
 * payload was broken.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkPermissionGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    private static LinkBehaviour behaviourAt(GameTestHelper helper, BlockPos absPos) {
        return com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour
            .get(helper.getLevel(), absPos, LinkBehaviour.TYPE);
    }

    // ==================== Spectator ====================

    @GameTest(template = TEMPLATE)
    public static void spectatorCannotSetFrequency(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SPECTATOR);
                helper.assertTrue(player.isSpectator(), "precondition: player is a spectator");

                LinkBehaviour behaviour = behaviourAt(helper, absPos);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));

                helper.assertTrue(FrequencyHelper.getFrequencyItem(behaviour, 0).isEmpty(),
                    "a spectator must not be able to set a frequency");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void spectatorCannotToggleMode(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SPECTATOR);

                var before = helper.getLevel().getBlockState(absPos).getValue(
                    com.simibubi.create.content.redstone.link.RedstoneLinkBlock.RECEIVER);

                RedstoneLinkModeTogglePayload.handleServer(
                    new RedstoneLinkModeTogglePayload(absPos), new FakePayloadContext(player));

                var after = helper.getLevel().getBlockState(absPos).getValue(
                    com.simibubi.create.content.redstone.link.RedstoneLinkBlock.RECEIVER);

                helper.assertTrue(before == after,
                    "a spectator must not be able to toggle the link mode");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void spectatorCannotMoveLink(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        BlockPos target = new BlockPos(6, 1, 6);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(target);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SPECTATOR);

                RedstoneLinkMovePayload.handleServer(
                    new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                    new FakePayloadContext(player));

                helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
                helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), target);
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void spectatorCannotWritePresets(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SPECTATOR);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(0, 0, redstone()),
                    new FakePayloadContext(player));

                helper.assertTrue(FrequencyPresetData.get(player).getStack(0, 0).isEmpty(),
                    "a spectator must not be able to write preset data");
            })
            .thenSucceed();
    }

    // ==================== Adventure mode ====================

    @GameTest(template = TEMPLATE)
    public static void adventurePlayerCannotSetFrequency(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.ADVENTURE);
                helper.assertTrue(!player.mayBuild(), "precondition: adventure player cannot build");

                LinkBehaviour behaviour = behaviourAt(helper, absPos);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));

                helper.assertTrue(FrequencyHelper.getFrequencyItem(behaviour, 0).isEmpty(),
                    "an adventure-mode player must not be able to set a frequency");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void adventurePlayerCannotMoveLink(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        BlockPos target = new BlockPos(6, 1, 6);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(target);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.ADVENTURE);

                RedstoneLinkMovePayload.handleServer(
                    new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                    new FakePayloadContext(player));

                helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
                helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), target);
            })
            .thenSucceed();
    }

    // ==================== Positive controls ====================

    /**
     * The same payload the spectator test blocks must still work for a normal player, otherwise
     * the negative tests could pass simply because the payload does nothing for anyone.
     */
    @GameTest(template = TEMPLATE)
    public static void survivalPlayerCanStillSetFrequency(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);
                helper.assertTrue(player.mayBuild(), "precondition: survival player can build");

                LinkBehaviour behaviour = behaviourAt(helper, absPos);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                RedstoneLinkFrequencyPayload.handleServer(
                    new RedstoneLinkFrequencyPayload(absPos, redstone(), 0),
                    new FakePayloadContext(player));

                helper.assertTrue(ItemStack.matches(redstone(), FrequencyHelper.getFrequencyItem(behaviour, 0)),
                    "a survival player must still be able to set a frequency");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void survivalPlayerCanStillWritePresets(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                PresetSlotUpdatePayload.handleServer(
                    new PresetSlotUpdatePayload(0, 0, redstone()),
                    new FakePayloadContext(player));

                helper.assertTrue(ItemStack.matches(redstone(), FrequencyPresetData.get(player).getStack(0, 0)),
                    "a survival player must still be able to write preset data");
            })
            .thenSucceed();
    }

    /**
     * The guard's world-permission half ({@code Level#mayInteract}) cannot be exercised positively
     * in a gametest level — there is no spawn protection to deny. What is asserted is that a
     * normal player on a loaded block is <em>allowed</em>, so the guard is not accidentally
     * rejecting everyone, and that permission is per-block rather than global.
     */
    @GameTest(template = TEMPLATE)
    public static void guardAllowsNormalPlayerOnLoadedBlock(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                helper.assertTrue(PayloadGuards.withinReach(player, absPos),
                    "standing on the block must be within reach");
                helper.assertTrue(PayloadGuards.canEdit(player, absPos),
                    "a normal player must be allowed to edit a loaded, unprotected position");
                helper.assertTrue(PayloadGuards.notSpectator(player),
                    "a survival player is not a spectator");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardRejectsDistantPositions(GameTestHelper helper) {
        helper.setBlock(LINK_POS, Blocks.STONE);

        helper.startSequence()
            .thenIdle(1)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                // Ten blocks away is outside the 8-block reach.
                player.setPos(absPos.getX() + 10.0, absPos.getY(), absPos.getZ());
                helper.assertTrue(!PayloadGuards
                        .withinReach(player, absPos),
                    "a position 10 blocks away must be out of reach");

                player.setPos(absPos.getX() + 0.5, absPos.getY() + 0.5, absPos.getZ() + 0.5);
                helper.assertTrue(PayloadGuards
                        .withinReach(player, absPos),
                    "standing on the block must be in reach");
            })
            .thenSucceed();
    }
}