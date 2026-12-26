package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScaledExplosion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import rbasamoyai.createbigcannons.remix.CustomExplosion;

import java.util.Optional;

@Mixin(value = CustomExplosion.CustomDamageCalculator.class, remap = false)
public abstract class ShellBlastResistanceMixin extends ExplosionDamageCalculator {
    @Override
    public Optional<Float> getBlockExplosionResistance(
            Explosion explosion, BlockGetter reader, BlockPos pos, BlockState state, FluidState fluid
    ) {
        Optional<Float> resistance = super.getBlockExplosionResistance(explosion, reader, pos, state, fluid);
        if (resistance.isEmpty() || !(reader instanceof Level level)
                || !(explosion instanceof FireScaledExplosion scaled)
                || !FireScale.shrunk(scaled.pym$fireScale())) return resistance;
        double thickness = FireScale.at(level, Vec3.atCenterOf(pos));
        return FireScale.shrunk(thickness) ? Optional.of((float) (resistance.get() * thickness)) : resistance;
    }
}
