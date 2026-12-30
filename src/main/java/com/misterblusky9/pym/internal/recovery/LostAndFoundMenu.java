package com.misterblusky9.pym.internal.recovery;

import com.misterblusky9.pym.api.LostAndFound;
import com.misterblusky9.pym.internal.PymMod;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class LostAndFoundMenu extends AbstractContainerMenu {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, PymMod.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<LostAndFoundMenu>> TYPE = MENUS.register(
            "lost_and_found", () -> new MenuType<>(LostAndFoundMenu::new, FeatureFlags.VANILLA_SET));

    public static final int COLUMNS = 9;
    public static final int ROWS = 5;
    public static final int WINDOW = COLUMNS * ROWS;

    private final SimpleContainer window = new SimpleContainer(WINDOW);
    private final ContainerData data;
    private final @Nullable String mod;
    private final Player viewer;
    private final Recovery.View view;
    private @Nullable StoredSubLevels subLevels;
    private final List<LostAndFound.Entry> all = new ArrayList<>();
    private List<LostAndFound.Entry> entries = List.of();
    private String search = "";

    public LostAndFoundMenu(int id, Inventory inventory) {
        this(id, inventory, null, Recovery.View.LOST, new SimpleContainerData(2));
    }

    LostAndFoundMenu(int id, Inventory inventory, @Nullable String mod, Recovery.View view) {
        this(id, inventory, mod, view, new SimpleContainerData(2));
        if (inventory.player instanceof ServerPlayer viewer) {
            if (view == Recovery.View.SUBLEVELS) {
                subLevels = new StoredSubLevels();
                all.addAll(subLevels.find(viewer.server));
            } else all.addAll(Recovery.lost(viewer.server, mod, view));
        }
        refresh(inventory.player);
    }

    private LostAndFoundMenu(int id, Inventory inventory, @Nullable String mod, Recovery.View view,
                             ContainerData data) {
        super(TYPE.get(), id);
        this.view = view;
        this.mod = mod;
        this.data = data;
        this.viewer = inventory.player;
        for (int row = 0; row < ROWS; row++)
            for (int column = 0; column < COLUMNS; column++)
                addSlot(new Shown(window, column + row * COLUMNS, 9 + column * 18, 18 + row * 18));
        for (int row = 0; row < 3; row++)
            for (int column = 0; column < 9; column++)
                addSlot(new Slot(inventory, column + row * 9 + 9, 9 + column * 18, 112 + row * 18));
        for (int column = 0; column < 9; column++)
            addSlot(new Slot(inventory, column, 9 + column * 18, 170));
        addDataSlots(data);
    }

    public int count() {
        return data.get(0);
    }

    public int row() {
        return data.get(1);
    }

    public int rows() {
        return Math.max(0, (count() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private void refresh(Player player) {
        if (!(player instanceof ServerPlayer)) return;
        entries = all.stream().filter(entry -> Recovery.matches(entry, search)).toList();
        data.set(0, entries.size());
        data.set(1, Math.min(row(), rows()));
        for (int i = 0; i < WINDOW; i++) {
            int index = row() * COLUMNS + i;
            window.setItem(i, index < entries.size() ? Recovery.shown(entries.get(index)) : ItemStack.EMPTY);
        }
    }

    public void search(String text) {
        search = text.toLowerCase(Locale.ROOT).trim();
        data.set(1, 0);
        refresh(viewer);
    }

    @Override
    public boolean clickMenuButton(Player player, int row) {
        data.set(1, Math.max(0, row));
        refresh(player);
        return true;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (slot < 0 || slot >= WINDOW) {
            super.clicked(slot, button, type, player);
            return;
        }
        if (!(player instanceof ServerPlayer viewer)) return;
        if (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE) {
            if (view == Recovery.View.SUBLEVELS) {
                int index = row() * COLUMNS + slot;
                if (getCarried().isEmpty() && index < entries.size()) pluck(viewer, entries.get(index), type);
            } else if (!getCarried().isEmpty()) {
                deposit(viewer, getCarried());
                setCarried(ItemStack.EMPTY);
            } else {
                int index = row() * COLUMNS + slot;
                LostAndFound.Entry entry = index < entries.size() ? entries.get(index) : null;
                if (entry != null) all.remove(entry);
                if (entry != null && Recovery.stillLost(entry)) {
                    ItemStack item = Recovery.take(entry);
                    if (type == ClickType.PICKUP) setCarried(item);
                    else if (!viewer.getInventory().add(item)) viewer.drop(item, false);
                }
            }
        }
        refresh(viewer);
        sendAllDataToRemote();
    }

    private void pluck(ServerPlayer viewer, LostAndFound.Entry entry, ClickType type) {
        all.remove(entry);
        subLevels.pluck(viewer, entry, item -> {
            if (item.isEmpty()) all.addFirst(entry);
            else {
                all.removeIf(other -> subLevels.taken(other));
                if (type == ClickType.PICKUP && viewer.containerMenu == this && getCarried().isEmpty()) setCarried(item);
                else if (!viewer.getInventory().add(item)) viewer.drop(item, false);
            }
            if (viewer.containerMenu != this) return;
            refresh(viewer);
            sendAllDataToRemote();
        });
    }

    public @Nullable LostAndFound.Stored stored(UUID subLevel) {
        return subLevels == null ? null : subLevels.stored(subLevel);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (index < WINDOW || view == Recovery.View.SUBLEVELS || !(player instanceof ServerPlayer viewer) || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        if (!Recovery.carries(stack)) return ItemStack.EMPTY;
        deposit(viewer, stack);
        slot.set(ItemStack.EMPTY);
        refresh(viewer);
        return ItemStack.EMPTY;
    }

    private void deposit(ServerPlayer viewer, ItemStack stack) {
        LostAndFound.Entry stored = Recovery.store(viewer.serverLevel(), stack, mod);
        if (stored == null) return;
        LastSeen.get(viewer.server).deleted(stored.tokens(), viewer.getGameProfile().getName());
        all.removeIf(entry -> !Collections.disjoint(entry.tokens(), stored.tokens()));
        all.addFirst(stored);
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    private static final class Shown extends Slot {
        private Shown(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
