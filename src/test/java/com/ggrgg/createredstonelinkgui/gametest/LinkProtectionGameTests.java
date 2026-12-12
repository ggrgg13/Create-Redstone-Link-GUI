package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.common.network.PayloadGuards;
import com.ggrgg.createredstonelinkgui.common.network.RedstoneLinkMovePayload;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Claim and protection-mod permission coverage (ROADMAP SEC-02).
 *
 * <p>Vanilla's {@code Level#mayInteract} only covers spawn protection and the world border
 * ({@code ServerLevel#mayInteract}), so {@link PayloadGuards#canEdit} alone lets a player who may
 * not build in someone else's claim rewrite a link. Protection mods veto by cancelling events, and
 * this mod performs no vanilla interaction — so the guard posts the events a real break and a real
 * placement would fire, and honours cancellation.
 *
 * <p>Each test installs a listener that cancels exactly one event at exactly one position, the way
 * a claim mod would. Both the guard and the end-to-end payload path are covered, and a positive
 * control proves the guard does not simply reject everything.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkProtectionGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);
    private static final BlockPos TARGET_POS = new BlockPos(6, 1, 6);

    /**
     * Stands in for a claim mod: cancels the event for one position, and only while armed.
     *
     * <p>Registered per test and unregistered in a {@code finally}, so a failure cannot leak a
     * veto into another test.
     */
    private static final class ProtectionModStub {

        private BlockPos denyBreak;
        private BlockPos denyPlace;

        @SubscribeEvent
        public void onBreak(BlockEvent.BreakEvent event) {
            if (this.denyBreak != null && this.denyBreak.equals(event.getPos())) {
                event.setCanceled(true);
            }
        }

        @SubscribeEvent
        public void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (this.denyPlace != null && this.denyPlace.equals(event.getPos())) {
                event.setCanceled(true);
            }
        }
    }

    // ==================== Guard level ====================

    @GameTest(template = TEMPLATE)
    public static void guardRejectsAChangeWhenAProtectionModCancelsTheBreak(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                ProtectionModStub stub = new ProtectionModStub();
                stub.denyBreak = absPos;
                NeoForge.EVENT_BUS.register(stub);
                try {
                    helper.assertFalse(PayloadGuards.canModifyBlock(player, absPos),
                        "a cancelled BreakEvent must deny the edit - this is the only chance a claim mod gets");
                } finally {
                    NeoForge.EVENT_BUS.unregister(stub);
                }
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void guardRejectsAPlacementWhenAProtectionModCancelsIt(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        // RedstoneLinkBlock#canSurvive needs a non-replaceable neighbour opposite FACING, so a
        // floating target would make every move fail for an unrelated reason — and the negative
        // tests below would then pass without proving anything.
        helper.setBlock(TARGET_POS.below(), Blocks.STONE);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(TARGET_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SURVIVAL);

                ProtectionModStub stub = new ProtectionModStub();
                stub.denyPlace = absTarget;
                NeoForge.EVENT_BUS.register(stub);
                try {
                    helper.assertFalse(PayloadGuards.canPlaceBlock(player, absTarget, Direction.UP),
                        "a cancelled EntityPlaceEvent must deny the placement");
                } finally {
                    NeoForge.EVENT_BUS.unregister(stub);
                }
            })
            .thenSucceed();
    }

    /**
     * Positive control. Without it, a guard that returned {@code false} unconditionally would
     * satisfy every negative test above.
     */
    @GameTest(template = TEMPLATE)
    public static void guardAllowsTheEditWhenNoProtectionModObjects(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SURVIVAL);

                helper.assertTrue(PayloadGuards.canModifyBlock(player, absPos),
                    "with nothing listening, a survival player on the block must be allowed");
            })
            .thenSucceed();
    }

    // ==================== End-to-end payloads ====================

    @GameTest(template = TEMPLATE)
    public static void moveIsRefusedWhenTheSourceBreakIsVetoed(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        // RedstoneLinkBlock#canSurvive needs a non-replaceable neighbour opposite FACING, so a
        // floating target would make every move fail for an unrelated reason — and the negative
        // tests below would then pass without proving anything.
        helper.setBlock(TARGET_POS.below(), Blocks.STONE);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(TARGET_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SURVIVAL);

                ProtectionModStub stub = new ProtectionModStub();
                stub.denyBreak = absSource;
                NeoForge.EVENT_BUS.register(stub);
                try {
                    RedstoneLinkMovePayload.handleServer(
                        new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                        new FakePayloadContext(player));

                    helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
                    helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), TARGET_POS);
                } finally {
                    NeoForge.EVENT_BUS.unregister(stub);
                }
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void moveIsRefusedWhenTheTargetPlacementIsVetoed(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        // RedstoneLinkBlock#canSurvive needs a non-replaceable neighbour opposite FACING, so a
        // floating target would make every move fail for an unrelated reason — and the negative
        // tests below would then pass without proving anything.
        helper.setBlock(TARGET_POS.below(), Blocks.STONE);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(TARGET_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SURVIVAL);

                ProtectionModStub stub = new ProtectionModStub();
                stub.denyPlace = absTarget;
                NeoForge.EVENT_BUS.register(stub);
                try {
                    RedstoneLinkMovePayload.handleServer(
                        new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                        new FakePayloadContext(player));

                    helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
                    helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), TARGET_POS);
                } finally {
                    NeoForge.EVENT_BUS.unregister(stub);
                }
            })
            .thenSucceed();
    }

    /**
     * Positive control for the two tests above. Without it they are vacuous: a move that never
     * succeeds for an unrelated reason (a target the block cannot survive on, an out-of-range
     * position) also "stays refused" when a protection mod is installed.
     */
    @GameTest(template = TEMPLATE)
    public static void moveSucceedsWithoutAVeto(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());
        helper.setBlock(TARGET_POS.below(), Blocks.STONE);

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absSource = helper.absolutePos(LINK_POS);
                BlockPos absTarget = helper.absolutePos(TARGET_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absSource, GameType.SURVIVAL);

                RedstoneLinkMovePayload.handleServer(
                    new RedstoneLinkMovePayload(absSource, absTarget, Direction.UP),
                    new FakePayloadContext(player));

                helper.assertBlockPresent(AllBlocks.REDSTONE_LINK.get(), TARGET_POS);
                helper.assertBlockNotPresent(AllBlocks.REDSTONE_LINK.get(), LINK_POS);
            })
            .thenSucceed();
    }

    // The menu-open path is asserted at guard level above, not end to end. Opening a menu calls
    // ServerPlayer#openMenu, which sends neoforge:advanced_open_screen — and NeoForge refuses to
    // send a custom payload to a connection that never negotiated it, which a gametest fixture
    // player never has. A regression there would crash the whole batch instead of failing one
    // test, so the assertion stops at the guard the handler calls.
}