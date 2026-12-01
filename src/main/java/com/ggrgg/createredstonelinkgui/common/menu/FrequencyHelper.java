package com.ggrgg.createredstonelinkgui.common.menu;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.content.redstone.link.RedstoneLinkNetworkHandler.Frequency;

import net.createmod.catnip.data.Couple;
import net.minecraft.world.item.ItemStack;

/**
 * Reads and writes link frequencies for both Create's {@link LinkBehaviour} and Create Utilities'
 * {@code VoidLinkBehaviour}.
 *
 * <p><b>Create is a required dependency and is used through its public API</b> — {@code
 * setFrequency}, {@code getNetworkKey} and {@code Frequency#getStack} are all public, so reflecting
 * on them bought nothing and cost the safety the compiler normally provides (REF-01). Reflection
 * remains only for {@code VoidLinkBehaviour}, which genuinely cannot be a compile dependency.
 *
 * <p>There is deliberately <b>no field-mutation fallback</b> (REF-02). Writing {@code
 * frequencyFirst} / {@code frequencyLast} directly skips Create's {@code removeFromNetwork} /
 * {@code addToNetwork} bookkeeping, which leaves the link transmitting on its old key until the
 * chunk reloads — a silent wrong-frequency bug, strictly worse than the feature not working. When
 * an optional API is missing the failure is logged once and the feature stays off.
 */
public class FrequencyHelper {

    private static final String VOID_LINK_BEHAVIOUR_CLASS =
        "me.duquee.createutilities.blocks.voidtypes.VoidLinkBehaviour";

    /** Set once the optional Create Utilities path has been probed, success or failure. */
    private static boolean voidResolved;
    private static boolean voidAvailable;
    private static Method voidSetFrequency;
    private static Field voidFirstFrequency;
    private static Field voidLastFrequency;
    private static Method frequencyGetStack;

    private FrequencyHelper() {
    }

    // ==================== Public API ====================

    /**
     * Reads the frequency item shown in a slot.
     *
     * @param behaviour a {@code LinkBehaviour} or {@code VoidLinkBehaviour}, or {@code null}
     * @param index     0 for the first frequency, anything else for the last
     * @return the item in that frequency slot, or {@link ItemStack#EMPTY}
     */
    public static ItemStack getFrequencyItem(Object behaviour, int index) {
        if (behaviour instanceof LinkBehaviour link) {
            Couple<Frequency> key = link.getNetworkKey();
            Frequency frequency = index == 0 ? key.getFirst() : key.getSecond();
            return frequency == null ? ItemStack.EMPTY : frequency.getStack();
        }
        if (behaviour == null) {
            return ItemStack.EMPTY;
        }
        return getVoidFrequencyItem(behaviour, index);
    }

    /**
     * Writes a frequency item into a slot.
     *
     * @param index 0 for the first frequency, anything else for the last
     */
    public static void setFrequencyItem(Object behaviour, int index, ItemStack stack) {
        applyFrequencyChangeDirect(behaviour, index == 0, stack);
    }

    /**
     * Applies a frequency change to a link or void-link behaviour.
     *
     * @param isFirstSlot true for the first frequency
     */
    public static void applyFrequencyChangeDirect(Object targetBehaviour, boolean isFirstSlot, ItemStack item) {
        if (targetBehaviour instanceof LinkBehaviour link) {
            // Create is required, so call the public API directly. setFrequency handles the
            // network re-keying and the client sync (sendData) itself.
            link.setFrequency(isFirstSlot, item.copy());
            return;
        }
        if (targetBehaviour == null) {
            return;
        }
        applyVoidFrequencyChange(targetBehaviour, isFirstSlot, item);
    }

    // ==================== Create Utilities (optional) ====================

    private static ItemStack getVoidFrequencyItem(Object behaviour, int index) {
        resolveVoidLink();
        if (!voidAvailable) {
            return ItemStack.EMPTY;
        }
        Field target = index == 0 ? voidFirstFrequency : voidLastFrequency;
        if (target == null || frequencyGetStack == null) {
            return ItemStack.EMPTY;
        }
        try {
            Object frequency = target.get(behaviour);
            if (frequency == null) {
                return ItemStack.EMPTY;
            }
            ItemStack stack = (ItemStack) frequencyGetStack.invoke(frequency);
            return stack == null ? ItemStack.EMPTY : stack;
        } catch (ReflectiveOperationException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] reading a frequency failed: {}", e.toString());
            return ItemStack.EMPTY;
        }
    }

    private static void applyVoidFrequencyChange(Object behaviour, boolean isFirstSlot, ItemStack item) {
        resolveVoidLink();
        if (!voidAvailable || voidSetFrequency == null) {
            // No fallback by design: a partial write would re-key nothing and silently leave the
            // void link on its previous frequency.
            return;
        }
        try {
            voidSetFrequency.invoke(behaviour, isFirstSlot, item.copy());
        } catch (ReflectiveOperationException e) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] VoidLinkBehaviour#setFrequency threw for {}: {}", behaviour.getClass().getName(), e.toString());
        }
    }

    /**
     * Probes the optional Create Utilities classes once. Absence is expected and logged at debug;
     * a present-but-broken API is logged at warn, because that means a Create Utilities update has
     * moved something we depend on.
     */
    private static synchronized void resolveVoidLink() {
        if (voidResolved) {
            return;
        }
        voidResolved = true;

        Class<?> voidBehaviour;
        try {
            voidBehaviour = Class.forName(VOID_LINK_BEHAVIOUR_CLASS);
        } catch (ClassNotFoundException absent) {
            CreateRedstoneLinkGUI.LOGGER.debug(
                "[VoidLink] Create Utilities not installed; void-link frequency support disabled");
            return;
        }

        voidSetFrequency = findMethod(voidBehaviour, "setFrequency", boolean.class, ItemStack.class);
        voidFirstFrequency = findField(voidBehaviour, "frequencyFirst");
        voidLastFrequency = findField(voidBehaviour, "frequencyLast");

        if (voidFirstFrequency != null) {
            frequencyGetStack = findMethod(voidFirstFrequency.getType(), "getStack");
        }

        voidAvailable = voidSetFrequency != null;
        if (!voidAvailable) {
            CreateRedstoneLinkGUI.LOGGER.warn(
                "[VoidLink] Create Utilities is installed but {}#setFrequency is missing -"
                    + " void-link frequencies cannot be changed (ownership and GUI still work)",
                VOID_LINK_BEHAVIOUR_CLASS);
        }
    }

    private static Method findMethod(Class<?> owner, String name, Class<?>... parameterTypes) {
        try {
            return owner.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    private static Field findField(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException | RuntimeException e) {
            return null;
        }
    }
}