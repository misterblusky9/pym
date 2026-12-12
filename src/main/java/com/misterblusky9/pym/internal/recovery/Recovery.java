package com.misterblusky9.pym.internal.recovery;

import com.misterblusky9.pym.api.LostAndFound;
import com.misterblusky9.pym.internal.PymMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

@EventBusSubscriber(modid = PymMod.MOD_ID)
public final class Recovery {
    public static final String LAST_SEEN = "pym_last_seen";
    public static final String MISSING = "pym_data_not_found";

    private static final List<LostAndFound.Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<ServerPlayer, Consumer<ItemStack>>> SLOTS = new CopyOnWriteArrayList<>();

    public static void register(LostAndFound.Source source) {
        SOURCES.add(source);
    }

    public static void carriedIn(BiConsumer<ServerPlayer, Consumer<ItemStack>> slots) {
        SLOTS.add(slots);
    }

    @SubscribeEvent
    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("pym")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(command("recover")));
        event.getDispatcher().register(command("lostandfound")
                .requires(source -> source.hasPermission(Commands.LEVEL_GAMEMASTERS)));
    }

    public static LiteralArgumentBuilder<CommandSourceStack> command(String name) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal(name)
                .executes(context -> open(context.getSource(), null));
        Set<String> mods = new TreeSet<>();
        for (LostAndFound.Source source : SOURCES) mods.add(source.mod());
        for (String mod : mods)
            root.then(Commands.literal(mod).executes(context -> open(context.getSource(), mod)));
        return root;
    }

    private static int open(CommandSourceStack source, @Nullable String mod) throws CommandSyntaxException {
        open(source.getPlayerOrException(), mod);
        return 1;
    }

    public static void open(ServerPlayer player, @Nullable String mod) {
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new LostAndFoundMenu(id, inventory, mod),
                Component.translatable("pym.recover.title")));
    }

    static boolean includes(@Nullable String mod, LostAndFound.Source source) {
        return mod == null || mod.equals(source.mod());
    }

    static List<LostAndFound.Entry> lost(MinecraftServer server, @Nullable String mod) {
        Set<UUID> held = held(server);
        List<LostAndFound.Entry> found = new ArrayList<>();
        for (LostAndFound.Source source : SOURCES) {
            if (!includes(mod, source)) continue;
            for (LostAndFound.Entry entry : source.lost(server, held))
                if (Collections.disjoint(entry.tokens(), held)) found.add(entry);
        }
        found.sort(Comparator.comparing(LostAndFound.Entry::missing)
                .thenComparing(LostAndFound.Entry::modified, Comparator.reverseOrder()));
        return found;
    }

    static boolean matches(LostAndFound.Entry entry, String search) {
        if (search.isEmpty()) return true;
        if (entry.item().getHoverName().getString().toLowerCase(Locale.ROOT).contains(search)) return true;
        String creator = entry.source().creator(entry.item());
        if (creator != null && creator.toLowerCase(Locale.ROOT).contains(search)) return true;
        for (UUID token : entry.tokens()) if (token.toString().startsWith(search)) return true;
        return false;
    }

    static boolean stillLost(LostAndFound.Entry entry) {
        return entry.source().stillLost(entry)
                && Collections.disjoint(entry.tokens(), held(entry.level().getServer()));
    }

    static ItemStack shown(LostAndFound.Entry entry) {
        ItemStack shown = entry.item().copy();
        if (entry.missing()) CustomData.update(DataComponents.CUSTOM_DATA, shown, tag -> tag.putBoolean(MISSING, true));
        else if (entry.modified() > 0L) CustomData.update(DataComponents.CUSTOM_DATA, shown,
                tag -> tag.putLong(LAST_SEEN, entry.modified()));
        return shown;
    }

    static ItemStack take(LostAndFound.Entry entry) {
        return entry.source().take(entry);
    }

    static @Nullable LostAndFound.Entry store(ServerLevel level, ItemStack stack, @Nullable String mod) {
        for (LostAndFound.Source source : SOURCES) {
            LostAndFound.Entry stored = source.store(level, stack);
            if (stored != null) return includes(mod, source) ? stored : null;
        }
        return null;
    }

    static boolean carries(ItemStack stack) {
        Set<UUID> tokens = new HashSet<>();
        for (LostAndFound.Source source : SOURCES) source.tokens(stack, tokens::add);
        return !tokens.isEmpty();
    }

    private static Set<UUID> held(MinecraftServer server) {
        Set<UUID> held = new HashSet<>();
        Consumer<ItemStack> collect = stack -> {
            if (stack.isEmpty()) return;
            for (LostAndFound.Source source : SOURCES) source.tokens(stack, held::add);
        };
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            collect(player.getInventory(), collect);
            collect(player.getEnderChestInventory(), collect);
            collect.accept(player.containerMenu.getCarried());
            for (BiConsumer<ServerPlayer, Consumer<ItemStack>> slots : SLOTS) slots.accept(player, collect);
        }
        return held;
    }

    private static void collect(Container container, Consumer<ItemStack> collect) {
        for (int i = 0; i < container.getContainerSize(); i++) collect.accept(container.getItem(i));
    }

    private Recovery() {}
}
