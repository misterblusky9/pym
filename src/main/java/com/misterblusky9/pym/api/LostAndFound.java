package com.misterblusky9.pym.api;

import com.misterblusky9.pym.internal.recovery.LostAndFoundMenu;
import com.misterblusky9.pym.internal.recovery.Recovery;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class LostAndFound {
    public interface Source {
        String mod();

        void tokens(ItemStack stack, Consumer<UUID> out);

        List<Entry> lost(MinecraftServer server, Set<UUID> held);

        boolean stillLost(Entry entry);

        ItemStack take(Entry entry);

        @Nullable Entry store(ServerLevel level, ItemStack stack);

        default @Nullable String creator(ItemStack stack) {
            return null;
        }
    }

    public record Entry(Source source, List<UUID> tokens, ServerLevel level, ItemStack item, boolean missing,
                        long modified) {
        public Entry {
            tokens = List.copyOf(tokens);
        }
    }

    public interface Packer {
        ItemStack icon(ServerLevel level, UUID subLevel, CompoundTag saved, double scale);

        @Nullable ItemStack pack(ServerPlayer player, ServerSubLevel subLevel);
    }

    public record Stored(ServerLevel level, CompoundTag saved) {}

    public static void packer(Packer packer) {
        Recovery.packer(packer);
    }

    public static @Nullable Stored stored(ServerPlayer viewer, UUID subLevel) {
        return viewer.containerMenu instanceof LostAndFoundMenu menu ? menu.stored(subLevel) : null;
    }

    public static void register(Source source) {
        Recovery.register(source);
    }

    public static void carriedIn(BiConsumer<ServerPlayer, Consumer<ItemStack>> slots) {
        Recovery.carriedIn(slots);
    }

    public static void open(ServerPlayer player, @Nullable String filter) {
        Recovery.open(player, filter, Recovery.View.LOST);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(String name) {
        return Recovery.command(name);
    }

    private LostAndFound() {}
}
