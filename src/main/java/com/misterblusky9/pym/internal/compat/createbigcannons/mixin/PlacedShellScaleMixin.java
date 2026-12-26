package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import rbasamoyai.createbigcannons.munitions.big_cannon.FuzedProjectileBlock;

@Mixin(value = FuzedProjectileBlock.class, remap = false)
public abstract class PlacedShellScaleMixin {
    @WrapMethod(method = "detonateProjectileOnTheSpot")
    private void pym$detonateAtCraftScale(
            Level level, BlockPos pos, BlockState state, Direction direction, Operation<Void> original
    ) {
        FireScale.within(FireScale.at(level, Vec3.atCenterOf(pos)),
                () -> original.call(level, pos, state, direction));
    }
}
