package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.Config;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkMovePayload;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.RedstoneLinkBlock;

import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Covers the surface check the move path applies to gauge-attached blocks (ROADMAP BUG-02).
 *
 * <p>The check exists because {@code getValue(FACING)} throws {@code IllegalArgumentException} on
 * a state that does not declare the property, and that read used to happen inside an enqueued
 * payload task — a server-side exception rather than a rejected move. The predicate is asserted
 * directly here because reaching it through {@code RedstoneLinkMovePayload.handleServer} needs a
 * block carrying a {@code FactoryPanelSupportBehaviour} with linked factory panels, which is more
 * Create machinery than the check itself justifies.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkMoveGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);

    @GameTest(template = TEMPLATE)
    public static void sameFaceRejectsStatesWithoutAFacingProperty(GameTestHelper helper) {
        BlockState stone = Blocks.STONE.defaultBlockState();
        BlockState link = AllBlocks.REDSTONE_LINK.get().defaultBlockState();

        // Documents the hazard this predicate exists for: the unguarded read throws on stone.
        boolean threw = false;
        try {
            stone.getValue(BlockStateProperties.FACING);
        } catch (IllegalArgumentException expected) {
            threw = true;
        }
        helper.assertTrue(threw,
            "expected getValue(FACING) on a non-directional state to throw; the guard's premise changed");

        helper.assertTrue(!RedstoneLinkMovePayload.sameFace(stone, stone),
            "a state without FACING cannot prove the surface is unchanged, so the move must be rejected");
        helper.assertTrue(!RedstoneLinkMovePayload.sameFace(link, stone),
            "a mixed pair without FACING on both sides must be rejected");
        helper.assertTrue(!RedstoneLinkMovePayload.sameFace(stone, link),
            "the order must not matter for the rejection");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sameFaceAcceptsAnUnchangedFacing(GameTestHelper helper) {
        RedstoneLinkBlock block = AllBlocks.REDSTONE_LINK.get();
        BlockState north = block.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH);
        BlockState alsoNorth = block.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH);

        helper.assertTrue(RedstoneLinkMovePayload.sameFace(north, alsoNorth),
            "two states facing the same way are the same surface");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void sameFaceRejectsAChangedFacing(GameTestHelper helper) {
        RedstoneLinkBlock block = AllBlocks.REDSTONE_LINK.get();
        BlockState north = block.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH);
        BlockState up = block.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP);

        helper.assertTrue(!RedstoneLinkMovePayload.sameFace(north, up),
            "a gauge-attached block may not move to a different surface");
        helper.succeed();
    }

    /**
     * A redstone link always carries FACING, so the ordinary gauge case keeps working — the guard
     * must not regress the path it was added to protect.
     */
    @GameTest(template = TEMPLATE)
    public static void directionLinksAlwaysHaveFacing(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 1, 1), AllBlocks.REDSTONE_LINK.get());
        BlockState placed = helper.getLevel().getBlockState(helper.absolutePos(new BlockPos(1, 1, 1)));

        helper.assertTrue(placed.hasProperty(BlockStateProperties.FACING),
            "Create's redstone link extends WrenchableDirectionalBlock and must expose FACING");
        helper.succeed();
    }

    /**
     * SEC-02: moving is a server-side block edit that fires no vanilla block event, so protection
     * mods cannot veto it. {@code moveRange = 0} is the documented opt-out and must actually
     * refuse the move rather than merely being described as doing so.
     */
    @GameTest(template = TEMPLATE)
    public static void moveIsRefusedWhenDisabledByConfig(GameTestHelper helper) {
        BlockPos target = new BlockPos(6, 1, 6);
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(target);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SURVIVAL);

                int original = Config.MOVE_RANGE.get();
                try {
                    Config.MOVE_RANGE.set(0);
                    helper.assertTrue(!Config.isMoveEnabled(), "moveRange 0 must report as disabled");

                    RedstoneLinkMovePayload.handleServer(
                        new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                        new FakePayloadContext(player));

                    helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
                    helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), target);
                } finally {
                    Config.MOVE_RANGE.set(original);
                }
            })
            .thenSucceed();
    }
}