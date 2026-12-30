package com.misterblusky9.pym.internal.recovery;

import com.misterblusky9.pym.api.LostAndFound;
import com.misterblusky9.pym.internal.PymMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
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
    public static final String PLACE = "pym_last_place";

    public enum View { LOST, ALL, SUBLEVELS }

    private static final List<LostAndFound.Source> SOURCES = new CopyOnWriteArrayList<>();
    private static final List<BiConsumer<ServerPlayer, Consumer<ItemStack>>> SLOTS = new CopyOnWriteArrayList<>();

    private static @Nullable LostAndFound.Packer packer;

    public static void register(LostAndFound.Source source) {
        SOURCES.add(source);
    }

    public static void carriedIn(BiConsumer<ServerPlayer, Consumer<ItemStack>> slots) {
        SLOTS.add(slots);
    }

    public static void packer(LostAndFound.Packer by) {
        packer = by;
    }

    static @Nullable LostAndFound.Packer packer() {
        return packer;
    }

    static boolean idle() {
        return SOURCES.isEmpty();
    }

    static void tokens(ItemStack stack, Consumer<UUID> out) {
        for (LostAndFound.Source source : SOURCES) source.tokens(stack, out);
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
                .executes(context -> open(context.getSource(), null, View.LOST))
                .then(Commands.literal("all").executes(context -> open(context.getSource(), null, View.ALL)));
        if (packer != null) root.then(Commands.literal("sublevels")
                .executes(context -> open(context.getSource(), null, View.SUBLEVELS)));
        Set<String> mods = new TreeSet<>();
        for (LostAndFound.Source source : SOURCES) mods.add(source.mod());
        for (String mod : mods)
            root.then(Commands.literal(mod).executes(context -> open(context.getSource(), mod, View.LOST))
                    .then(Commands.literal("all").executes(context -> open(context.getSource(), mod, View.ALL))));
        return root;
    }

    private static int open(CommandSourceStack source, @Nullable String mod, View view) throws CommandSyntaxException {
        open(source.getPlayerOrException(), mod, view);
        return 1;
    }

    public static void open(ServerPlayer player, @Nullable String mod, View view) {
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> new LostAndFoundMenu(id, inventory, mod, view),
                Component.translatable("pym.recover.title")));
    }

    static boolean includes(@Nullable String mod, LostAndFound.Source source) {
        return mod == null || mod.equals(source.mod());
    }

    static List<LostAndFound.Entry> lost(MinecraftServer server, @Nullable String mod, View view) {
        LastSeen seen = LastSeen.get(server);
        seen.refresh(server);
        Set<UUID> held = held(server);
        List<LostAndFound.Entry> found = new ArrayList<>();
        for (LostAndFound.Source source : SOURCES) {
            if (!includes(mod, source)) continue;
            for (LostAndFound.Entry entry : source.lost(server, held))
                if (Collections.disjoint(entry.tokens(), held) && (view == View.ALL || !safe(seen, entry))) found.add(entry);
        }
        found.sort(Comparator.comparing(LostAndFound.Entry::missing)
                .thenComparing(LostAndFound.Entry::modified, Comparator.reverseOrder()));
        return found;
    }

    private static boolean safe(LastSeen seen, LostAndFound.Entry entry) {
        LastSeen.Place place = seen.of(entry.tokens());
        return place != null && place.safe();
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
        MinecraftServer server = entry.level().getServer();
        LastSeen.Place place = entry.source() instanceof StoredSubLevels ? null : LastSeen.get(server).of(entry.tokens());
        List<Component> lines = entry.source() instanceof StoredSubLevels stored ? List.of(stored.line(entry))
                : place == null ? List.of(LastSeen.line("unknown")) : place.lines();
        long time = place == null ? entry.modified() : Math.max(entry.modified(), place.time());
        CustomData.update(DataComponents.CUSTOM_DATA, shown, tag -> {
            if (entry.missing()) tag.putBoolean(MISSING, true);
            else if (time > 0L) tag.putLong(LAST_SEEN, time);
            ListTag saved = new ListTag();
            for (Component line : lines)
                saved.add(StringTag.valueOf(Component.Serializer.toJson(line, server.registryAccess())));
            tag.put(PLACE, saved);
        });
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
        tokens(stack, tokens::add);
        return !tokens.isEmpty();
    }

    private static Set<UUID> held(MinecraftServer server) {
        Set<UUID> held = new HashSet<>();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) carried(player, stack -> tokens(stack, held::add));
        return held;
    }

    static void carried(ServerPlayer player, Consumer<ItemStack> out) {
        Consumer<ItemStack> collect = stack -> {
            if (!stack.isEmpty()) out.accept(stack);
        };
        collect(player.getInventory(), collect);
        collect(player.getEnderChestInventory(), collect);
        collect.accept(player.containerMenu.getCarried());
        for (BiConsumer<ServerPlayer, Consumer<ItemStack>> slots : SLOTS) slots.accept(player, collect);
    }

    private static void collect(Container container, Consumer<ItemStack> collect) {
        for (int i = 0; i < container.getContainerSize(); i++) collect.accept(container.getItem(i));
    }

    private Recovery() {}
}
