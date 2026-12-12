package com.ggrgg.createredstonelinkgui.gametest;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;
import com.ggrgg.createredstonelinkgui.common.SableHelper;

import net.minecraft.core.Position;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Audit of the Sable sublevel distance rule (ROADMAP TST-06), and a standing regression check for
 * it.
 *
 * <p>AGENTS.md, "Sublevels", claims that {@code SableCompanion#distanceSquaredWithSubLevels} is a
 * no-op when neither point is inside a sublevel plot, which is the entire safety argument for
 * routing ordinary same-space distance checks through {@link SableHelper}. If that claim ever
 * stops holding, every reach check in the mod silently changes distance.
 *
 * <p>The probe is by class presence, not mod id, because that is exactly what
 * {@link SableHelper} does — an install that ships the companion without the parent mod resolves
 * the same way. Tests no-op when the companion is absent, so CI (which does not install optional
 * mods) stays green; reproduce locally by dropping Sable + sable-companion into {@code run/mods}.
 *
 * <p>What these tests deliberately cannot do: build a real sublevel. That needs Sable's own
 * construction path and a physics tick, so the cross-space behaviour itself stays manual
 * (TestProcedure M1–M4).
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class SableAuditGameTests {

    private static final String TEMPLATE = "empty";
    private static final String COMPANION_CLASS = "dev.ryanhcode.sable.companion.SableCompanion";

    /** {@code null} when the companion is not on the classpath at all. */
    private static Class<?> companionClass() {
        try {
            return Class.forName(COMPANION_CLASS, false, SableAuditGameTests.class.getClassLoader());
        } catch (Throwable absent) {
            return null;
        }
    }

    /**
     * The reflective contract {@link SableHelper} depends on: a public static {@code INSTANCE}
     * field and a public {@code distanceSquaredWithSubLevels(Level, Position, Position)} method.
     * A rename in a future sable-companion would disable sublevel distance at WARN level, which is
     * correct but invisible unless someone looks; this is what looks.
     */
    @GameTest(template = TEMPLATE)
    public static void companionApiMatchesWhatTheHelperReflects(GameTestHelper helper) {
        if (companionClass() == null) {
            CreateRedstoneLinkGUI.LOGGER.info("[TST-06] sable-companion absent; API audit skipped");
            helper.succeed();
            return;
        }

        String detail = "";
        boolean instanceResolved = false;
        boolean methodResolved = false;
        try {
            Object instance = companionClass().getField("INSTANCE").get(null);
            instanceResolved = instance != null;
            detail = "INSTANCE=" + (instance == null ? "null" : instance.getClass().getName());
        } catch (Throwable t) {
            detail = "INSTANCE lookup threw " + t.getClass().getName() + ": " + t.getMessage();
        }

        try {
            companionClass().getMethod("distanceSquaredWithSubLevels", Level.class, Position.class, Position.class);
            methodResolved = true;
        } catch (Throwable t) {
            detail += "; method lookup threw " + t.getClass().getName() + ": " + t.getMessage();
        }

        CreateRedstoneLinkGUI.LOGGER.info("[TST-06] companion API: INSTANCE={} method={} ({})",
            instanceResolved, methodResolved, detail);
        helper.assertTrue(instanceResolved,
            "sable-companion is installed but SableCompanion.INSTANCE did not resolve - sublevel"
                + " distance would silently fall back to Euclidean (" + detail + ")");
        helper.assertTrue(methodResolved,
            "sable-companion is installed but distanceSquaredWithSubLevels(Level, Position, Position)"
                + " is gone - update SableHelper to the new signature (" + detail + ")");
        helper.assertTrue(SableHelper.isAvailable(),
            "SableHelper did not resolve a usable companion even though it is installed; every"
                + " cross-space distance check is running Euclidean on a sublevel world");
        helper.succeed();
    }

    /**
     * The no-op-projection claim, and the fallback contract for the absent case, in one assertion:
     * two ordinary world points must measure Euclidean whether the companion is installed or not.
     */
    @GameTest(template = TEMPLATE)
    public static void ordinaryWorldPositionsMeasureEuclidean(GameTestHelper helper) {
        Vec3 a = new Vec3(0.0, 64.0, 0.0);
        Vec3 b = new Vec3(3.0, 68.0, 4.0);
        double expected = a.distanceToSqr(b);

        double measured = SableHelper.distanceSquared(helper.getLevel(), a, b);
        helper.assertTrue(Math.abs(measured - expected) < 1.0e-6,
            "SableHelper.distanceSquared shifted an ordinary world distance: expected " + expected
                + " (25.0), measured " + measured + " - the projection is no longer a no-op outside"
                + " sublevel plots, so every reach check in the mod is off");

        helper.assertTrue(SableHelper.distanceSquared(helper.getLevel(), a, a) == 0.0,
            "distance from a point to itself is not zero under SableHelper");
        helper.succeed();
    }
}
