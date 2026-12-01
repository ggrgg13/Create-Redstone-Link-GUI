package com.ggrgg.createredstonelinkgui.compat.emi;

import java.util.List;
import java.util.function.Consumer;

import com.ggrgg.createredstonelinkgui.common.frequency.FrequencySymbols;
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

    /**
     * Exact ordering matching maze.frequency.init.FrequencyModItems.SYMBOL_NAMES,
     * minus symbol_empty which is already visible via creative tab.
     */
    private static final List<String> SYMBOL_NAMES = FrequencySymbols.SELECTABLE;

    @Override
    public void register(EmiRegistry registry) {
        // Single generic drag-drop handler for all link screens
        var handler = new EMIDragDropHandler();
        registry.addDragDropHandler(RedstoneLinkConfigScreen.class, handler);
        registry.addDragDropHandler(VoidLinkConfigScreen.class, handler);
        registry.addDragDropHandler(TinyRedstoneLinkConfigScreen.class, handler);
        registry.addDragDropHandler(VectorThrusterLinkConfigScreen.class, handler);

        registry.addExclusionArea(RedstoneLinkConfigScreen.class, (screen, consumer) -> {
            addArea(screen.blockPreviewBounds, consumer);
            addArea(screen.presetPanelBounds, consumer);
        });
        registry.addExclusionArea(VoidLinkConfigScreen.class, (screen, consumer) -> {
            addArea(screen.blockPreviewBounds, consumer);
            addArea(screen.presetPanelBounds, consumer);
        });
        registry.addExclusionArea(TinyRedstoneLinkConfigScreen.class, (screen, consumer) -> {
            addArea(screen.blockPreviewBounds, consumer);
            addArea(screen.presetPanelBounds, consumer);
        });
        registry.addExclusionArea(VectorThrusterLinkConfigScreen.class, (screen, consumer) -> {
            addArea(screen.blockPreviewBounds, consumer);
            addArea(screen.presetPanelBounds, consumer);
        });

        // Unhide frequency mod symbol items, ordered by the frequency mod's list
        Registry<net.minecraft.world.item.Item> itemRegistry = BuiltInRegistries.ITEM;
        for (String name : SYMBOL_NAMES) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath("frequency", name);
            var item = itemRegistry.get(id);
            if (item != null) {
                registry.addEmiStack(EmiStack.of(new ItemStack(item)));
            }
        }
    }

    private static void addArea(net.minecraft.client.renderer.Rect2i rect, Consumer<Bounds> consumer) {
        if (rect != null) {
            consumer.accept(new Bounds(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight()));
        }
    }
}
