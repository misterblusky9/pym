package com.misterblusky9.pym.internal.mixin.sable;

import dev.ryanhcode.sable.sublevel.storage.holding.GlobalSavedSubLevelPointer;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunk;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = SubLevelHoldingChunkMap.class, remap = false)
public interface HoldingChunkMapAccessor {
    @Accessor("loadedHoldingChunks")
    Long2ObjectMap<SubLevelHoldingChunk> pym$getLoadedChunks();

    @Accessor("queuedDeletion")
    ObjectSet<GlobalSavedSubLevelPointer> pym$getQueuedDeletion();

    @Invoker("getOrLoadHoldingChunk")
    SubLevelHoldingChunk pym$loadChunk(ChunkPos chunk, boolean create);
}
