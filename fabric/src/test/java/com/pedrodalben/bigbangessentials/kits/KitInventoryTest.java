package com.pedrodalben.bigbangessentials.kits;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;

class KitInventoryTest {
    @BeforeAll static void init() { SharedConstants.tryDetectVersion(); Bootstrap.bootStrap(); }

    @Test void partialFitDoesNotConsumeAnything() {
        var original = new ItemStack(Items.STONE, 63);
        var stack = new ItemStack(Items.STONE, 8);
        assertNull(KitInventory.plan(List.of(original), List.of(stack), 64));
        assertEquals(63, original.getCount());
        assertEquals(8, stack.getCount());
        var result = KitInventory.plan(List.of(original, ItemStack.EMPTY), List.of(stack), 64);
        assertEquals(64, result.getFirst().getCount());
        assertEquals(7, result.getLast().getCount());
    }

    @Test void honorsComponentsAndRejectsMissingLastSlot() {
        var original = new ItemStack(Items.STONE, 2);
        original.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("Nome"));
        assertNull(KitInventory.plan(List.of(original, ItemStack.EMPTY),
                List.of(new ItemStack(Items.STONE), new ItemStack(Items.TORCH)), 64));
        assertEquals(2, original.getCount());
    }
}
