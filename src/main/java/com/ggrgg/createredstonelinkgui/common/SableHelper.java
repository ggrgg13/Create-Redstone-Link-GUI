package com.ggrgg.createredstonelinkgui.common;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;

import net.minecraft.core.Position;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Utility for Sable sublevel compatibility.
 * Uses SableCompanion via reflection, following the official sable-companion API:
 * https://github.com/ryanhcode/sable-companion
 *
 * <p>Why every cross-space distance goes through here: a sublevel's contents do not live in their
 * own dimension. They occupy a plot far out in the parent level (see AGENTS.md, "Sublevels"), so
 * two points that look adjacent in game can be ~20 000 000 blocks apart in coordinates. Sable's
 * {@code distanceSquaredWithSubLevels} projects each point out of its plot first, and is a no-op
 * for points that are not in one — which is why applying it unconditionally is safe for ordinary
 * same-space play.
 *
 * <p><b>Publication.</b> {@link #distanceSquared} is called from payload tasks ({@code withinReach})
 * and from {@code Menu#stillValid}, i.e. from several threads and every tick. Resolution therefore
 * happens once under the class lock, and the result is published through {@link #instance}: it is
 * assigned last, and is {@code volatile}, so a caller that reads a non-null {@code instance} is
 * guaranteed to see {@link #distanceSqMethod} too. The fast path after resolution takes no lock.
 */
public class SableHelper {

    /**
     * Resolution state. {@code checked} is written only after {@link #instance} and
     * {@link #distanceSqMethod}, so {@code checked == true && instance == null} means "Sable is
     * genuinely absent or broken" and can be answered from the fast path without locking.
     */
    private static volatile boolean checked = false;
    private static volatile Object instance;
    private static volatile Method distanceSqMethod;

    private static synchronized void check() {
        if (checked) return;
        try {
            Class<?> companionClass = Class.forName("dev.ryanhcode.sable.companion.SableCompanion");
            Field instField = companionClass.getField("INSTANCE");
            // Uses Position interface (implemented by Vec3) as per the official guide
            Method method = companionClass.getMethod("distanceSquaredWithSubLevels", Level.class, Position.class, Position.class);
            Object resolved = instField.get(null);
            if (resolved != null) {
                distanceSqMethod = method;
                // Published last: a non-null read on another thread implies method is visible.
                instance = resolved;
            } else {
                CreateRedstoneLinkGUI.LOGGER.warn(
                    "[Sable] SableCompanion.INSTANCE resolved to null - sublevel-aware distance"
                        + " disabled, falling back to plain Euclidean");
            }
        } catch (ClassNotFoundException absent) {
            CreateRedstoneLinkGUI.LOGGER.debug(
                "[Sable] SableCompanion not installed; sublevel-aware distance disabled");
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[Sable] SableCompanion is installed but its API did not resolve - sublevel-aware"
                    + " distance disabled, falling back to plain Euclidean ({})", e.toString());
        }
        checked = true;
    }

    /** {@code true} once a usable SableCompanion has been resolved. Diagnostics and tests only. */
    public static boolean isAvailable() {
        check();
        return instance != null;
    }

    /**
     * Computes distance squared between two positions, accounting for sublevel offsets.
     * Follows the official SableCompanion API pattern.
     *
     * <p>Callers must pass the level the positions are expressed in, and must keep their own
     * comparison semantics: this method returns the number, so a strict {@code <} elsewhere stays
     * strict, and a corner-based check stays corner-based by passing corner positions.
     */
    public static double distanceSquared(Level level, Vec3 a, Vec3 b) {
        Object resolved = instance;
        if (resolved == null) {
            if (checked) return a.distanceToSqr(b); // absent or broken: Euclidean is correct
            check();
            resolved = instance;
            if (resolved == null) return a.distanceToSqr(b);
        }
        try {
            return (double) distanceSqMethod.invoke(resolved, level, a, b);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[Sable] sublevel distance failed, falling back to Euclidean: {}", e.toString());
        }
        return a.distanceToSqr(b);
    }
}
