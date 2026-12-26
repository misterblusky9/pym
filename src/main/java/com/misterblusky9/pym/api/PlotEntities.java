package com.misterblusky9.pym.api;

import com.misterblusky9.pym.internal.mixin.sable.EntitySectionManagerAccessor;
import com.misterblusky9.pym.internal.mixin.sable.EntityStorageAccessor;
import com.misterblusky9.pym.internal.mixin.sable.ServerLevelEntitiesAccessor;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.api.entity.EntitySubLevelUtil;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.entity.ChunkEntities;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletionException;

public final class PlotEntities {
    private static final String ENTITIES = "Entities";
    private static final String PASSENGERS = "Passengers";
    private static final String ID = "UUID";

    public static int copy(ServerLevel level, int fromX, int fromZ, CompoundTag plot) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) return 0;
        int toX = plot.getInt("plot_x");
        int toZ = plot.getInt("plot_z");
        Vec3i delta = Plots.delta(level, fromX, fromZ, level, toX, toZ);
        Map<ChunkPos, ListTag> copies = new LinkedHashMap<>();
        Map<UUID, UUID> fresh = new HashMap<>();
        int copied = 0;
        for (ChunkPos local : chunks(plot)) {
            ListTag entities = read(level, global(container, fromX, fromZ, local));
            for (int i = 0; i < entities.size(); i++) {
                shift(entities.getCompound(i), delta);
                renew(entities.getCompound(i), fresh);
            }
            copies.put(global(container, toX, toZ, local), entities);
            copied += entities.size();
        }
        for (Map.Entry<ChunkPos, ListTag> entry : copies.entrySet()) {
            for (Tag entity : entry.getValue()) relabel((CompoundTag) entity, fresh);
            write(level, entry.getKey(), entry.getValue());
        }
        return copied;
    }

    public static void clear(ServerLevel level, CompoundTag plot) {
        SubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        for (ChunkPos local : chunks(plot))
            write(level, global(container, plot.getInt("plot_x"), plot.getInt("plot_z"), local), new ListTag());
    }

    private static List<ChunkPos> chunks(CompoundTag plot) {
        List<ChunkPos> chunks = new ArrayList<>();
        for (String key : plot.getCompound("chunks").getAllKeys()) chunks.add(new ChunkPos(Long.parseLong(key)));
        return chunks;
    }

    private static ChunkPos global(SubLevelContainer container, int plotX, int plotZ, ChunkPos local) {
        int shift = container.getLogPlotSize();
        return new ChunkPos((container.getOrigin().x + plotX << shift) + local.x,
                (container.getOrigin().y + plotZ << shift) + local.z);
    }

    private static ListTag read(ServerLevel level, ChunkPos chunk) {
        PersistentEntitySectionManager<Entity> manager = manager(level);
        Map<UUID, CompoundTag> found = new LinkedHashMap<>();
        if (!manager.areEntitiesLoaded(chunk.toLong())) {
            for (Tag tag : stored(level, chunk)) {
                CompoundTag entity = (CompoundTag) tag;
                if (entity.hasUUID(ID)) found.put(entity.getUUID(ID), entity);
            }
        }
        sections(manager).pym$getSections().getExistingSectionsInChunk(chunk.toLong())
                .flatMap(section -> section.getEntities()).toList().forEach(entity -> {
                    if (!entity.shouldBeSaved() || EntitySubLevelUtil.shouldKick(entity)) return;
                    CompoundTag saved = new CompoundTag();
                    if (!entity.save(saved)) return;
                    Set<UUID> kicked = new HashSet<>();
                    for (Entity rider : entity.getIndirectPassengers())
                        if (EntitySubLevelUtil.shouldKick(rider)) kicked.add(rider.getUUID());
                    if (!kicked.isEmpty()) unseat(saved, kicked);
                    found.put(entity.getUUID(), saved.copy());
                });
        ListTag entities = new ListTag();
        entities.addAll(found.values());
        return entities;
    }

    private static ListTag stored(ServerLevel level, ChunkPos chunk) {
        if (!(sections(manager(level)).pym$getStorage() instanceof EntityStorageAccessor storage)) return new ListTag();
        try {
            return storage.pym$getRegions().read(chunk).join()
                    .map(tag -> storage.pym$getRegions().upgradeChunkTag(tag, -1).getList(ENTITIES, Tag.TAG_COMPOUND).copy())
                    .orElseGet(ListTag::new);
        } catch (CompletionException exception) {
            LogUtils.getLogger().error("Could not read the entities of plot chunk {}", chunk, exception);
            return new ListTag();
        }
    }

    private static void write(ServerLevel level, ChunkPos chunk, ListTag entities) {
        var target = sections(manager(level)).pym$getStorage();
        if (entities.isEmpty()) {
            target.storeEntities(new ChunkEntities<>(chunk, List.of()));
            return;
        }
        if (!(target instanceof EntityStorageAccessor storage)) return;
        CompoundTag tag = NbtUtils.addCurrentDataVersion(new CompoundTag());
        tag.put(ENTITIES, entities);
        tag.put("Position", new IntArrayTag(new int[] {chunk.x, chunk.z}));
        storage.pym$getRegions().write(chunk, tag).exceptionally(exception -> {
            LogUtils.getLogger().error("Could not store the entities of plot chunk {}", chunk, exception);
            return null;
        });
        storage.pym$getEmptyChunks().remove(chunk.toLong());
    }

    private static PersistentEntitySectionManager<Entity> manager(ServerLevel level) {
        return ((ServerLevelEntitiesAccessor) level).pym$getEntityManager();
    }

    @SuppressWarnings("unchecked")
    private static EntitySectionManagerAccessor<Entity> sections(PersistentEntitySectionManager<Entity> manager) {
        return (EntitySectionManagerAccessor<Entity>) manager;
    }

    private static void shift(CompoundTag entity, Vec3i delta) {
        ListTag pos = entity.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() == 3) {
            pos.set(0, DoubleTag.valueOf(pos.getDouble(0) + delta.getX()));
            pos.set(1, DoubleTag.valueOf(pos.getDouble(1) + delta.getY()));
            pos.set(2, DoubleTag.valueOf(pos.getDouble(2) + delta.getZ()));
        }
        if (entity.contains("TileX", Tag.TAG_INT)) {
            entity.putInt("TileX", entity.getInt("TileX") + delta.getX());
            entity.putInt("TileY", entity.getInt("TileY") + delta.getY());
            entity.putInt("TileZ", entity.getInt("TileZ") + delta.getZ());
        }
        CompoundTag contraption = entity.getCompound("Contraption");
        int[] anchor = contraption.getIntArray("Anchor");
        if (anchor.length == 3) contraption.putIntArray("Anchor", new int[] {
                anchor[0] + delta.getX(), anchor[1] + delta.getY(), anchor[2] + delta.getZ()});
        for (Tag rider : entity.getList(PASSENGERS, Tag.TAG_COMPOUND)) shift((CompoundTag) rider, delta);
    }

    private static void renew(CompoundTag entity, Map<UUID, UUID> fresh) {
        if (entity.hasUUID(ID)) fresh.put(entity.getUUID(ID), UUID.randomUUID());
        for (Tag rider : entity.getList(PASSENGERS, Tag.TAG_COMPOUND)) renew((CompoundTag) rider, fresh);
    }

    private static void relabel(CompoundTag tag, Map<UUID, UUID> fresh) {
        for (String key : Set.copyOf(tag.getAllKeys())) {
            Tag value = tag.get(key);
            if (value instanceof CompoundTag nested) relabel(nested, fresh);
            else if (value instanceof ListTag list && list.getElementType() == Tag.TAG_COMPOUND)
                for (Tag entry : list) relabel((CompoundTag) entry, fresh);
            else if (value instanceof IntArrayTag array && array.size() == 4) {
                UUID renewed = fresh.get(NbtUtils.loadUUID(array));
                if (renewed != null) tag.putUUID(key, renewed);
            }
        }
    }

    private static void unseat(CompoundTag entity, Set<UUID> kicked) {
        ListTag riders = entity.getList(PASSENGERS, Tag.TAG_COMPOUND);
        riders.removeIf(rider -> kicked.contains(((CompoundTag) rider).getUUID(ID)));
        for (Tag rider : riders) unseat((CompoundTag) rider, kicked);
        if (riders.isEmpty()) entity.remove(PASSENGERS);
    }

    private PlotEntities() {}
}
