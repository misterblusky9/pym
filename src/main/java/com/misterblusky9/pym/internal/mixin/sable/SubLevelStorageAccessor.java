package com.misterblusky9.pym.internal.mixin.sable;

import dev.ryanhcode.sable.sublevel.storage.region.SubLevelStorageFile;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelStorage;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(value = SubLevelStorage.class, remap = false)
public interface SubLevelStorageAccessor {
    @Invoker("getRegionStorageFile")
    SubLevelStorageFile pym$getFile(ChunkPos chunk, int index);
}
