package com.misterblusky9.pym.internal.mixin.client;

import com.misterblusky9.pym.api.client.Mirrors;
import dev.ryanhcode.sable.Sable;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.Collection;

@Mixin(LevelRenderer.class)
public abstract class MirrorGlobalBlockEntityMixin {
    @ModifyVariable(method = "updateGlobalBlockEntities", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private Collection<BlockEntity> pym$portraitDrawsMirrorGlobals(Collection<BlockEntity> added) {
        if (added.stream().noneMatch(MirrorGlobalBlockEntityMixin::pym$onMirror)) return added;
        return added.stream().filter(blockEntity -> !pym$onMirror(blockEntity)).toList();
    }

    @Unique
    private static boolean pym$onMirror(BlockEntity blockEntity) {
        return blockEntity.getLevel() != null && Mirrors.isMirror(Sable.HELPER.getContaining(blockEntity));
    }
}
