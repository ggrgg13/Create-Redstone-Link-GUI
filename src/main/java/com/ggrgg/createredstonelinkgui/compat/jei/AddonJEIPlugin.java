package com.ggrgg.createredstonelinkgui.compat.jei;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import com.ggrgg.createredstonelinkgui.common.frequency.FrequencySymbols;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;
import com.ggrgg.createredstonelinkgui.client.screen.AbstractLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.RedstoneLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.TinyRedstoneLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.VectorThrusterLinkConfigScreen;
import com.ggrgg.createredstonelinkgui.client.screen.VoidLinkConfigScreen;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public class AddonJEIPlugin implements IModPlugin {
    private static final ResourceLocation PLUGIN_ID = ResourceLocation.fromNamespaceAndPath("createredstonelinkgui", "jei_plugin");

    /**
     * Exact ordering matching maze.frequency.init.FrequencyModItems.SYMBOL_NAMES,
     * minus symbol_empty which is already visible via creative tab.
     */
    private static final List<String> SYMBOL_NAMES = FrequencySymbols.SELECTABLE;

    @Override
    public ResourceLocation getPluginUid() {
        return PLUGIN_ID;
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGhostIngredientHandler(RedstoneLinkConfigScreen.class, new RedstoneLinkGhostHandler());
        registration.addGhostIngredientHandler(VoidLinkConfigScreen.class, new VoidLinkGhostHandler());
        registration.addGhostIngredientHandler(TinyRedstoneLinkConfigScreen.class, new TinyRedstoneLinkGhostHandler());
        registration.addGhostIngredientHandler(VectorThrusterLinkConfigScreen.class, new VectorThrusterLinkGhostHandler());

        registration.addGenericGuiContainerHandler(RedstoneLinkConfigScreen.class, new IGuiContainerHandler<RedstoneLinkConfigScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(RedstoneLinkConfigScreen screen) {
                List<Rect2i> areas = new ArrayList<>();
                if (screen.blockPreviewBounds != null) areas.add(screen.blockPreviewBounds);
                if (screen.presetPanelBounds != null) areas.add(screen.presetPanelBounds);
                return areas;
            }
        });
        registration.addGenericGuiContainerHandler(VoidLinkConfigScreen.class, new IGuiContainerHandler<VoidLinkConfigScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(VoidLinkConfigScreen screen) {
                List<Rect2i> areas = new ArrayList<>();
                if (screen.blockPreviewBounds != null) areas.add(screen.blockPreviewBounds);
                if (screen.presetPanelBounds != null) areas.add(screen.presetPanelBounds);
                return areas;
            }
        });
        registration.addGenericGuiContainerHandler(TinyRedstoneLinkConfigScreen.class, new IGuiContainerHandler<TinyRedstoneLinkConfigScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(TinyRedstoneLinkConfigScreen screen) {
                List<Rect2i> areas = new ArrayList<>();
                if (screen.blockPreviewBounds != null) areas.add(screen.blockPreviewBounds);
                if (screen.presetPanelBounds != null) areas.add(screen.presetPanelBounds);
                return areas;
            }
        });
        registration.addGenericGuiContainerHandler(VectorThrusterLinkConfigScreen.class, new IGuiContainerHandler<VectorThrusterLinkConfigScreen>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(VectorThrusterLinkConfigScreen screen) {
                List<Rect2i> areas = new ArrayList<>();
                if (screen.blockPreviewBounds != null) areas.add(screen.blockPreviewBounds);
                if (screen.presetPanelBounds != null) areas.add(screen.presetPanelBounds);
                return areas;
            }
        });
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        List<ItemStack> symbolStacks = new ArrayList<>();
        for (var entry : BuiltInRegistries.ITEM.entrySet()) {
            ResourceLocation id = entry.getKey().location();
            if (!id.getNamespace().equals("frequency")) continue;
            String path = id.getPath();
            if (!path.startsWith("symbol_")) continue;
            if (path.equals("symbol_frame")) continue;
            if (path.equals("symbol_empty")) continue;

            symbolStacks.add(new ItemStack(entry.getValue()));
        }
        // Sort into the frequency mod's exact order
        symbolStacks.sort(Comparator.comparingInt(s -> {
            String p = s.getItem().builtInRegistryHolder().key().location().getPath();
            int idx = SYMBOL_NAMES.indexOf(p);
            return idx >= 0 ? idx : Integer.MAX_VALUE;
        }));
        if (!symbolStacks.isEmpty()) {
            jeiRuntime.getIngredientManager().addIngredientsAtRuntime(VanillaTypes.ITEM_STACK, symbolStacks);
        }
    }

    // ==================== Ghost ingredient handlers ====================

    /**
     * Shared slot-iteration logic for all link config screens.
     * Subclasses only specify the screen type.
     */
    private static class RedstoneLinkGhostHandler extends AbstractGhostHandler<RedstoneLinkConfigScreen> {}
    private static class VoidLinkGhostHandler extends AbstractGhostHandler<VoidLinkConfigScreen> {}
    private static class TinyRedstoneLinkGhostHandler extends AbstractGhostHandler<TinyRedstoneLinkConfigScreen> {}
    private static class VectorThrusterLinkGhostHandler extends AbstractGhostHandler<VectorThrusterLinkConfigScreen> {}

    private static abstract class AbstractGhostHandler<T extends AbstractLinkConfigScreen<?>> implements IGhostIngredientHandler<T> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(T screen, ITypedIngredient<I> typed, boolean start) {
            var stack = typed.getIngredient(VanillaTypes.ITEM_STACK);
            if (stack.isEmpty()) return List.of();
            ItemStack item = stack.get();
            List<Target<I>> targets = new ArrayList<>(10);
            // Frequency slots
            targets.add(new Target<>() {
                @Override public Rect2i getArea() { return screen.slot1Bounds; }
                @Override public void accept(I ing) { screen.updateFrequencySlot(0, item); }
            });
            targets.add(new Target<>() {
                @Override public Rect2i getArea() { return screen.slot2Bounds; }
                @Override public void accept(I ing) { screen.updateFrequencySlot(1, item); }
            });
            // Preset slots
            if (screen.presetPanel != null) {
                for (int row = 0; row < FrequencyPresetData.PRESET_COUNT; row++) {
                    for (int col = 0; col < FrequencyPresetData.SLOTS_PER_PRESET; col++) {
                        final int r = row;
                        final int c = col;
                        Rect2i bounds = screen.presetPanel.getSlotBounds(row, col);
                        if (bounds != null) {
                            targets.add(new Target<>() {
                                @Override public Rect2i getArea() { return bounds; }
                                @Override public void accept(I ing) {
                                    screen.presetPanel.getPresetData().setStack(r, c, item);
                                    net.neoforged.neoforge.network.PacketDistributor.sendToServer(
                                        new com.ggrgg.createredstonelinkgui.common.network.PresetSlotUpdatePayload(r, c, item));
                                }
                            });
                        }
                    }
                }
            }
            return targets;
        }
        @Override public void onComplete() {}
    }
}
