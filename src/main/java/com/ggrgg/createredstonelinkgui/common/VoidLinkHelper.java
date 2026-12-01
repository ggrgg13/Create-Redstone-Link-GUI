package com.ggrgg.createredstonelinkgui.common;

import com.mojang.authlib.GameProfile;
import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Method;

/**
 * Optional bridge to Create Utilities' {@code VoidLinkBehaviour}.
 *
 * <p>Every failure is observable. Absence of Create Utilities is expected and logged at debug; a
 * <em>present</em> mod whose API does not match what we resolve is logged at warn exactly once,
 * naming the member, because that means a Create Utilities update moved something and the
 * corresponding feature is now off.
 *
 * <p>Ownership checks <b>fail closed</b>. If {@code canInteract} cannot be resolved while Create
 * Utilities is installed, non-owners must not be able to claim or forfeit someone else's void
 * link, so the answer is "no" and the log says why. Silently answering "yes" would turn a broken
 * API into a permissions hole.
 */
public class VoidLinkHelper {

    private static final String VOID_LINK_BEHAVIOUR = "me.duquee.createutilities.blocks.voidtypes.VoidLinkBehaviour";

    private static boolean checked;
    /** True when Create Utilities is installed and every member we need was resolved. */
    private static boolean available;
    private static Object voidLinkType;
    private static Method blockEntityBehaviourGet;
    private static Method testHitMethod;
    private static Method getOwnerMethod;
    private static Method setOwnerMethod;
    private static Method canInteractMethod;

    private VoidLinkHelper() {
    }

    private static synchronized void check() {
        if (checked) {
            return;
        }
        checked = true;

        Class<?> vlbClass;
        try {
            vlbClass = Class.forName(VOID_LINK_BEHAVIOUR);
        } catch (ClassNotFoundException absent) {
            CreateRedstoneLinkGUI.LOGGER.debug(
                "[VoidLink] Create Utilities not installed; void-link support disabled");
            return;
        }

        try {
            voidLinkType = vlbClass.getField("TYPE").get(null);
            blockEntityBehaviourGet = com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour.class
                .getMethod("get", net.minecraft.world.level.BlockGetter.class, BlockPos.class,
                    com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] Create Utilities is installed but its behaviour lookup could not be resolved -"
                    + " the void-link GUI is disabled ({})", e.toString());
            return;
        }

        // Optional per-feature members: missing ones disable that feature only.
        testHitMethod = find(vlbClass, "testHit", int.class, Vec3.class);
        getOwnerMethod = find(vlbClass, "getOwner");
        setOwnerMethod = find(vlbClass, "setOwner", GameProfile.class);
        canInteractMethod = find(vlbClass, "canInteract", Player.class);

        if (canInteractMethod == null) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] Create Utilities is installed but {}#canInteract is missing -"
                    + " void-link ownership cannot be verified, so non-owner interaction is DENIED"
                    + " until this is fixed", VOID_LINK_BEHAVIOUR);
        }
        if (testHitMethod == null) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] VoidLinkBehaviour#testHit is missing - slot hit-testing is disabled");
        }

        available = true;
    }

    private static Method find(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            return owner.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    public static Object getBehaviour(Level level, BlockPos pos) {
        check();
        if (!available || blockEntityBehaviourGet == null) {
            return null;
        }
        try {
            return blockEntityBehaviourGet.invoke(null, level, pos, voidLinkType);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] behaviour lookup failed at {}: {}", pos, e.toString());
            return null;
        }
    }

    public static boolean isHitOnAnySlot(Object behaviour, Vec3 hitLocation) {
        if (behaviour == null || testHitMethod == null) {
            return false;
        }
        try {
            return (boolean) testHitMethod.invoke(behaviour, 0, hitLocation)
                || (boolean) testHitMethod.invoke(behaviour, 1, hitLocation)
                || (boolean) testHitMethod.invoke(behaviour, 2, hitLocation);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn("[VoidLink] slot hit-test failed: {}", e.toString());
            return false;
        }
    }

    public static GameProfile getOwner(Object behaviour) {
        if (behaviour == null || getOwnerMethod == null) {
            return null;
        }
        try {
            return (GameProfile) getOwnerMethod.invoke(behaviour);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn("[VoidLink] reading the owner failed: {}", e.toString());
            return null;
        }
    }

    /**
     * @return true when {@code player} may interact with the void link's ownership controls.
     *         Fails closed: if ownership cannot be verified while Create Utilities is installed,
     *         the answer is no.
     */
    public static boolean canInteract(Object behaviour, Player player) {
        if (behaviour == null) {
            return true;
        }
        if (canInteractMethod == null) {
            // Not a void link (mod absent -> no behaviour) or the API moved; either way do not
            // grant access on the strength of a missing method.
            return !available;
        }
        try {
            return (boolean) canInteractMethod.invoke(behaviour, player);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] ownership check failed, denying access: {}", e.toString());
            return false;
        }
    }

    public static void setOwner(Object behaviour, GameProfile owner) {
        if (behaviour == null || setOwnerMethod == null) {
            return;
        }
        try {
            setOwnerMethod.invoke(behaviour, owner);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CreateRedstoneLinkGUI.LOGGER.warn("[VoidLink] writing the owner failed: {}", e.toString());
        }
    }
}