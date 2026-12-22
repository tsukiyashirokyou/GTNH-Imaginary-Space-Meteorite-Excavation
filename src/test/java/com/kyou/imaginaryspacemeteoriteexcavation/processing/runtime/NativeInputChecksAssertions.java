package com.kyou.imaginaryspacemeteoriteexcavation.processing.runtime;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import appeng.util.item.AEItemStack;

/** Shares the native stocking tests' isolated AE2 registration and server thread. */
public final class NativeInputChecksAssertions {

    private NativeInputChecksAssertions() {}

    public static void compressedAndQuantumOffersMustMatchLiveAeSlots(ItemStack offer) {
        var actual = AEItemStack.create(offer);
        assertTrue(NativeInputChecks.matchesCompressedSlot(offer, actual));
        actual.decStackSize(1);
        assertFalse(NativeInputChecks.matchesCompressedSlot(offer, actual));
        actual.setStackSize(3_000_000_000L);
        offer.stackSize = Integer.MAX_VALUE;
        assertTrue(NativeInputChecks.matchesCompressedSlot(offer, actual));
        offer.setTagCompound(new NBTTagCompound());
        offer.getTagCompound()
            .setBoolean("changed", true);
        assertFalse(NativeInputChecks.matchesCompressedSlot(offer, actual));
        assertFalse(NativeInputChecks.matchesCompressedSlot(offer, null));
        assertFalse(NativeInputChecks.matchesCompressedSlot(null, actual));
        assertTrue(NativeInputChecks.matchesCompressedSlot(null, null));
    }
}
