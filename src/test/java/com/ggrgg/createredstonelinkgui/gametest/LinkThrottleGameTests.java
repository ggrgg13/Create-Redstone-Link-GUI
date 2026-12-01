package com.ggrgg.createredstonelinkgui.gametest;

import java.util.UUID;

import com.ggrgg.createredstonelinkgui.common.network.PacketThrottle;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Covers the per-connection packet limit (ROADMAP REL-05).
 *
 * <p>Not a security control. A preset-slot update writes an attachment and echoes the whole preset
 * set back, so a client in a loop makes the server do that work as fast as the link allows. These
 * tests pin the property that matters: legitimate bursts pass, a flood does not.
 *
 * <p>Timestamps are injected rather than measured, so both outcomes are deterministic. An earlier
 * revision of the throttle used a fixed minimum interval instead; the existing preset-slot tests
 * failed immediately, because one legitimate action can emit two packets in the same tick. That is
 * why the burst allowance is exercised here explicitly.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class LinkThrottleGameTests {

    private static final String TEMPLATE = "empty";
    /** Fixed base timestamp - any value works, it just must not be wall-clock. */
    private static final long T0 = 1_000_000L;

    private static ServerPlayer player(GameTestHelper helper, BlockPos pos) {
        ServerPlayer player = TestPlayers.creativePlayerAt(helper, pos);
        PacketThrottle.forget(player.getUUID());
        return player;
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public void aLegitimateBurstPasses(GameTestHelper helper) {
        ServerPlayer player = player(helper, new BlockPos(1, 1, 1));

        // A paste writes both slots in one action; both must get through.
        helper.assertTrue(PacketThrottle.allow(player, T0), "first packet of a burst");
        helper.assertTrue(PacketThrottle.allow(player, T0), "second packet of the same burst");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public void theAllowanceIsFinite(GameTestHelper helper) {
        ServerPlayer player = player(helper, new BlockPos(1, 1, 1));

        for (int i = 0; i < PacketThrottle.MAX_PER_WINDOW; i++) {
            helper.assertTrue(PacketThrottle.allow(player, T0), "packet " + i + " is within the allowance");
        }
        helper.assertFalse(PacketThrottle.allow(player, T0),
            "the packet after the allowance must be dropped");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public void theAllowanceResetsEachWindow(GameTestHelper helper) {
        ServerPlayer player = player(helper, new BlockPos(1, 1, 1));

        for (int i = 0; i < PacketThrottle.MAX_PER_WINDOW; i++) {
            PacketThrottle.allow(player, T0);
        }
        helper.assertFalse(PacketThrottle.allow(player, T0), "exhausted inside the first window");
        helper.assertTrue(PacketThrottle.allow(player, T0 + 1000L),
            "a new window starts with a full allowance - a limit that never resets would lock the player out");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public void throttlingIsPerPlayerNotGlobal(GameTestHelper helper) {
        ServerPlayer first = player(helper, new BlockPos(1, 1, 1));
        ServerPlayer second = player(helper, new BlockPos(3, 1, 3));

        for (int i = 0; i < PacketThrottle.MAX_PER_WINDOW; i++) {
            PacketThrottle.allow(first, T0);
        }
        helper.assertFalse(PacketThrottle.allow(first, T0), "first player is throttled");
        helper.assertTrue(PacketThrottle.allow(second, T0),
            "one player being throttled must not silence another - the map is keyed by UUID");
        helper.succeed();
    }

    @GameTest(template = TEMPLATE, timeoutTicks = 100)
    public void forgettingAPlayerResetsTheirWindow(GameTestHelper helper) {
        ServerPlayer player = player(helper, new BlockPos(1, 1, 1));
        UUID id = player.getUUID();

        for (int i = 0; i < PacketThrottle.MAX_PER_WINDOW; i++) {
            PacketThrottle.allow(player, T0);
        }
        helper.assertFalse(PacketThrottle.allow(player, T0), "exhausted");

        PacketThrottle.forget(id);
        helper.assertTrue(PacketThrottle.allow(player, T0),
            "logout must drop the entry, so a rejoin starts with a clean allowance");

        PacketThrottle.forget(id);
        helper.succeed();
    }
}