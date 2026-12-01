package com.ggrgg.createredstonelinkgui.unit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.junit.jupiter.api.Test;

/**
 * Proves the test pipeline itself works before any real assertions are written: JUnit runs
 * inside FML (the {@code junit} run type), so registries are already bootstrapped and
 * {@link ItemStack} needs no manual {@code Bootstrap.bootStrap()} call.
 *
 * <p>If {@link #registriesAreBootstrapped()} fails, the run type is not being applied — check
 * that {@code neoForge { unitTest { enable() } }} is still present in {@code build.gradle}.
 */
class PipelineSmokeTest {

    @Test
    void registriesAreBootstrapped() {
        assertNotNull(BuiltInRegistries.ITEM.getKey(Items.STONE));
        assertEquals("minecraft:stone", BuiltInRegistries.ITEM.getKey(Items.STONE).toString());
    }

    /**
     * {@code ItemStack} does not override {@code equals} — it is identity comparison. Every
     * stack comparison in these tests must go through {@link ItemStack#matches}, or
     * {@link ItemStack#isSameItemSameComponents} when counts matter. This test exists so that
     * mistake fails loudly instead of passing by accident on a literal.
     */
    @Test
    void itemStackEqualityIsIdentityNotContent() {
        ItemStack a = new ItemStack(Items.STONE);
        ItemStack b = new ItemStack(Items.STONE);

        assertTrue(ItemStack.matches(a, b), "matches() compares item and components");
        assertTrue(!a.equals(b), "equals() is identity; use matches() in tests");
    }
}