package com.ggrgg.createredstonelinkgui.common.network;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.Util;
import net.minecraft.server.level.ServerPlayer;

/**
 * A per-connection rate limit for payloads a client can repeat without bound.
 *
 * <p>Ghost-slot updates are the case: each one writes a player attachment and echoes the whole
 * preset set back (see {@code PresetSlotUpdatePayload#handleServer}), so a client in a loop makes
 * the server do that work — and send that reply — as fast as the link allows. Nothing here is a
 * security hole; it is a cheap way for one client to cost the server real work.
 *
 * <p>A fixed minimum interval was tried first and was wrong: one legitimate action can emit two
 * packets in the same tick (a paste that writes both slots), and the second was dropped. The
 * gametest for clearing a preset slot caught it immediately. A small per-second allowance keeps
 * legitimate bursts and still bounds a flood.
 */
public final class PacketThrottle {

    /** A human clicking ghost slots cannot approach this; a loop cannot stay under it. */
    public static final int MAX_PER_WINDOW = 8;

    private static final long WINDOW_MS = 1000L;

    private static final class Window {
        long startMs;
        int count;
    }

    private static final Map<UUID, Window> WINDOWS = new ConcurrentHashMap<>();

    private PacketThrottle() {
    }

    /** @return true if this packet should be processed. */
    public static boolean allow(ServerPlayer player) {
        return allow(player, Util.getMillis());
    }

    /**
     * Clock-injected form. Tests pass explicit timestamps so that "the window rolled over" and
     * "the allowance is exhausted" are deterministic — sleeping to cross a wall-clock boundary is
     * how flaky suites are born.
     */
    public static boolean allow(ServerPlayer player, long nowMs) {
        Window window = WINDOWS.computeIfAbsent(player.getUUID(), id -> {
            Window fresh = new Window();
            fresh.startMs = nowMs;
            return fresh;
        });
        synchronized (window) {
            if (nowMs - window.startMs >= WINDOW_MS || nowMs < window.startMs) {
                window.startMs = nowMs;
                window.count = 0;
            }
            if (window.count >= MAX_PER_WINDOW) {
                return false;
            }
            window.count++;
            return true;
        }
    }

    /**
     * Forget a player's window. Call on logout — the map is keyed by UUID and would otherwise hold
     * one entry per player who has ever joined.
     */
    public static void forget(UUID playerId) {
        WINDOWS.remove(playerId);
    }

    /** Test hook. */
    public static void clearAll() {
        WINDOWS.clear();
    }
}