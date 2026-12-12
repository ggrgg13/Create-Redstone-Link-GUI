package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.SableHelper;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Permission gate shared by every client-&gt;server payload handler.
 *
 * <p>These features never perform a vanilla block interaction, so none of the usual server-side
 * vetting happens for free: a spectator, an adventure-mode player, or a player inside a protected
 * region can ask this mod to rewrite a link's state. Every {@code handleServer} must therefore
 * call one of the guards here before touching anything.
 *
 * <p><b>Vanilla state is not enough on its own.</b> {@link #canEdit} only reaches
 * {@code Level#mayInteract}, and in vanilla that is <em>spawn protection and the world border,
 * nothing else</em> ({@code ServerLevel#mayInteract}). It knows nothing about claim or
 * protection mods, because those are not vanilla. So {@link #canEdit} is necessary but not
 * sufficient: a player who may not build in someone else's claim still passes it.
 *
 * <p><b>Mod-visible events are the answer.</b> Protection mods veto by cancelling events, so
 * {@link #canModifyBlock} and {@link #canPlaceBlock} post the events that a destructive edit
 * would fire — {@code BlockEvent.BreakEvent} and {@code BlockEvent.EntityPlaceEvent} — and let a
 * listener refuse. This is the pattern Create itself uses to ask "may this player modify this
 * block" before wrenching or removing a factory panel ({@code IWrenchable#onSneakWrenched},
 * {@code FactoryPanelBlock#onBlockEntityUse}), so protection mods already handle it.
 *
 * <p><b>Do not post {@code PlayerInteractEvent.RightClickBlock} as a probe.</b> Create's own
 * interact handlers <em>act</em> on that event (rotating blocks for a held wrench, copying
 * clipboard settings), so posting it speculatively performs the interaction instead of asking
 * about it. Break and place events are safe to post because their listeners only veto.
 *
 * <p>Reach is deliberately separate from permission: a move may target a position up to the
 * configured {@code moveRange} (24 by default) away, which is beyond {@link #withinReach}, so
 * callers keep their own distance check and these guards do not impose one.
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
     *
     * <p>Goes through {@link SableHelper} because the player and the link can be in different
     * coordinate spaces — a player standing in the world reaching a link on a ship, or two
     * adjacent ships — where a plain {@code distanceToSqr} measures the ~20.5M-block plot gap
     * instead of the arm's length between them, and fails closed.
     *
     * <p>The reference point is the block <em>corner</em> ({@code Vec3.atLowerCornerOf}), exactly
     * as {@code Entity#distanceToSqr(BlockPos)} measured it, and the comparison stays inclusive.
     * Centre coordinates would shift the threshold by up to ~0.87 blocks.
     */
    public static boolean withinReach(Player player, BlockPos pos) {
        return SableHelper.distanceSquared(player.level(), player.position(), Vec3.atLowerCornerOf(pos))
            <= MAX_INTERACT_DISTANCE_SQR;
    }

    /**
     * Vanilla-only permission: spectators, players whose build ability is off (adventure mode),
     * unloaded positions, and regions the level itself denies (spawn protection, world border).
     *
     * <p>This does <b>not</b> cover claim or protection mods — see the class documentation. Use
     * it directly only where a mod-visible event would be wrong, such as the air position a move
     * is targeting; otherwise prefer {@link #canModifyBlock}.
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
     * Vanilla permission <em>and</em> protection-mod permission to change the block at {@code pos}.
     *
     * <p>Posts {@code BlockEvent.BreakEvent} — the same event a real break fires — and treats
     * cancellation as "no". That is what makes claim mods effective here: they never see a
     * vanilla interaction from this mod, so this is the only chance they get to veto.
     *
     * <p>Fired for edits that are not literally destructive (setting a frequency, toggling a
     * mode) as well. That is deliberate: the question being asked is "may this player modify this
     * block", and a claim mod that forbids modification should forbid all of it, not just the
     * removal. It is also how Create gates wrenching.
     */
    public static boolean canModifyBlock(Player player, BlockPos pos) {
        if (!canEdit(player, pos)) {
            return false;
        }
        Level level = player.level();
        BlockState state = level.getBlockState(pos);
        BlockEvent.BreakEvent probe = new BlockEvent.BreakEvent(level, pos, state, player);
        NeoForge.EVENT_BUS.post(probe);
        return !probe.isCanceled();
    }

    /**
     * Vanilla permission <em>and</em> protection-mod permission to place a block at the (empty)
     * position {@code pos}, touching the face {@code face}.
     *
     * <p>Delegates to {@link EventHooks#onBlockPlace} so the event is constructed exactly as
     * vanilla constructs it for a player placement — including the snapshot semantics, where a
     * player's {@code getPlacedBlock()} reads the live state. A move places a block, so a claim
     * mod that forbids building in a region must be able to refuse it.
     */
    public static boolean canPlaceBlock(Player player, BlockPos pos, Direction face) {
        if (!canEdit(player, pos)) {
            return false;
        }
        Level level = player.level();
        BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, pos);
        return !EventHooks.onBlockPlace(player, snapshot, face);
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
