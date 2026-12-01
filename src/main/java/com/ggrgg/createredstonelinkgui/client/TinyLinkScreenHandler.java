package com.ggrgg.createredstonelinkgui.client;


import com.ggrgg.createredstonelinkgui.CreateRedstoneLinkGUI;
import com.ggrgg.createredstonelinkgui.common.TinyRedstoneCreateCompatibility;
import com.ggrgg.createredstonelinkgui.common.network.TinyLinkScreenSwapPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Intercepts TinyCreate's RedstoneLinkGUI at {@link ScreenEvent.Opening},
 * cancels it, and sends a swap packet so the server opens our
 * {@code TinyRedstoneLinkMenu} instead.
 *
 * <p>Uses {@code getMethod()} to call PUBLIC getters on TinyCreate's LinkMenu:
 * {@code getPos()}, {@code getCellIndex()}, {@code isTransmitter()},
 * {@code getFreq1()}, {@code getFreq2()}. No field reflection needed.
 */
@EventBusSubscriber(value = Dist.CLIENT, modid = "createredstonelinkgui")
public class TinyLinkScreenHandler {

    @SubscribeEvent
    public static void onScreenOpening(ScreenEvent.Opening event) {
        Screen screen = event.getScreen();
        if (screen == null) return;

        String className = screen.getClass().getName();
        if (!TinyRedstoneCreateCompatibility.isTinyCreateRedstoneLinkScreen(className)) return;

        // Cancel TinyCreate's screen before any reflection
        event.setCanceled(true);

        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            PacketDistributor.sendToServer(new TinyLinkScreenSwapPayload(BlockPos.ZERO, 0, true, ItemStack.EMPTY, ItemStack.EMPTY));
            return;
        }

        var menu = containerScreen.getMenu();
        if (menu == null) {
            PacketDistributor.sendToServer(new TinyLinkScreenSwapPayload(BlockPos.ZERO, 0, true, ItemStack.EMPTY, ItemStack.EMPTY));
            return;
        }

        Class<?> menuClass = menu.getClass();

        BlockPos pos = invoke(menuClass, menu, "getPos", BlockPos.class, BlockPos.ZERO);
        int cellIndex = invoke(menuClass, menu, "getCellIndex", Integer.class, 0);
        boolean transmitter = invoke(menuClass, menu, "isTransmitter", Boolean.class, true);
        ItemStack freq1 = invoke(menuClass, menu, "getFreq1", ItemStack.class, ItemStack.EMPTY);
        ItemStack freq2 = invoke(menuClass, menu, "getFreq2", ItemStack.class, ItemStack.EMPTY);

        if (pos == null || pos.equals(BlockPos.ZERO)) {
            PacketDistributor.sendToServer(new TinyLinkScreenSwapPayload(BlockPos.ZERO, cellIndex, transmitter, freq1, freq2));
            return;
        }

        // If frequencies are empty, try reading from the cell directly
        if (freq1.isEmpty() && freq2.isEmpty()) {
            try {
                var level = Minecraft.getInstance().level;
                if (level != null) {
                    Object cell = TinyRedstoneCreateCompatibility.findCell(level, pos, cellIndex);
                    if (cell != null) {
                        ItemStack cf1 = TinyRedstoneCreateCompatibility.getFreq1(cell);
                        ItemStack cf2 = TinyRedstoneCreateCompatibility.getFreq2(cell);
                        if (!cf1.isEmpty() || !cf2.isEmpty()) {
                            freq1 = cf1;
                            freq2 = cf2;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        PacketDistributor.sendToServer(new TinyLinkScreenSwapPayload(pos, cellIndex, transmitter, freq1, freq2));
    }

    // ==================== Reflection helpers ====================

    /**
     * Invokes a no-argument method by name, walking up the superclass chain, and returns
     * {@code fallback} if it cannot be found or does not return the expected type.
     *
     * <p>One helper rather than one per return type: the four typed variants this replaced were
     * the same fifteen lines with a cast swapped, and the recursion was duplicated in each.
     */
    @SuppressWarnings("unchecked")
    private static <T> T invoke(Class<?> clazz, Object instance, String name, Class<T> returnType, T fallback) {
        for (Class<?> current = clazz; current != null && current != Object.class; current = current.getSuperclass()) {
            try {
                Object result = current.getMethod(name).invoke(instance);
                if (result != null && returnType.isAssignableFrom(result.getClass())) {
                    return (T) result;
                }
                return fallback;
            } catch (NoSuchMethodException notOnThisClass) {
                // keep walking up
            } catch (ReflectiveOperationException | RuntimeException e) {
                CreateRedstoneLinkGUI.LOGGER.debug("[TinyCreate] {}#{} failed: {}", clazz.getSimpleName(), name, e.toString());
                return fallback;
            }
        }
        return fallback;
    }
}
