package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.ggrgg.createredstonelinkgui.common.preset.FrequencyPresetData;

import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

/**
 * Covers the player attachment that backs the preset panel. This is the only place preset data
 * is persisted, so a serialisation regression here loses the player's saved frequencies on
 * relog — silently, since nothing validates the round-trip at runtime.
 */
class FrequencyPresetDataTest {

    private static final RegistryAccess REGISTRIES =
        RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    private static ItemStack redstone() {
        return new ItemStack(Items.REDSTONE);
    }

    private static ItemStack stone() {
        return new ItemStack(Items.STONE);
    }

    @Test
    void nbtRoundTripPreservesEveryPresetSlot() {
        FrequencyPresetData original = new FrequencyPresetData();
        original.setStack(0, 0, redstone());
        original.setStack(0, 1, stone());
        original.setStack(3, 1, redstone());

        CompoundTag tag = original.serializeNBT(REGISTRIES);

        FrequencyPresetData restored = new FrequencyPresetData();
        restored.deserializeNBT(REGISTRIES, tag);

        assertTrue(ItemStack.matches(redstone(), restored.getStack(0, 0)));
        assertTrue(ItemStack.matches(stone(), restored.getStack(0, 1)));
        assertTrue(ItemStack.matches(redstone(), restored.getStack(3, 1)),
            "last row must survive the round-trip");
        assertTrue(restored.getStack(1, 0).isEmpty(), "untouched slots must stay empty");
    }

    @Test
    void nbtRoundTripOfEmptyDataYieldsEmptyPresets() {
        FrequencyPresetData original = new FrequencyPresetData();
        CompoundTag tag = original.serializeNBT(REGISTRIES);

        FrequencyPresetData restored = new FrequencyPresetData();
        restored.setStack(0, 0, redstone());          // pre-fill, must be overwritten by the read
        restored.deserializeNBT(REGISTRIES, tag);

        for (int row = 0; row < FrequencyPresetData.PRESET_COUNT; row++) {
            assertTrue(restored.getStack(row, 0).isEmpty(), "row " + row + " slot 0 should be empty");
            assertTrue(restored.getStack(row, 1).isEmpty(), "row " + row + " slot 1 should be empty");
        }
    }

    @Test
    void stacksAreNormalisedToOneItem() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(0, 0, new ItemStack(Items.REDSTONE, 64));

        assertEquals(1, data.getStack(0, 0).getCount(), "ghost slots always hold exactly one item");
    }

    @Test
    void outOfRangePresetIndexIsIgnoredOnRead() {
        FrequencyPresetData data = new FrequencyPresetData();

        assertTrue(data.getStack(-1, 0).isEmpty());
        assertTrue(data.getStack(FrequencyPresetData.PRESET_COUNT, 0).isEmpty());
    }

    @Test
    void outOfRangePresetIndexIsIgnoredOnWrite() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(-1, 0, redstone());
        data.setStack(FrequencyPresetData.PRESET_COUNT, 0, redstone());

        for (int row = 0; row < FrequencyPresetData.PRESET_COUNT; row++) {
            assertTrue(data.getStack(row, 0).isEmpty(), "row " + row + " must be untouched");
        }
    }

    /**
     * Slot indices are 0 and 1 only. Anything else must not silently land in slot 1 — the
     * payload handler trusts whatever the client sends, so a buggy or hand-crafted packet with
     * {@code slotIndex = 2} previously overwrote the "Last" frequency of the preset.
     */
    @Test
    void outOfRangeSlotIndexIsRejected() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(0, 0, redstone());
        data.setStack(0, 1, redstone());

        data.setStack(0, 2, stone());
        data.setStack(0, -1, stone());

        assertTrue(ItemStack.matches(redstone(), data.getStack(0, 0)),
            "slot 0 must be untouched by an out-of-range write");
        assertTrue(ItemStack.matches(redstone(), data.getStack(0, 1)),
            "slot 1 must be untouched by an out-of-range write");
    }

    /**
     * {@code LinkBehaviour#readFromClipboard} requires both "First" and "Last" to exist, so an
     * empty slot must still be written as an (empty) compound rather than omitted.
     */
    @Test
    void clipboardTagAlwaysContainsBothKeys() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(1, 0, redstone());

        CompoundTag tag = data.getAsTag(1, REGISTRIES);

        assertTrue(tag.contains("First"), "clipboard tag needs a First key even when empty");
        assertTrue(tag.contains("Last"), "clipboard tag needs a Last key even when empty");
    }

    @Test
    void clipboardTagRoundTrip() {
        FrequencyPresetData source = new FrequencyPresetData();
        source.setStack(2, 0, redstone());
        source.setStack(2, 1, stone());

        FrequencyPresetData target = new FrequencyPresetData();
        target.setFromTag(2, source.getAsTag(2, REGISTRIES), REGISTRIES);

        assertTrue(ItemStack.matches(redstone(), target.getStack(2, 0)));
        assertTrue(ItemStack.matches(stone(), target.getStack(2, 1)));
    }

    @Test
    void tagListRoundTripCoversAllRows() {
        FrequencyPresetData source = new FrequencyPresetData();
        for (int row = 0; row < FrequencyPresetData.PRESET_COUNT; row++) {
            source.setStack(row, 0, redstone());
        }

        List<CompoundTag> tags = source.toTagList(REGISTRIES);
        assertEquals(FrequencyPresetData.PRESET_COUNT, tags.size(),
            "network sync must carry one tag per preset row");

        FrequencyPresetData target = new FrequencyPresetData();
        target.fromTagList(REGISTRIES, tags);

        for (int row = 0; row < FrequencyPresetData.PRESET_COUNT; row++) {
            assertTrue(ItemStack.matches(redstone(), target.getStack(row, 0)),
                "row " + row + " not restored from the tag list");
            assertTrue(target.getStack(row, 1).isEmpty());
        }
    }

    /**
     * A short list (fewer entries than rows) must not clear rows beyond it, and must not throw.
     */
    @Test
    void shortTagListLeavesRemainingRowsAlone() {
        FrequencyPresetData data = new FrequencyPresetData();
        data.setStack(3, 0, stone());

        FrequencyPresetData source = new FrequencyPresetData();
        source.setStack(0, 0, redstone());

        data.fromTagList(REGISTRIES, List.of(source.getAsTag(0, REGISTRIES)));

        assertTrue(ItemStack.matches(redstone(), data.getStack(0, 0)));
        assertTrue(ItemStack.matches(stone(), data.getStack(3, 0)),
            "rows past the end of the received list must be left untouched");
    }

    @Test
    void presetCountMatchesTheLayoutConstant() {
        // AbstractLinkMenu.PRESET_ROWS derives from this; the panel draws 4 rows.
        assertEquals(4, FrequencyPresetData.PRESET_COUNT);
        assertFalse(FrequencyPresetData.PRESET_COUNT <= 0);
    }
}