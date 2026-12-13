package com.ggrgg.createredstonelinkgui.gametest;

import java.util.List;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;
import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.network.OpenSymbolPickerPayload;
import com.ggrgg.createredstonelinkgui.common.network.SymbolTarget;
import com.ggrgg.createredstonelinkgui.common.network.SymbolTargets;
import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyCompat;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import maze.frequency.world.inventory.SymbolSwapMenu;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * End-to-end coverage for the Frequency Create compat (CMP-01): their symbol menu, our write target.
 *
 * <p>The interesting assertion is the last one in {@code pickRoutesIntoTheLink}: their
 * {@code swapSymbol} normally rewrites the held inventory item, and this compat's whole reason to
 * exist is that it writes the link's frequency instead. If the override ever stops binding, the
 * pick lands in the inventory and that assertion fails.
 *
 * <p>No-ops when Frequency Create is absent, like the other optional-mod audits, so CI stays green.
 * Reproduce locally with {@code scripts/fetch-test-mods.ps1} (adds it to {@code run/mods}).
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class FrequencySymbolGameTests {

    private static final String TEMPLATE = "empty";
    private static final BlockPos LINK_POS = new BlockPos(2, 1, 2);

    private static boolean absent(GameTestHelper helper, String what) {
        if (FrequencyCompat.isAvailable()) {
            return false;
        }
        CreateRedstoneLinkGUI.LOGGER.info("[CMP-01] frequency absent/unsupported ({}); {} skipped",
            FrequencyCompat.describeState(), what);
        helper.succeed();
        return true;
    }

    /** Index of {@code stack} in a list, by content: {@code ItemStack.equals} is identity. */
    private static int indexOf(List<ItemStack> stacks, ItemStack wanted) {
        for (int i = 0; i < stacks.size(); i++) {
            if (ItemStack.isSameItemSameComponents(stacks.get(i), wanted)) {
                return i;
            }
        }
        return -1;
    }

    @GameTest(template = TEMPLATE)
    public static void symbolDetectionCoversEveryTier(GameTestHelper helper) {
        if (absent(helper, "symbol detection")) {
            return;
        }

        List<ItemStack> selectable = FrequencyCompat.selectableSymbols();
        helper.assertTrue(!selectable.isEmpty(), "no selectable symbols resolved from Frequency Create");
        for (ItemStack stack : selectable) {
            helper.assertTrue(FrequencyCompat.isSymbol(stack),
                "a symbol from their own list was not detected: " + stack);
        }

        for (int tier = 0; tier < 4; tier++) {
            List<ItemStack> tierSymbols = FrequencyCompat.symbols(tier);
            helper.assertTrue(!tierSymbols.isEmpty(), "tier " + tier + " resolved no symbols");
            helper.assertTrue(FrequencyCompat.tierOf(tierSymbols.get(0)) == tier,
                "tier " + tier + " symbol reported tier " + FrequencyCompat.tierOf(tierSymbols.get(0)));
        }

        helper.assertTrue(!FrequencyCompat.isSymbol(new ItemStack(Items.REDSTONE)),
            "a vanilla item must not be treated as a Frequency Create symbol");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE)
    public static void pickRoutesIntoTheLinkNotTheInventory(GameTestHelper helper) {
        if (absent(helper, "picker routing")) {
            return;
        }
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.serverPlayerAt(helper, absPos);
                LinkBehaviour behaviour = BlockEntityBehaviour.get(
                    player.level(), absPos, LinkBehaviour.TYPE);
                helper.assertTrue(behaviour != null, "LinkBehaviour not resolved on the placed link");

                // Hold an andesite symbol: the tier default comes from the held item, mirroring
                // their own interaction (their menu is opened from Item#use on the held stack).
                ItemStack heldSymbol = FrequencyCompat.symbols(1).get(0);
                player.getInventory().setItem(player.getInventory().selected, heldSymbol.copy());

                // Build the menu the payload would open. Opening it for real is not possible here:
                // a fixture player has no negotiated payload set, so NeoForge refuses to send the
                // open-screen payload. The payload's own guard path is covered by the spectator
                // test below, and the packet send is vanilla.
                OpenSymbolPickerPayload request =
                    new OpenSymbolPickerPayload(absPos, OpenSymbolPickerPayload.KIND_LINK, 0, 0, false, "");
                SymbolTarget target = SymbolTargets.create(player, request);
                helper.assertTrue(target != null, "no symbol target resolved for a link slot");

                Object opened = FrequencyCompat.createPickerMenu(player, target, target.current());
                helper.assertTrue(opened instanceof SymbolSwapMenu,
                    "their symbol menu was not built (gate: " + FrequencyCompat.describeState() + ")");

                SymbolSwapMenu menu = (SymbolSwapMenu) opened;
                helper.assertTrue(!menu.getHeldItem().isEmpty(),
                    "their client-side menu constructor rejects an empty stack, so the menu must"
                        + " carry a non-empty stand-in for an empty slot");
                ItemStack wanted = FrequencyCompat.symbols(1).get(3);
                int index = indexOf(menu.getAvailableSymbols(), wanted);
                helper.assertTrue(index >= 0,
                    "the held symbol's tier was not honoured: the menu does not list andesite symbols");

                menu.swapSymbol(index);

                helper.assertTrue(
                    ItemStack.isSameItemSameComponents(wanted, FrequencyHelper.getFrequencyItem(behaviour, 0)),
                    "the pick did not reach the link's first frequency");
                helper.assertTrue(FrequencyHelper.getFrequencyItem(behaviour, 1).isEmpty(),
                    "writing slot 0 must not touch slot 1");
                // Their own implementation would have rewritten the held item instead; ours must not.
                helper.assertTrue(
                    ItemStack.isSameItemSameComponents(heldSymbol, player.getInventory().getSelected()),
                    "the pick must not rewrite the held inventory item");
            })
            .thenSucceed();
    }

    @GameTest(template = TEMPLATE)
    public static void spectatorIsNotGivenThePicker(GameTestHelper helper) {
        if (absent(helper, "spectator refusal")) {
            return;
        }
        helper.setBlock(LINK_POS, AllBlocks.REDSTONE_LINK.get());

        helper.startSequence()
            .thenIdle(2)
            .thenExecute(() -> {
                BlockPos absPos = helper.absolutePos(LINK_POS);
                ServerPlayer player = TestPlayers.playerAt(helper, absPos, GameType.SPECTATOR);

                OpenSymbolPickerPayload.handleServer(
                    new OpenSymbolPickerPayload(absPos, OpenSymbolPickerPayload.KIND_LINK, 0, 0, false, ""),
                    new FakePayloadContext(player));

                helper.assertTrue(!(player.containerMenu instanceof SymbolSwapMenu),
                    "a spectator must not be given the symbol picker");
            })
            .thenSucceed();
    }
}
