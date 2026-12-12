package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import net.minecraft.server.level.ServerPlayer;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.physics.RagdollRegistry", remap = false)
public abstract class RagdollLaunchScaleMixin {
    @ModifyArg(
            method = "triggerWeaponHit",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/leo/sableplayerragdoll/physics/RagdollRegistry;launch("
                            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/server/level/ServerPlayer;"
                            + "Lorg/joml/Vector3d;Lorg/joml/Vector3d;ZZ)Ldev/ryanhcode/sable/sublevel/ServerSubLevel;"
            ),
            index = 2,
            remap = false,
            require = 0
    )
    private static Vector3d pym$froudeLaunch(Vector3d linear, @Local(argsOnly = true, ordinal = 1) ServerPlayer target) {
        double scale = RagdollScale.of(target);
        return RagdollScale.differs(scale) ? linear.mul(Math.sqrt(scale)) : linear;
    }
}
