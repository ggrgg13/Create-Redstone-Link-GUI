package com.ggrgg.createredstonelinkgui.common.network;

import com.ggrgg.createredstonelinkgui.common.VoidLinkHelper;
import com.ggrgg.createredstonelinkgui.common.TinyRedstoneCreateCompatibility;
import com.ggrgg.createredstonelinkgui.common.menu.FrequencyHelper;
import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;
import com.ggrgg.createredstonelinkgui.compat.propulsion.VectorThrusterHelper;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Builds the {@link SymbolTarget} for a picker request.
 *
 * <p>Reads are best-effort ({@code ItemStack.EMPTY} when the block or behaviour is gone); writes go
 * through the same guarded entry points the ordinary payloads use, so a pick can never bypass a
 * permission check that a normal edit would have gone through.
 */
public final class SymbolTargets {

    private SymbolTargets() {
    }

    /**
     * Public for the CMP-01 audit gametest, which builds the same target the payload builds so it
     * can drive the pick without a client connection.
     */
    public static SymbolTarget create(ServerPlayer player, OpenSymbolPickerPayload payload) {
        return switch (payload.kind()) {
            case OpenSymbolPickerPayload.KIND_PRESET -> new PresetTarget(player, payload.slotIndex());
            case OpenSymbolPickerPayload.KIND_TINY -> new TinyTarget(player, payload);
            case OpenSymbolPickerPayload.KIND_VECTOR -> new VectorTarget(player, payload);
            default -> new LinkTarget(player, payload.pos(), payload.slotIndex());
        };
    }

    private record LinkTarget(ServerPlayer player, BlockPos pos, int slot) implements SymbolTarget {

        @Override
        public ItemStack current() {
            Level level = player.level();
            var be = level.getBlockEntity(pos);
            if (be == null) {
                return ItemStack.EMPTY;
            }
            LinkBehaviour behaviour = BlockEntityBehaviour.get(be, LinkBehaviour.TYPE);
            if (behaviour != null) {
                return FrequencyHelper.getFrequencyItem(behaviour, slot);
            }
            Object voidLink = VoidLinkHelper.getBehaviour(level, pos);
            return voidLink == null ? ItemStack.EMPTY : FrequencyHelper.getFrequencyItem(voidLink, slot);
        }

        @Override
        public boolean apply(ItemStack symbol) {
            return RedstoneLinkFrequencyPayload.applyFromPicker(player, pos, slot, symbol);
        }
    }

    private record PresetTarget(ServerPlayer player, int flatIndex) implements SymbolTarget {

        private int presetIndex() {
            return flatIndex / 2;
        }

        private int slot() {
            return flatIndex % 2;
        }

        @Override
        public ItemStack current() {
            return FrequencyPresetData.get(player).getStack(presetIndex(), slot());
        }

        @Override
        public boolean apply(ItemStack symbol) {
            return PresetSlotUpdatePayload.applyFromPicker(player, presetIndex(), slot(), symbol);
        }
    }

    private record TinyTarget(ServerPlayer player, OpenSymbolPickerPayload payload) implements SymbolTarget {

        @Override
        public ItemStack current() {
            Object cell = TinyRedstoneCreateCompatibility.findCell(
                player.level(), payload.pos(), payload.cellIndex());
            if (cell == null) {
                return ItemStack.EMPTY;
            }
            return payload.slotIndex() == 0
                ? TinyRedstoneCreateCompatibility.getFreq1(cell)
                : TinyRedstoneCreateCompatibility.getFreq2(cell);
        }

        @Override
        public boolean apply(ItemStack symbol) {
            return TinyLinkFreqUpdatePayload.applyFromPicker(player, payload.pos(), payload.cellIndex(),
                payload.transmitter(), payload.slotIndex(), symbol);
        }
    }

    private record VectorTarget(ServerPlayer player, OpenSymbolPickerPayload payload) implements SymbolTarget {

        @Override
        public ItemStack current() {
            Object behaviour = VectorThrusterHelper.getBehaviour(
                player.level(), payload.pos(), payload.sideKey());
            return behaviour == null
                ? ItemStack.EMPTY
                : VectorThrusterHelper.getFrequency(behaviour, payload.slotIndex() == 0);
        }

        @Override
        public boolean apply(ItemStack symbol) {
            return VectorThrusterFrequencyPayload.applyFromPicker(player, payload.pos(),
                payload.slotIndex(), payload.sideKey(), symbol);
        }
    }
}
