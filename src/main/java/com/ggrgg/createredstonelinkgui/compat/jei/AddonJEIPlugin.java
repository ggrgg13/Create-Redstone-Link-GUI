package com.ggrgg.createredstonelinkgui.compat.jei;

import java.util.ArrayList;
import java.util.List;

import com.ggrgg.createredstonelinkgui.compat.frequency.FrequencyCompat;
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

        registration.addGenericGuiContainerHandler(RedstoneLinkConfigScreen.class, linkScreenExtraAreas());
        registration.addGenericGuiContainerHandler(VoidLinkConfigScreen.class, linkScreenExtraAreas());
        registration.addGenericGuiContainerHandler(TinyRedstoneLinkConfigScreen.class, linkScreenExtraAreas());
        registration.addGenericGuiContainerHandler(VectorThrusterLinkConfigScreen.class, linkScreenExtraAreas());
    }

    /**
     * The extra screen regions JEI must not draw over: the block preview and the preset panel.
     *
     * <p>One factory for all four link screens. Each previously carried its own anonymous
     * {@code IGuiContainerHandler} with the same two lines, so adding a fifth screen meant copying
     * a block rather than adding a registration.
     */
    private static <T extends AbstractLinkConfigScreen<?>> IGuiContainerHandler<T> linkScreenExtraAreas() {
        return new IGuiContainerHandler<>() {
            @Override
            public List<Rect2i> getGuiExtraAreas(T screen) {
                List<Rect2i> areas = new ArrayList<>(2);
                if (screen.blockPreviewBounds != null) areas.add(screen.blockPreviewBounds);
                if (screen.presetPanelBounds != null) areas.add(screen.presetPanelBounds);
                return areas;
            }
        };
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        // Upstream's own symbol lists, in its own order, for every tier (CMP-01). Empty when
        // Frequency Create is absent or unsupported, which simply adds no ingredients.
        List<ItemStack> symbolStacks = FrequencyCompat.selectableSymbols();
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
