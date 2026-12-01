package com.ggrgg.createredstonelinkgui.gametest;

import java.util.UUID;

import com.mojang.authlib.GameProfile;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;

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
 * player with a level, a position, an inventory and — for game-mode changes — a connection.
 */
final class TestPlayers {

    private TestPlayers() {
    }

    /**
     * A server-side player standing on {@code absPos}, not registered with the player list, but
     * wired to a throwaway in-memory connection.
     *
     * <p>The connection matters: several vanilla paths use it unconditionally.
     * {@code ServerPlayer#setGameMode} sends a game-event packet, and
     * {@code ServerPlayerGameMode#changeGameModeForPlayer} builds a player-info packet whose
     * entries read {@code player.connection.latency()}. Without a connection both throw
     * {@code NullPointerException}, which is why changing game mode through the field alone is not
     * an option either.
     */
    static ServerPlayer serverPlayerAt(GameTestHelper helper, BlockPos absPos) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "test-mock-player");
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);

        ServerPlayer player = new ServerPlayer(server, level, profile, cookie.clientInformation());

        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        // The channel keeps the connection alive and swallows everything sent to the client.
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(server, connection, player, cookie);

        player.setPos(absPos.getX() + 0.5, absPos.getY() + 0.5, absPos.getZ() + 0.5);
        return player;
    }

    /** A player in the given game mode, positioned on {@code absPos}. */
    static ServerPlayer playerAt(GameTestHelper helper, BlockPos absPos, GameType gameType) {
        ServerPlayer player = serverPlayerAt(helper, absPos);
        player.setGameMode(gameType);
        return player;
    }

    /** Creative player — needed to exercise the vanilla creative middle-click path. */
    static ServerPlayer creativePlayerAt(GameTestHelper helper, BlockPos absPos) {
        return playerAt(helper, absPos, GameType.CREATIVE);
    }
}