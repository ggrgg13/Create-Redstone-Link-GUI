package com.ggrgg.createredstonelinkgui.compat.emi;

import java.util.List;
import java.util.function.Consumer;

import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyCompat;
import com.ggrgg.createredstonelinkgui.client.screen.AbstractLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.RedstoneLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.TinyRedstoneLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.VectorThrusterLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.VoidLinkConfigScreen;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@EmiEntrypoint
public class AddonEMIPlugin implements EmiPlugin {

    @Override
    public void register(EmiRegistry registry) {
        // Single generic drag-drop handler for all link screens
        var handler = new EMIDragDropHandler();
        registry.addDragDropHandler(RedstoneLinkConfigScreen.class, handler);
        registry.addDragDropHandler(VoidLinkConfigScreen.class, handler);
        registry.addDragDropHandler(TinyRedstoneLinkConfigScreen.class, handler);
        registry.addDragDropHandler(VectorThrusterLinkConfigScreen.class, handler);

        registry.addExclusionArea(RedstoneLinkConfigScreen.class, AddonEMIPlugin::addScreenAreas);
        registry.addExclusionArea(VoidLinkConfigScreen.class, AddonEMIPlugin::addScreenAreas);
        registry.addExclusionArea(TinyRedstoneLinkConfigScreen.class, AddonEMIPlugin::addScreenAreas);
        registry.addExclusionArea(VectorThrusterLinkConfigScreen.class, AddonEMIPlugin::addScreenAreas);

        // Unhide every tier's symbol items, in upstream's order (CMP-01). Empty when Frequency
        // Create is absent or unsupported.
        for (ItemStack symbol : FrequencyCompat.selectableSymbols()) {
            registry.addEmiStack(EmiStack.of(symbol));
        }
    }

    /**
     * Registers the block preview and preset panel as areas EMI must not draw over.
     *
     * <p>One method for all four link screens; each previously had its own identical lambda, so a
     * fifth screen meant another copy of the same two lines.
     */
    private static <T extends AbstractLinkConfigScreen<?>> void addScreenAreas(T screen, Consumer<Bounds> consumer) {
        addArea(screen.blockPreviewBounds, consumer);
        addArea(screen.presetPanelBounds, consumer);
    }

    private static void addArea(net.minecraft.client.renderer.Rect2i rect, Consumer<Bounds> consumer) {
        if (rect != null) {
            consumer.accept(new Bounds(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight()));
        }
    }
}
