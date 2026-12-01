package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.menu.RedstoneLinkMenu;
import com.simibubi.create.AllBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Headless coverage for the slot state machine in {@link RedstoneLinkMenu}, driven by calling
 * {@link net.minecraft.world.inventory.AbstractContainerMenu#clicked} on a real menu bound to a
 * real Create redstone link — no client, no screen, no rendering.
 *
 * <p>This is the automated counterpart of {@code TestProcedure.md} sections B, C, D and L. Those
 * rows describe clicking a GUI, but almost every defect they catch lives in menu logic that is
 * identical on both sides, so they can be asserted here instead of by hand.
 *
 * <p>The {@code empty} structure is a blank 16x4x16 air box; blocks are placed by the tests
 * themselves. A redstone link only gains its {@code LinkBehaviour} on its first tick
 * ({@code RedstoneLinkBlockEntity#tick} creates it when the transmitter flag first disagrees),
 * hence the {@code thenIdle} before touching the menu.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkMenuGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    private static ItemStack stone() {
        return new ItemStack(Items.STONE);
    }

    /**
     * Spawns a mock server player standing on the link, so distance checks pass.
     * See {@link TestPlayers} for why the player is built by hand instead of via
     * {@code GameTestHelper#makeMockServerPlayerInLevel}.
     */
    private static ServerPlayer playerAt(GameTestHelper helper, BlockPos absPos) {
        return TestPlayers.serverPlayerAt(helper, absPos);
    }

    private static RedstoneLinkMenu menuAt(GameTestHelper helper, ServerPlayer player, BlockPos absPos) {
        return new RedstoneLinkMenu(1, player.getInventory(), absPos);
    }

    // ==================== Frequency slots (TestProcedure B) ====================

    @GameTest(template = TEMPLATE)
    public static void frequencySlotClickWritesTheLink(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                helper.assertTrue(menu.getBehaviourTyped() != null,
                    "LinkBehaviour not resolved — the link did not tick, or Create changed its init");

                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);

                helper.assertTrue(ItemStack.matches(redstone(), menu.getSlot(0).getItem()),
                    "first frequency slot should hold the clicked item");
                helper.assertTrue(menu.getSlot(1).getItem().isEmpty(),
                    "second frequency slot must not be touched by a click on the first");
                helper.assertTrue(ItemStack.matches(redstone(),
                        FrequencyHelper.getFrequencyItem(menu.getBehaviourTyped(), 0)),
                    "the write must reach LinkBehaviour, not just the slot's rendered value");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void frequencySlotsAreIndependent(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);
                menu.setCarried(stone());
                menu.clicked(1, 0, ClickType.PICKUP, player);

                helper.assertTrue(ItemStack.matches(redstone(), menu.getSlot(0).getItem()),
                    "slot 0 lost its item (TestProcedure L2/L3: no cross-contamination)");
                helper.assertTrue(ItemStack.matches(stone(), menu.getSlot(1).getItem()),
                    "slot 1 did not receive its own item");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void throwClearsFrequencySlot(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);
                helper.assertTrue(!menu.getSlot(0).getItem().isEmpty(), "precondition: slot 0 filled");

                menu.clicked(0, 0, ClickType.THROW, player);
                helper.assertTrue(menu.getSlot(0).getItem().isEmpty(),
                    "Q (THROW) must clear the frequency slot");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void emptyHandClickClearsFrequencySlot(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);
                helper.assertTrue(!menu.getSlot(0).getItem().isEmpty(), "precondition: slot 0 filled");

                menu.setCarried(ItemStack.EMPTY);
                menu.clicked(0, 0, ClickType.PICKUP, player);
                helper.assertTrue(menu.getSlot(0).getItem().isEmpty(),
                    "clicking with an empty hand must clear the slot");
            })
            .thenSucceed();
    }

    /**
     * TestProcedure B5-B8: QUICK_MOVE, SWAP, DOUBLE_CLICK and CLONE must leave the ghost slot
     * alone. These fall through to {@code super.clicked}, which is safe only because
     * {@code GhostRecipeSlot.mayPlace} and {@code mayPickup} both return false — so this test is
     * what protects that invariant.
     */
    @GameTest(template = TEMPLATE)
    public static void otherClickTypesDoNotTouchFrequencySlots(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                for (ClickType type : new ClickType[] {
                        ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.PICKUP_ALL }) {
                    menu.setCarried(redstone());
                    menu.clicked(0, 0, type, player);

                    helper.assertTrue(menu.getSlot(0).getItem().isEmpty(),
                        type + " must not place an item in a frequency slot");
                    helper.assertTrue(ItemStack.matches(redstone(), menu.getCarried()),
                        type + " must not consume or alter the carried stack");
                }
            })
            .thenSucceed();
    }

    /**
     * TestProcedure B8: creative middle-click (CLONE) must do nothing on a ghost slot.
     *
     * <p>Vanilla {@code AbstractContainerMenu#clicked} handles CLONE <em>without</em> consulting
     * {@code mayPickup}, so with an empty cursor it copies the slot's item onto the cursor at full
     * stack size. On a display-only frequency slot that hands the player a phantom item they may
     * not own — hence the explicit rejection in {@code AbstractLinkMenu#clicked}.
     */
    @GameTest(template = TEMPLATE)
    public static void creativeMiddleClickDoesNotCloneGhostItems(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.creativePlayerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                helper.assertTrue(player.hasInfiniteMaterials(),
                    "precondition: the CLONE path only runs for creative players");

                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);
                helper.assertTrue(!menu.getSlot(0).getItem().isEmpty(), "precondition: slot 0 filled");

                menu.setCarried(ItemStack.EMPTY);
                menu.clicked(0, 0, ClickType.CLONE, player);

                helper.assertTrue(menu.getCarried().isEmpty(),
                    "middle-click must not put a phantom copy of the frequency item on the cursor");
                helper.assertTrue(ItemStack.matches(redstone(), menu.getSlot(0).getItem()),
                    "middle-click must leave the frequency slot unchanged");

                // Preset slots share the same ghost-slot contract.
                menu.setCarried(stone());
                menu.clicked(2, 0, ClickType.PICKUP, player);
                menu.setCarried(ItemStack.EMPTY);
                menu.clicked(2, 0, ClickType.CLONE, player);

                helper.assertTrue(menu.getCarried().isEmpty(),
                    "middle-click must not clone from a preset slot either");
            })
            .thenSucceed();
    }

    // ==================== Preset slots (TestProcedure C) ====================

    /**
     * Server-side menu clicks on preset slots must NOT write the player attachment: the client is
     * authoritative for the ghost-slot edit and reports it through
     * {@code PresetSlotUpdatePayload}. Asserting this locks in the design so a well-meaning
     * "just write it here too" change cannot double-write or bypass the payload validation.
     */
    @GameTest(template = TEMPLATE)
    public static void presetSlotClickDoesNotWriteAttachmentOnServer(GameTestHelper helper) {
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                menu.setCarried(stone());
                menu.clicked(2, 0, ClickType.PICKUP, player);   // preset row 0, slot 0

                var data = menu.getPresetData();
                helper.assertTrue(data.getStack(0, 0).isEmpty(),
                    "server-side preset clicks must go through PresetSlotUpdatePayload, not write directly");
            })
            .thenSucceed();
    }

    // ==================== Non-link blocks ====================

    /**
     * Opening the menu on a block that is not a redstone link must degrade quietly: a null
     * behaviour, empty slots, and no exception. Guards the constructor's block-state reads.
     */
    @GameTest(template = TEMPLATE)
    public static void menuOnNonLinkBlockHasNoBehaviour(GameTestHelper helper) {
        helper.setBlock(LINK_POS, Blocks.STONE);

        helper.startSequence()
            .thenIdle(1)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = playerAt(helper, absPos);
                RedstoneLinkMenu menu = menuAt(helper, player, absPos);

                helper.assertTrue(menu.getBehaviourTyped() == null,
                    "a stone block has no LinkBehaviour");
                helper.assertTrue(!menu.isRedstoneLink(), "isRedstoneLink must be false for stone");
                helper.assertTrue(menu.getSlot(0).getItem().isEmpty(),
                    "frequency slots read EMPTY when the behaviour is absent");

                // Clicking must not throw even with no behaviour behind the slot.
                menu.setCarried(redstone());
                menu.clicked(0, 0, ClickType.PICKUP, player);
            })
            .thenSucceed();
    }
}