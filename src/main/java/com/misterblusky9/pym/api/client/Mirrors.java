package com.misterblusky9.pym.api.client;

import com.misterblusky9.pym.api.Detached;
import com.misterblusky9.pym.api.Rules;
import com.misterblusky9.pym.internal.PlacedSubLevels;
import com.misterblusky9.pym.internal.mixin.sable.SubLevelContainerAccessor;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.companion.math.BoundingBox3ic;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.ClientLevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.fml.ModList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.Vec3i;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;

public final class Mirrors {
    private static final Codec<PalettedContainer<BlockState>> BLOCK_STATES = PalettedContainer.codecRW(
            Block.BLOCK_STATE_REGISTRY, BlockState.CODEC, PalettedContainer.Strategy.SECTION_STATES,
            Blocks.AIR.defaultBlockState());
    private static final Set<ClientSubLevel> OPEN = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final double ENTITY_REACH = 16.0D;

    public static @Nullable ClientSubLevel open(ClientLevel level, UUID id, CompoundTag plot) {
        ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
        if (container == null || plot.getInt("log_size") != container.getLogPlotSize()) return null;
        int x = plot.getInt("plot_x");
        int z = plot.getInt("plot_z");
        int side = 1 << container.getLogSideLength();
        CompoundTag chunks = plot.getCompound("chunks");
        if (x < 0 || z < 0 || x >= side || z >= side || container.getSubLevel(x, z) != null
                || chunks.getAllKeys().stream().allMatch(key -> chunks.getCompound(key).getCompound("sections").isEmpty()))
            return null;

        Map<String, Map<Integer, PalettedContainer<BlockState>>> decoded = decode(id, chunks);
        if (decoded == null) return null;

        ClientSubLevel mirror = new ClientSubLevel(level, x + container.getOrigin().x, z + container.getOrigin().y,
                new Pose3d());
        mirror.setUniqueId(id);
        Detached.restoreName(plot, mirror);
        SubLevel[] slots = ((SubLevelContainerAccessor) container).pym$getSubLevels();
        int slot = container.getIndex(x, z);
        slots[slot] = mirror;
        OPEN.add(mirror);

        ClientLevelPlot target = mirror.getPlot();
        LevelLightEngine light = level.getLightEngine();
        List<ChunkPos> lit = new ArrayList<>();
        Map<BlockEntity, CompoundTag> loads = new HashMap<>();
        try {
            BoundingBox3i bounds = null;
            for (String key : chunks.getAllKeys()) {
                long packed = Long.parseLong(key);
                ChunkPos local = new ChunkPos(ChunkPos.getX(packed), ChunkPos.getZ(packed));
                ChunkPos global = target.toGlobal(local);
                lit.add(global);
                PlotChunkHolder holder = PlotChunkHolder.create(level, global, light,
                        chunk(level, global, chunks.getCompound(key), decoded.get(key), light, loads));
                target.addChunkHolder(local, holder, false);
                BoundingBox3ic box = holder.getBoundingBox();
                if (box == null) continue;
                BoundingBox3i moved = box.move(global.getMinBlockX(), 0, global.getMinBlockZ(),
                        new BoundingBox3i(0, 0, 0, 0, 0, 0));
                bounds = bounds == null ? moved : bounds.expandTo(moved, bounds);
            }
            target.setBoundingBox(bounds);
            mirror.updateRenderData();
        } catch (RuntimeException exception) {
            LogUtils.getLogger().error("Could not open mirror {}", id, exception);
            OPEN.remove(mirror);
            if (slots[slot] == mirror) slots[slot] = null;
            for (PlotChunkHolder holder : target.getLoadedChunks()) level.unload(holder.getChunk());
            for (ChunkPos pos : lit) {
                for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
                    light.queueSectionData(LightLayer.BLOCK, SectionPos.of(pos, y), null);
                    light.queueSectionData(LightLayer.SKY, SectionPos.of(pos, y), null);
                }
                light.retainData(pos, false);
            }
            return null;
        }
        loads.forEach((blockEntity, data) -> blockEntity.handleUpdateTag(data, level.registryAccess()));
        lit.forEach(light::propagateLightSources);
        light.runLightUpdates();
        lit.forEach(level::onChunkLoaded);
        mirror.setFinalized();
        if (ModList.get().isLoaded("flywheel")) FlywheelMirrorCleanup.remove(level, mirror);
        return mirror;
    }

    public static boolean rename(UUID id, @Nullable String name) {
        boolean found = false;
        for (ClientSubLevel mirror : OPEN) {
            if (!id.equals(mirror.getUniqueId())) continue;
            mirror.setName(name);
            found = true;
        }
        return found;
    }

    private static @Nullable Map<String, Map<Integer, PalettedContainer<BlockState>>> decode(UUID id, CompoundTag chunks) {
        Map<String, Map<Integer, PalettedContainer<BlockState>>> decoded = new HashMap<>();
        for (String key : chunks.getAllKeys()) {
            CompoundTag sectionsTag = chunks.getCompound(key).getCompound("sections");
            Map<Integer, PalettedContainer<BlockState>> sections = new HashMap<>();
            for (String index : sectionsTag.getAllKeys()) {
                Optional<PalettedContainer<BlockState>> states = BLOCK_STATES
                        .parse(NbtOps.INSTANCE, sectionsTag.getCompound(index).getCompound("block_states"))
                        .resultOrPartial(error -> LogUtils.getLogger().warn("Mirror {} chunk {} section {}: {}",
                                id, key, index, error));
                if (states.isEmpty()) return null;
                sections.put(Integer.parseInt(index), states.get());
            }
            decoded.put(key, sections);
        }
        return decoded;
    }

    public static boolean update(ClientSubLevel mirror, CompoundTag before, CompoundTag plot) {
        if (!OPEN.contains(mirror) || mirror.isRemoved() || !(mirror.getLevel() instanceof ClientLevel level)) return false;
        ClientSubLevelContainer container = SubLevelContainer.getContainer(level);
        ClientLevelPlot target = mirror.getPlot();
        if (container == null || plot.getInt("log_size") != container.getLogPlotSize()
                || plot.getInt("plot_x") != target.plotPos.x - container.getOrigin().x
                || plot.getInt("plot_z") != target.plotPos.z - container.getOrigin().y) return false;
        CompoundTag chunks = plot.getCompound("chunks");
        Map<String, Map<Integer, PalettedContainer<BlockState>>> decoded = decode(mirror.getUniqueId(), chunks);
        if (decoded == null) return false;
        Map<ChunkPos, Map<Integer, PalettedContainer<BlockState>>> incoming = new HashMap<>();
        for (Map.Entry<String, Map<Integer, PalettedContainer<BlockState>>> entry : decoded.entrySet()) {
            long packed = Long.parseLong(entry.getKey());
            ChunkPos local = new ChunkPos(ChunkPos.getX(packed), ChunkPos.getZ(packed));
            if (target.getChunkHolder(local) == null) {
                if (entry.getValue().isEmpty()) continue;
                return false;
            }
            incoming.put(target.toGlobal(local), entry.getValue());
        }

        BoundingBox3i bounds = null;
        Map<BlockPos, BlockState> changes = new LinkedHashMap<>();
        for (PlotChunkHolder holder : target.getLoadedChunks()) {
            LevelChunk chunk = holder.getChunk();
            ChunkPos at = chunk.getPos();
            Map<Integer, PalettedContainer<BlockState>> sections = incoming.getOrDefault(at, Map.of());
            for (int index = 0; index < chunk.getSectionsCount(); index++) {
                PalettedContainer<BlockState> states = sections.get(index);
                LevelChunkSection shown = chunk.getSection(index);
                if (states == null && shown.hasOnlyAir()) continue;
                int bottom = SectionPos.sectionToBlockCoord(level.getSectionYFromSectionIndex(index));
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    BlockState state = states == null ? Blocks.AIR.defaultBlockState() : states.get(x, y, z);
                    BlockPos pos = new BlockPos(at.getMinBlockX() + x, bottom + y, at.getMinBlockZ() + z);
                    if (shown.getBlockState(x, y, z) != state) changes.put(pos, state);
                    if (state.isAir()) continue;
                    BoundingBox3i cell = new BoundingBox3i(pos.getX(), pos.getY(), pos.getZ(), pos.getX(), pos.getY(), pos.getZ());
                    bounds = bounds == null ? cell : bounds.expandTo(cell, bounds);
                }
            }
        }
        if (bounds == null) return false;
        Detached.restoreName(plot, mirror);
        changes.forEach((pos, state) -> level.setServerVerifiedBlockState(pos, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE));
        if (!bounds.equals(target.getBoundingBox())) {
            target.setBoundingBox(bounds);
            mirror.onPlotBoundsChanged();
        }

        Map<BlockPos, CompoundTag> known = blockEntities(before);
        blockEntities(plot).forEach((pos, data) -> {
            if (!changes.containsKey(pos) && data.equals(known.get(pos))) return;
            BlockEntity blockEntity = level.getBlockEntity(pos);
            if (blockEntity != null) blockEntity.handleUpdateTag(data, level.registryAccess());
        });
        return true;
    }

    private static Map<BlockPos, CompoundTag> blockEntities(CompoundTag plot) {
        Map<BlockPos, CompoundTag> found = new HashMap<>();
        CompoundTag chunks = plot.getCompound("chunks");
        for (String key : chunks.getAllKeys()) {
            for (Tag entry : chunks.getCompound(key).getList("block_entities", Tag.TAG_COMPOUND))
                found.put(BlockEntity.getPosFromTag((CompoundTag) entry), (CompoundTag) entry);
        }
        return found;
    }

    private static LevelChunk chunk(ClientLevel level, ChunkPos pos, CompoundTag tag,
                                    Map<Integer, PalettedContainer<BlockState>> states, LevelLightEngine light,
                                    Map<BlockEntity, CompoundTag> loads) {
        LevelChunk chunk = new LevelChunk(level, pos);
        LevelChunkSection[] sections = chunk.getSections();
        light.retainData(pos, true);
        for (Map.Entry<Integer, PalettedContainer<BlockState>> entry : states.entrySet()) {
            int index = entry.getKey();
            sections[index] = new LevelChunkSection(entry.getValue(), sections[index].getBiomes());
            light.updateSectionStatus(SectionPos.of(pos, level.getSectionYFromSectionIndex(index)),
                    sections[index].hasOnlyAir());
        }
        chunk.initializeLightSources();
        light.setLightEnabled(pos, true);
        for (Tag entry : tag.getList("block_entities", Tag.TAG_COMPOUND)) {
            CompoundTag data = (CompoundTag) entry;
            BlockPos at = BlockEntity.getPosFromTag(data);
            BlockState state = chunk.getBlockState(at);
            if (!(state.getBlock() instanceof EntityBlock block)) continue;
            BlockEntity blockEntity = block.newBlockEntity(at, state);
            if (blockEntity == null) continue;
            chunk.addAndRegisterBlockEntity(blockEntity);
            loads.put(blockEntity, data);
        }
        return chunk;
    }

    public static StructureTemplate template(ClientSubLevel mirror) {
        StructureTemplate template = new StructureTemplate();
        BoundingBox3ic bounds = mirror.getPlot().getBoundingBox();
        if (mirror.isRemoved() || bounds == null || bounds == BoundingBox3i.EMPTY) return template;
        try {
            template.fillFromWorld(mirror.getLevel(), new BlockPos(bounds.minX(), bounds.minY(), bounds.minZ()),
                    new Vec3i(bounds.maxX() - bounds.minX() + 1, bounds.maxY() - bounds.minY() + 1,
                            bounds.maxZ() - bounds.minZ() + 1), false, null);
        } catch (RuntimeException exception) {
            return new StructureTemplate();
        }
        return template;
    }

    public static @Nullable ClientSubLevel find(UUID id) {
        for (ClientSubLevel mirror : OPEN) {
            if (!mirror.isRemoved() && id.equals(mirror.getUniqueId())) return mirror;
        }
        return null;
    }

    public static List<Entity> entities(ClientSubLevel mirror) {
        BoundingBox3ic box = mirror.getPlot().getBoundingBox();
        if (box == null || !(mirror.getLevel() instanceof ClientLevel level)) return List.of();
        AABB area = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1)
                .inflate(ENTITY_REACH);
        return level.getEntities((Entity) null, area,
                entity -> !(entity instanceof Player) && Sable.HELPER.getContaining(entity) == mirror);
    }

    public static boolean holds(Entity entity) {
        return !(entity instanceof Player) && entity.level().isClientSide()
                && Sable.HELPER.getContaining(entity) instanceof ClientSubLevel client && OPEN.contains(client);
    }

    public static boolean isMirror(SubLevel subLevel) {
        return subLevel instanceof ClientSubLevel client && OPEN.contains(client);
    }

    public static void moveTo(ClientSubLevel mirror, Pose3dc pose) {
        mirror.updateLastPose();
        mirror.logicalPose().set(pose);
        mirror.forceUpdateBounds();
    }

    public static void snapTo(ClientSubLevel mirror, Pose3dc pose) {
        mirror.logicalPose().set(pose);
        mirror.updateLastPose();
        mirror.forceUpdateBounds();
    }

    public static void rules(ClientSubLevel mirror, Rules rules) {
        if (!rules.interact()) PlacedSubLevels.remove(mirror);
        else if (OPEN.contains(mirror)) PlacedSubLevels.add(mirror);
        PlacedSubLevels.solid(mirror, rules.collide() && OPEN.contains(mirror));
        PlacedSubLevels.inert(mirror, !rules.interact() && OPEN.contains(mirror));
    }

    public static void pickable(BiPredicate<SubLevel, BlockState> rule) {
        PlacedSubLevels.pickable(rule);
    }

    public static void close(ClientSubLevel mirror) {
        if (!OPEN.remove(mirror)) return;
        PlacedSubLevels.remove(mirror);
        PlacedSubLevels.solid(mirror, false);
        PlacedSubLevels.inert(mirror, false);
        ClientSubLevelContainer container = SubLevelContainer.getContainer(mirror.getLevel());
        LevelLightEngine light = mirror.getLevel().getLightEngine();
        for (PlotChunkHolder holder : mirror.getPlot().getLoadedChunks()) {
            if (mirror.getLevel() instanceof ClientLevel level) level.unload(holder.getChunk());
            ChunkPos pos = holder.getPos();
            for (int y = light.getMinLightSection(); y < light.getMaxLightSection(); y++) {
                light.queueSectionData(LightLayer.BLOCK, SectionPos.of(pos, y), null);
                light.queueSectionData(LightLayer.SKY, SectionPos.of(pos, y), null);
            }
            light.retainData(pos, false);
        }
        ChunkPos plot = mirror.getPlot().plotPos;
        SubLevel[] slots = ((SubLevelContainerAccessor) container).pym$getSubLevels();
        int index = container.getIndex(plot.x - container.getOrigin().x, plot.z - container.getOrigin().y);
        if (slots[index] == mirror) slots[index] = null;
        mirror.onRemove();
    }

    public static void closeAll() {
        for (ClientSubLevel mirror : List.copyOf(OPEN)) close(mirror);
    }

    private Mirrors() {}
}
