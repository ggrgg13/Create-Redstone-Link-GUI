package com.ggrgg.createredstonelinkgui.gametest;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;

/**
 * Player fixtures for gametests.
 *
 * <p>{@code GameTestHelper#makeMockServerPlayerInLevel} cannot be used in this project. It
 * registers the player through {@code PlayerList#placeNewPlayer}, which fires
 * {@code PlayerLoggedInEvent}; Create hooks that event in {@code GlobalRailwayManager#playerLogin}
 * and immediately tries to push {@code create:sync_edge_group} to the client, which throws
 * <em>"Payload create:sync_edge_group may not be sent to the client!"</em> and takes the whole
 * server down before the test body runs.
 *
 * <p>So the player is constructed directly and never joins: the handlers under test only need a
 * player with a level, a position and an inventory.
 */
final class TestPlayers {

    private TestPlayers() {
    }

    /** A server-side player standing on {@code absPos}, not registered with the player list. */
    static ServerPlayer serverPlayerAt(GameTestHelper helper, BlockPos absPos) {
        ServerLevel level = helper.getLevel();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "test-mock-player");
        ServerPlayer player = new ServerPlayer(
            level.getServer(), level, profile,
            CommonListenerCookie.createInitial(profile, false).clientInformation());
        player.setPos(absPos.getX() + 0.5, absPos.getY() + 0.5, absPos.getZ() + 0.5);
        return player;
    }

    /**
     * Same player, but with creative item abilities. Needed to exercise the vanilla creative
     * middle-click path, which only runs when {@code player.hasInfiniteMaterials()}.
     */
    static ServerPlayer creativePlayerAt(GameTestHelper helper, BlockPos absPos) {
        ServerPlayer player = serverPlayerAt(helper, absPos);
        player.getAbilities().instabuild = true;
        player.onUpdateAbilities();
        return player;
    }
}