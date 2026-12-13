package com.ggrgg.createredstonelinkgui;

import com.ggrgg.createredstonelinkgui.client.FrequencyPickerClient;
import com.ggrgg.createredstonelinkgui.client.RedstoneLinkMoveHandler;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

// This class will not load on dedicated servers. Accessing client side code from here is safe.
@Mod(value = CreateRedstoneLinkGUI.MODID, dist = Dist.CLIENT)
// You can use EventBusSubscriber to automatically register all static methods in the class annotated with @SubscribeEvent
@EventBusSubscriber(modid = CreateRedstoneLinkGUI.MODID, value = Dist.CLIENT)
public class CreateRedstoneLinkGUIClient {
    public CreateRedstoneLinkGUIClient(ModContainer container) {
        // Allows NeoForge to create a config screen for this mod's configs.
        // The config screen is accessed by going to the Mods screen > clicking on your mod > clicking on config.
        // Do not forget to add translations for your config options to the en_us.json file.
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
    }

    @SubscribeEvent
    static void onClientSetup(FMLClientSetupEvent event) {
        // Nothing to do yet. This used to log two MDK template lines - a hello string and the
        // player name - which survived into releases and made every log noisy.
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        RedstoneLinkMoveHandler.clientTick();
        FrequencyPickerClient.clientTick();
    }

    /**
     * Brings our link GUI back after Frequency Create's symbol screen closes (CMP-01). Their screen
     * closes through {@code onClose()}, which ends in {@code setScreen(null)} and therefore posts
     * this event — for a pick and for Escape alike.
     */
    @SubscribeEvent
    static void onScreenClosing(ScreenEvent.Closing event) {
        FrequencyPickerClient.onScreenClosing(event.getScreen());
    }

    @SubscribeEvent
    static void onInputInteract(InputEvent.InteractionKeyMappingTriggered event) {
        // Intercept right-click while in move mode
        if (event.isUseItem() && RedstoneLinkMoveHandler.isActive()) {
            if (RedstoneLinkMoveHandler.onRightClick()) {
                event.setCanceled(true);
                event.setSwingHand(false);
            }
        }
    }
}
