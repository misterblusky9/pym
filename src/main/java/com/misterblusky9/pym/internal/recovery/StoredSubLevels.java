package com.misterblusky9.pym.internal.recovery;

import com.misterblusky9.pym.api.LostAndFound;
import com.misterblusky9.pym.api.Plots;
import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.internal.mixin.sable.HoldingChunkMapAccessor;
import com.misterblusky9.pym.internal.mixin.sable.SubLevelStorageAccessor;
import com.misterblusky9.pym.internal.scale.ScalePersistence;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import dev.ryanhcode.sable.sublevel.storage.HoldingSubLevel;
import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import dev.ryanhcode.sable.sublevel.storage.region.SubLevelStorageFile;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3dc;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

public final class StoredSubLevels implements LostAndFound.Source {
    private static final SubLevelLoadingTicketType<Unit> TICKET = new SubLevelLoadingTicketType<>(
            ResourceLocation.fromNamespaceAndPath(Pym.MOD_ID, "lost_and_found"), Codec.unit(Unit.INSTANCE));
    private static final String CHUNKS = ".slvlr";
    private static final String DATA = ".slvls";
    private static final int REGION = 32;
    private static final int SETTLE_TICKS = 10;
    private static final int GIVE_UP_TICKS = 200;
    private static final List<Plucking> PLUCKING = new ArrayList<>();

    private record Found(ServerLevel level, UUID id, ChunkPos chunk, @Nullable GlobalSavedSubLevelPointer pointer,
                         boolean stray, long plot, GlobalPos at) {}

    private static final class Plucking {
        private final ServerPlayer player;
        private final ServerSubLevel subLevel;
        private final Consumer<ItemStack> done;
        private int age;
        private int ready;

        private Plucking(ServerPlayer player, ServerSubLevel subLevel, Consumer<ItemStack> done) {
            this.player = player;
            this.subLevel = subLevel;
            this.done = done;
        }
    }

    private final Map<UUID, Found> found = new HashMap<>();
    private final Set<UUID> loaded = new HashSet<>();

    List<LostAndFound.Entry> find(MinecraftServer server) {
        List<LostAndFound.Entry> strays = new ArrayList<>();
        List<LostAndFound.Entry> unloaded = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            if (container != null) find(level, container, strays, unloaded);
        }
        strays.addAll(unloaded);
        return strays;
    }

    private void find(ServerLevel level, ServerSubLevelContainer container, List<LostAndFound.Entry> strays,
                      List<LostAndFound.Entry> unloaded) {
        SubLevelHoldingChunkMap map = container.getHoldingChunkMap();
        HoldingChunkMapAccessor chunks = (HoldingChunkMapAccessor) map;
        Set<UUID> seen = new HashSet<>();
        for (ServerSubLevel live : container.getAllSubLevels()) seen.add(live.getUniqueId());
        for (SubLevelHoldingChunk chunk : chunks.pym$getLoadedChunks().values())
            for (HoldingSubLevel held : chunk.getLoadedHoldingSubLevels())
                if (seen.add(held.data().uuid()))
                    add(level, held.data(), chunk.getChunkPos(), held.pointer(), false, unloaded);
        Set<GlobalSavedSubLevelPointer> read = new HashSet<>(chunks.pym$getQueuedDeletion());
        File folder = map.getStorage().getFolder().toFile();
        for (int[] region : files(folder, CHUNKS, 2)) {
            for (int i = 0; i < REGION * REGION; i++) {
                ChunkPos pos = new ChunkPos(region[0] * REGION + i % REGION, region[1] * REGION + i / REGION);
                SubLevelHoldingChunk open = chunks.pym$getLoadedChunks().get(pos.toLong());
                SubLevelHoldingChunk chunk = open != null ? open : map.getStorage().attemptLoadHoldingChunk(pos);
                if (chunk == null) continue;
                for (SavedSubLevelPointer local : List.copyOf(chunk.getSubLevelPointers())) {
                    GlobalSavedSubLevelPointer pointer =
                            new GlobalSavedSubLevelPointer(pos, local.storageIndex(), local.subLevelIndex());
                    SubLevelData data = read.contains(pointer) ? null : read(map, pointer);
                    read.add(key(pointer));
                    if (data != null && seen.add(data.uuid()))
                        add(level, data, pos, pointer, open != null, open != null ? strays : unloaded);
                }
            }
        }
        for (GlobalSavedSubLevelPointer queued : chunks.pym$getQueuedDeletion()) read.add(key(queued));
        for (int[] region : files(folder, DATA, 3)) {
            ChunkPos corner = new ChunkPos(region[0] * REGION, region[1] * REGION);
            SubLevelStorageFile file = ((SubLevelStorageAccessor) map.getStorage()).pym$getFile(corner, region[2]);
            for (int i = 0; i < file.getTotalIndexCapacity(); i++) {
                GlobalSavedSubLevelPointer pointer = new GlobalSavedSubLevelPointer(corner, (short) region[2], (short) i);
                if (read.contains(pointer)) continue;
                SubLevelData data = read(map, pointer);
                if (data != null && seen.add(data.uuid())) add(level, data, corner, pointer, true, strays);
            }
        }
    }

    private static List<int[]> files(File folder, String extension, int numbers) {
        List<int[]> files = new ArrayList<>();
        String[] names = folder.list((directory, name) -> name.startsWith("r.") && name.endsWith(extension));
        if (names == null) return files;
        for (String name : names) {
            String[] parts = name.substring(2, name.length() - extension.length()).split("\\.");
            if (parts.length != numbers) continue;
            try {
                int[] parsed = new int[numbers];
                for (int i = 0; i < numbers; i++) parsed[i] = Integer.parseInt(parts[i]);
                files.add(parsed);
            } catch (NumberFormatException ignored) {
            }
        }
        return files;
    }

    private static GlobalSavedSubLevelPointer key(GlobalSavedSubLevelPointer pointer) {
        return new GlobalSavedSubLevelPointer(new ChunkPos(pointer.chunkPos().getRegionX() * REGION,
                pointer.chunkPos().getRegionZ() * REGION), pointer.storageIndex(), pointer.subLevelIndex());
    }

    private static @Nullable SubLevelData read(SubLevelHoldingChunkMap map, GlobalSavedSubLevelPointer pointer) {
        try {
            CompoundTag tag = ((SubLevelStorageAccessor) map.getStorage())
                    .pym$getFile(pointer.chunkPos(), pointer.storageIndex()).read(pointer.subLevelIndex());
            return tag == null || !tag.hasUUID("uuid") ? null : SubLevelSerializer.fromData(tag);
        } catch (Exception exception) {
            LogUtils.getLogger().error("Could not read a stored sublevel at {}", pointer, exception);
            return null;
        }
    }

    private void add(ServerLevel level, SubLevelData data, ChunkPos chunk, @Nullable GlobalSavedSubLevelPointer pointer,
                     boolean stray, List<LostAndFound.Entry> to) {
        CompoundTag plot = data.fullTag().getCompound("plot");
        Vector3dc position = data.pose().position();
        found.put(data.uuid(), new Found(level, data.uuid(), chunk, pointer, stray,
                ChunkPos.asLong(plot.getInt("plot_x"), plot.getInt("plot_z")),
                GlobalPos.of(level.dimension(), BlockPos.containing(position.x(), position.y(), position.z()))));
        to.add(new LostAndFound.Entry(this, List.of(data.uuid()), level,
                Recovery.packer().icon(level, data.uuid(), data.fullTag(),
                ScalePersistence.savedScale(data.fullTag().getCompound("user_data"))), false, 0L));
    }

    Component line(LostAndFound.Entry entry) {
        Found stored = found.get(entry.tokens().getFirst());
        return LastSeen.line(stored.stray() ? "lost" : "unloaded", LastSeen.position(stored.at()));
    }

    @Nullable LostAndFound.Stored stored(UUID id) {
        Found stored = found.get(id);
        if (stored == null) return null;
        SubLevelData data = data(stored);
        return data == null ? null : new LostAndFound.Stored(stored.level(), data.fullTag().copy());
    }

    private static @Nullable SubLevelData data(Found stored) {
        ServerSubLevelContainer container = SubLevelContainer.getContainer(stored.level());
        if (container.getSubLevel(stored.id()) != null) return null;
        SubLevelHoldingChunkMap map = container.getHoldingChunkMap();
        HoldingSubLevel held = map.getHoldingSubLevel(stored.id());
        if (held != null) return held.data();
        if (stored.pointer() != null) {
            SubLevelData data = read(map, stored.pointer());
            if (data != null && data.uuid().equals(stored.id())) return data;
        }
        SubLevelHoldingChunk chunk = map.getStorage().attemptLoadHoldingChunk(stored.chunk());
        if (chunk == null) return null;
        for (SavedSubLevelPointer local : chunk.getSubLevelPointers()) {
            SubLevelData data = read(map, new GlobalSavedSubLevelPointer(stored.chunk(), local.storageIndex(), local.subLevelIndex()));
            if (data != null && data.uuid().equals(stored.id())) return data;
        }
        return null;
    }

    boolean taken(LostAndFound.Entry entry) {
        UUID id = entry.tokens().getFirst();
        return loaded.contains(id) && SubLevelContainer.getContainer(entry.level()).getSubLevel(id) == null
                && SubLevelContainer.getContainer(entry.level()).getHoldingChunkMap().getHoldingSubLevel(id) == null;
    }

    void pluck(ServerPlayer player, LostAndFound.Entry entry, Consumer<ItemStack> done) {
        Found stored = found.get(entry.tokens().getFirst());
        SubLevelData data = stored == null ? null : data(stored);
        if (data == null) return;
        ServerSubLevelContainer container = SubLevelContainer.getContainer(stored.level());
        boolean started = stored.stray() ? loadStray(container, stored, data) : loadStored(container, stored);
        if (!started || !(container.getSubLevel(stored.id()) instanceof ServerSubLevel subLevel)) {
            done.accept(ItemStack.EMPTY);
            return;
        }
        loaded.add(stored.id());
        container.addForceLoadTicket(subLevel, TICKET, Unit.INSTANCE);
        PLUCKING.add(new Plucking(player, subLevel, done));
    }

    private boolean loadStored(ServerSubLevelContainer container, Found stored) {
        SubLevelHoldingChunkMap map = container.getHoldingChunkMap();
        HoldingChunkMapAccessor chunks = (HoldingChunkMapAccessor) map;
        ChunkPos at = stored.chunk();
        for (SubLevelHoldingChunk chunk : chunks.pym$getLoadedChunks().values())
            for (HoldingSubLevel held : chunk.getLoadedHoldingSubLevels())
                if (held.data().uuid().equals(stored.id())) at = chunk.getChunkPos();
        if (chunks.pym$loadChunk(at, false) == null) return false;
        HoldingSubLevel root = map.getHoldingSubLevel(stored.id());
        if (root == null) return false;
        List<UUID> members = new ArrayList<>(root.data().dependencies());
        members.add(stored.id());
        for (UUID member : members) {
            HoldingSubLevel held = map.getHoldingSubLevel(member);
            if (held == null) continue;
            CompoundTag plot = held.data().fullTag().getCompound("plot");
            if (container.getSubLevel(member) != null
                    || container.getSubLevel(plot.getInt("plot_x"), plot.getInt("plot_z")) != null) return false;
        }
        map.snatchAndLoad(new GlobalSavedSubLevelPointer(at, (short) 0, (short) 0), stored.id());
        loaded.addAll(members);
        return true;
    }

    private boolean loadStray(ServerSubLevelContainer container, Found stored, SubLevelData data) {
        CompoundTag plot = data.fullTag().getCompound("plot");
        int x = plot.getInt("plot_x");
        int z = plot.getInt("plot_z");
        boolean crowded = container.getSubLevel(x, z) != null;
        for (Found other : found.values())
            if (other != stored && other.level() == stored.level() && !other.stray() && other.plot() == stored.plot()) crowded = true;
        if (crowded) {
            int[] slot = Plots.free(container, x, z);
            if (slot == null) return false;
            Plots.rebase(plot, stored.level(), stored.level(), slot[0], slot[1]);
        }
        container.getHoldingChunkMap().loadHoldingSubLevel(new HoldingSubLevel(data, stored.pointer()));
        return true;
    }

    public static void tick(ServerTickEvent.Post event) {
        for (Plucking plucking : List.copyOf(PLUCKING)) {
            ServerSubLevel subLevel = plucking.subLevel;
            if (subLevel.isRemoved() || plucking.player.hasDisconnected() || ++plucking.age > GIVE_UP_TICKS) {
                finish(plucking, ItemStack.EMPTY);
                continue;
            }
            ServerLevel level = subLevel.getLevel();
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            for (ServerSubLevel member : SubLevelHelper.getLoadingDependencyChain(subLevel))
                container.physicsSystem().getPipeline().resetVelocity(member);
            boolean ready = true;
            for (PlotChunkHolder chunk : subLevel.getPlot().getLoadedChunks())
                ready &= level.areEntitiesLoaded(chunk.getPos().toLong());
            if (!ready || ++plucking.ready < SETTLE_TICKS) continue;
            ItemStack packed = Recovery.packer().pack(plucking.player, subLevel);
            finish(plucking, packed == null ? ItemStack.EMPTY : packed);
        }
    }

    private static void finish(Plucking plucking, ItemStack packed) {
        PLUCKING.remove(plucking);
        release(plucking);
        plucking.done.accept(packed);
    }

    private static void release(Plucking plucking) {
        ServerSubLevel subLevel = plucking.subLevel;
        SubLevelContainer.getContainer(subLevel.getLevel()).removeForceLoadTicket(subLevel, TICKET, Unit.INSTANCE);
    }

    public static void stopping(ServerStoppingEvent event) {
        for (Iterator<Plucking> all = PLUCKING.iterator(); all.hasNext(); all.remove()) release(all.next());
    }

    @Override
    public String mod() {
        return Pym.MOD_ID;
    }

    @Override
    public void tokens(ItemStack stack, Consumer<UUID> out) {}

    @Override
    public List<LostAndFound.Entry> lost(MinecraftServer server, Set<UUID> held) {
        return List.of();
    }

    @Override
    public boolean stillLost(LostAndFound.Entry entry) {
        return stored(entry.tokens().getFirst()) != null;
    }

    @Override
    public ItemStack take(LostAndFound.Entry entry) {
        return ItemStack.EMPTY;
    }

    @Override
    public @Nullable LostAndFound.Entry store(ServerLevel level, ItemStack stack) {
        return null;
    }
}
