package com.misterblusky9.pym.internal.compat.create.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.api.Hosted;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.contraptions.ContraptionCollider;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = ContraptionCollider.class, remap = false)
public abstract class ContraptionWearerMixin {
    @ModifyExpressionValue(method = "collideEntities", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;"
                    + "Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            remap = false, require = 1)
    private static List<Entity> pym$spareWearer(List<Entity> found, @Local(argsOnly = true) AbstractContraptionEntity contraption) {
        if (found.isEmpty()) return found;
        SubLevel subLevel = Sable.HELPER.getContaining(contraption);
        if (subLevel == null) return found;
        List<Entity> kept = new ArrayList<>(found);
        return kept.removeIf(entity -> Hosted.wornBy(subLevel, entity)) ? kept : found;
    }
}
