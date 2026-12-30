package com.misterblusky9.pym.internal.mixin.sable;

import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.recovery.LastSeen;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.storage.EntityStorage;
import net.minecraft.world.level.entity.ChunkEntities;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityStorage.class)
public abstract class StoredEntitiesLastSeenMixin {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "storeEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;put(Ljava/lang/String;Lnet/minecraft/nbt/Tag;)Lnet/minecraft/nbt/Tag;"))
    private void pym$lastSeen(ChunkEntities<Entity> entities, CallbackInfo ci, @Local ListTag saved) {
        LastSeen.saved(level, saved);
    }
}
