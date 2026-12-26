package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.internal.compat.createbigcannons.BreechEject;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import rbasamoyai.createbigcannons.cannons.big_cannons.breeches.quickfiring_breech.QuickfiringBreechBlock;

@Mixin(value = QuickfiringBreechBlock.class, remap = false)
public abstract class BreechEjectMixin {
    @WrapOperation(method = "onInteractWhileAssembled", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"))
    private boolean pym$ejectAtBreechSize(Level level, Entity item, Operation<Boolean> original) {
        return BreechEject.eject(item, FireScale.at(level, item.position()), () -> original.call(level, item));
    }
}
