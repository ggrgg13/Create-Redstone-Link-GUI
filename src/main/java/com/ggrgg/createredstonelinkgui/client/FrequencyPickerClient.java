package com.ggrgg.createredstonelinkgui.client;

import com.ggrgg.createredstonelinkgui.common.network.OpenSymbolPickerPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Client half of the Frequency Create symbol picker (CMP-01): asks the server to open it, and
 * brings our own screen back when theirs closes.
 *
 * <p><b>Why the reopen lives here.</b> Their screen closes through vanilla {@code Screen#onClose()}
 * → {@code Minecraft#popGuiLayer()}, and with no layered screens queued that ends in
 * {@code setScreen(null)}, which is where NeoForge posts {@code ScreenEvent.Closing}. So a single
 * closing event fires whether the player picked a symbol or pressed Escape, and one listener covers
 * both. The server must <em>not</em> also reopen on a pick, or the menu opens twice.
 *
 * <p><b>Why the screen is identified by name.</b> {@code instanceof BaseSymbolSwapScreen} would
 * resolve their class, and an optional mod that moved it would throw {@code NoClassDefFoundError}
 * from a listener that runs on every screen change. A string comparison loads nothing.
 *
 * <p>The pending reopen expires on its own: if the server refuses to open the picker (permission,
 * or the mod is absent), no screen ever closes and the entry would otherwise wait forever and
 * reopen our menu on some unrelated screen later.
 */
public final class FrequencyPickerClient {

    /** Long enough for the open round-trip and a look at the picker; short enough not to latch. */
    private static final int TIMEOUT_TICKS = 100;

    private static Runnable pendingReopen;
    private static int pendingUntil;

    private FrequencyPickerClient() {
    }

    /** Sends the request and remembers how to bring our screen back. */
    public static void open(OpenSymbolPickerPayload payload, Runnable reopen) {
        pendingReopen = reopen;
        pendingUntil = ticks() + TIMEOUT_TICKS;
        PacketDistributor.sendToServer(payload);
    }

    public static void clientTick() {
        if (pendingReopen != null && ticks() > pendingUntil) {
            pendingReopen = null;
        }
    }

    public static void onScreenClosing(Screen screen) {
        if (pendingReopen == null || screen == null) {
            return;
        }
        if (!isTheirSymbolScreen(screen.getClass().getName())) {
            return;
        }
        Runnable reopen = pendingReopen;
        pendingReopen = null;
        reopen.run();
    }

    private static boolean isTheirSymbolScreen(String className) {
        return className.startsWith("maze.frequency.client.gui.") && className.endsWith("SymbolSwapScreen");
    }

    private static int ticks() {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.player == null ? 0 : minecraft.player.tickCount;
    }
}
