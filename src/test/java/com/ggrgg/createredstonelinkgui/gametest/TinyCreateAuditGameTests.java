package com.ggrgg.createredstonelinkgui.gametest;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Audit of the {@code TinyRedstoneLink} method-table invariant (ROADMAP AUD-01), and a standing
 * regression check for it.
 *
 * <p>The inherited rule in {@code AGENTS.md} says any {@code getDeclaredMethod} / {@code getMethod}
 * / method iteration on {@code com.dfined.minecraft.create.TinyRedstoneLink} forces
 * {@code PoseStack} to load and throws on a dedicated server, so the compat class may only touch
 * the {@code linkProvider} field.
 *
 * <p>This test runs on a dedicated server with TinyCreate installed and asserts the rule still
 * holds. It no-ops when TinyCreate is absent, so CI (which does not install optional mods) stays
 * green; the audit is reproducible by dropping the jar into {@code run/mods}.
 *
 * <p>Deliberately asserts the <em>failure</em>: if method-table access stops throwing, this test
 * fails, which is the signal that the rule has died and the compat class can be simplified.
 */
@GameTestHolder("createredstonelinkgui")
@PrefixGameTestTemplate(false)
public class TinyCreateAuditGameTests {

    private static final String TEMPLATE = "empty";
    private static final String TINY_CREATE_MODID = "tinycreate";
    private static final String TINY_REDSTONE_LINK = "com.dfined.minecraft.create.TinyRedstoneLink";

    private static boolean tinyCreateLoaded() {
        return ModList.get() != null && ModList.get().isLoaded(TINY_CREATE_MODID);
    }

    /**
     * Step 1 of the experiment: loading the class itself must succeed. If this throws, the whole
     * premise (and the compat class) needs rethinking, because nothing could work.
     */
    @GameTest(template = TEMPLATE)
    public static void tinyRedstoneLinkClassLoadsOnDedicatedServer(GameTestHelper helper) {
        if (!tinyCreateLoaded()) {
            CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] tinycreate absent; class-load step skipped");
            helper.succeed();
            return;
        }

        Class<?> linkClass = loadLinkClass();
        helper.assertTrue(linkClass != null, "TinyRedstoneLink could not be loaded at all on a server");
        helper.succeed();
    }

    /**
     * Step 2: the field the compat class actually uses must be reachable. This is the access path
     * the mod relies on, so it has to keep working regardless of how the rest of the audit lands.
     */
    @GameTest(template = TEMPLATE)
    public static void linkProviderFieldIsReachable(GameTestHelper helper) {
        if (!tinyCreateLoaded()) {
            CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] tinycreate absent; field step skipped");
            helper.succeed();
            return;
        }

        Class<?> linkClass = loadLinkClass();
        helper.assertTrue(linkClass != null, "TinyRedstoneLink could not be loaded");

        boolean found = false;
        String detail = "";
        try {
            Field field = linkClass.getDeclaredField("linkProvider");
            field.setAccessible(true);
            found = true;
            detail = "type=" + field.getType().getName();
        } catch (Throwable t) {
            detail = t.getClass().getName() + ": " + t.getMessage();
        }
        CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] linkProvider field: {} ({})", found, detail);
        helper.assertTrue(found, "the linkProvider field read failed, which would break the compat layer: " + detail);
        helper.succeed();
    }

    /**
     * Step 3: the claim under audit. Method-table access must throw on a dedicated server; if it
     * does not, the invariant is dead and {@code TinyRedstoneCreateCompatibility} can call the
     * class directly instead of going through {@code RedstoneLinkProvider}.
     */
    @GameTest(template = TEMPLATE)
    public static void methodTableAccessStillFailsOnDedicatedServer(GameTestHelper helper) {
        if (!tinyCreateLoaded()) {
            CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] tinycreate absent; method-table step skipped");
            helper.succeed();
            return;
        }

        Class<?> linkClass = loadLinkClass();
        helper.assertTrue(linkClass != null, "TinyRedstoneLink could not be loaded");

        String outcome = "no throw";
        Throwable thrown = null;
        try {
            Method[] methods = linkClass.getDeclaredMethods();
            outcome = "returned " + methods.length + " methods";
            StringBuilder signatureSample = new StringBuilder();
            for (int i = 0; i < Math.min(methods.length, 3); i++) {
                signatureSample.append(methods[i].getName()).append(' ');
            }
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[AUD-01] RESULT: method-table access did NOT throw ({}). Signatures resolved: {}",
                outcome, signatureSample);
        } catch (Throwable t) {
            thrown = t;
            outcome = t.getClass().getName() + ": " + t.getMessage();
            CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] RESULT: method-table access threw as expected -> {}", outcome);
        }

        helper.assertTrue(thrown != null,
            "the TinyRedstoneLink method-table invariant no longer holds - method access succeeded ("
                + outcome + "). The rule in AGENTS.md is obsolete; simplify TinyRedstoneCreateCompatibility"
                + " and close AUD-01 as 'rule died'.");
        helper.succeed();
    }

    /**
     * Control for the mechanism: if a client-only render type cannot be loaded on this server, then
     * the failure in step 3 is explained by dist cleaning rather than by anything specific to
     * TinyCreate.
     */
    @GameTest(template = TEMPLATE)
    public static void clientOnlyRenderTypesAreUnloadable(GameTestHelper helper) {
        String[] clientOnly = {
            "com.mojang.blaze3d.vertex.PoseStack",
            "net.minecraft.client.renderer.MultiBufferSource",
            "net.minecraft.client.renderer.RenderType",
        };

        for (String name : clientOnly) {
            boolean loaded = false;
            String detail = "";
            try {
                Class<?> type = Class.forName(name, false, TinyCreateAuditGameTests.class.getClassLoader());
                loaded = type != null;
            } catch (Throwable t) {
                detail = t.getClass().getName();
            }
            CreateRedstoneLinkGUI.LOGGER.info("[AUD-01] client-only {} loadable on a server: {} {}", name, loaded, detail);
            helper.assertTrue(!loaded,
                name + " is loadable on a dedicated server - the premise behind the method-table rule"
                    + " (that client render types are unavailable server-side) no longer holds");
        }
        helper.succeed();
    }

    private static Class<?> loadLinkClass() {
        try {
            return Class.forName(TINY_REDSTONE_LINK, false, TinyCreateAuditGameTests.class.getClassLoader());
        } catch (Throwable t) {
            CreateRedstoneLinkGUI.LOGGER.error("[AUD-01] TinyRedstoneLink load failed", t);
            return null;
        }
    }
}