package com.misterblusky9.pym.api.client;

import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

public final class LostAndFoundView {
    private static final List<Predicate<ItemStack>> INVISIBLE = new CopyOnWriteArrayList<>();

    public static void invisibleWhen(Predicate<ItemStack> test) {
        INVISIBLE.add(test);
    }

    public static boolean invisible(ItemStack stack) {
        for (Predicate<ItemStack> test : INVISIBLE) if (test.test(stack)) return true;
        return false;
    }

    private LostAndFoundView() {}
}
