package com.ggrgg.createredstonelinkgui.common.network;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * Permission gate shared by every client-&gt;server payload handler.
 *
 * <p>Because these features never perform a vanilla block interaction, none of the usual
 * server-side vetting happens for free: a spectator, an adventure-mode player, or a player
 * inside a spawn-protected region can ask this mod to rewrite a link's state, and without an
 * explicit check the request is honoured. Protection mods that hook
 * {@code BlockEvent.BreakEvent} / {@code PlayerInteractEvent} also never get a chance to veto,
 * since no such event is fired.
 *
 * <p>Every {@code handleServer} must therefore call {@link #withinReach} and {@link #canEdit}
 * for the block it acts on, before touching anything. {@link #notSpectator} is the variant for
 * handlers that only mutate the sending player's own data.
 *
 * <p>This is not a substitute for {@code SEC-02}: the move path still needs its own decision
 * about protection mods, because there is no vanilla event that a protection mod could cancel.
 */
public final class PayloadGuards {

    /**
     * Maximum distance a payload may act from, squared — 8 blocks, matching the reach the GUI
     * already assumes. Payloads arrive from the client, so this is the only thing stopping a
     * modified client from editing links across the world.
     */
    public static final double MAX_INTERACT_DISTANCE_SQR = 64.0;

    private PayloadGuards() {
    }

    /**
     * @return true if {@code player} is close enough to act on {@code pos}. Kept as a named
     *         constant-bearing method rather than an inline literal so every handler rejects at
     *         exactly the same distance.
     */
    public static boolean withinReach(Player player, BlockPos pos) {
        return player.distanceToSqr(pos.getX(), pos.getY(), pos.getZ()) <= MAX_INTERACT_DISTANCE_SQR;
    }

    /**
     * @return true if {@code player} may modify the block at {@code pos}. Covers the three gaps
     *         the handlers previously had: spectators, players whose build ability is off
     *         (adventure mode), and regions where the level denies interaction (spawn protection,
     *         and any mod implementing it through {@code Level#mayInteract}).
     */
    public static boolean canEdit(Player player, BlockPos pos) {
        if (player.isSpectator()) {
            return false;
        }
        if (!player.mayBuild()) {
            return false;
        }
        Level level = player.level();
        if (!level.isLoaded(pos)) {
            return false;
        }
        return level.mayInteract(player, pos);
    }

    /**
     * Convenience for handlers that act on a single block: in reach and permitted.
     */
    public static boolean canActOn(Player player, BlockPos pos) {
        return withinReach(player, pos) && canEdit(player, pos);
    }

    /**
     * Gate for handlers that only write the sending player's own attachment and never touch a
     * block. Distance and world permissions do not apply, but a spectator must not be able to
     * mutate server-side data at all.
     */
    public static boolean notSpectator(Player player) {
        return !player.isSpectator();
    }
}