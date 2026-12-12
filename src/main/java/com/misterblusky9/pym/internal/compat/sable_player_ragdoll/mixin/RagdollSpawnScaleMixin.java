package com.misterblusky9.pym.internal.compat.sable_player_ragdoll.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import com.mojang.authlib.GameProfile;
import dev.leo.sableplayerragdoll.api.RagdollLimbOptions;
import dev.leo.sableplayerragdoll.physics.RagdollAssemblyHelper;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.leo.sableplayerragdoll.physics.RagdollAssemblyHelper", remap = false)
public abstract class RagdollSpawnScaleMixin {
    @WrapMethod(
            method = "spawn(Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;"
                    + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "ZLdev/leo/sableplayerragdoll/api/RagdollLimbOptions;)"
                    + "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$Doll;",
            remap = false,
            require = 0
    )
    private static RagdollAssemblyHelper.Doll pym$spawnAtPlayerScale(
            ServerLevel level, GameProfile profile, Player source, Vec3 baseCenter, Vec3 right, Vec3 up,
            Vec3 forward, boolean suppressLegContacts, RagdollLimbOptions limbs,
            Operation<RagdollAssemblyHelper.Doll> original
    ) {
        double scale = RagdollScale.of(source);
        if (!RagdollScale.differs(scale)) {
            return original.call(level, profile, source, baseCenter, right, up, forward, suppressLegContacts, limbs);
        }
        RagdollScale.beginSpawn(scale);
        try {
            return original.call(level, profile, source, baseCenter, right, up, forward, suppressLegContacts, limbs);
        } finally {
            RagdollScale.endSpawn();
        }
    }

    @WrapOperation(
            method = "spawn(Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;"
                    + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "ZLdev/leo/sableplayerragdoll/api/RagdollLimbOptions;)"
                    + "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$Doll;",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper;assemblePart("
                            + "Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;"
                            + "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$PartSpawn;"
                            + "Lcom/mojang/authlib/GameProfile;Lnet/minecraft/world/entity/player/Player;)"
                            + "Ldev/ryanhcode/sable/sublevel/ServerSubLevel;"
            ),
            remap = false,
            require = 0
    )
    private static ServerSubLevel pym$adoptPlayerScale(
            ServerLevel level, BlockPos pos, RagdollAssemblyHelper.PartSpawn part, GameProfile profile, Player source,
            Operation<ServerSubLevel> original
    ) {
        ServerSubLevel subLevel = original.call(level, pos, part, profile, source);
        double scale = RagdollScale.spawning();
        if (subLevel != null && RagdollScale.differs(scale)) {
            Pym.resize().request(subLevel).scaleTo(scale).immediate().submit();
        }
        return subLevel;
    }

    @WrapOperation(
            method = "spawn(Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;"
                    + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "ZLdev/leo/sableplayerragdoll/api/RagdollLimbOptions;)"
                    + "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$Doll;",
            at = @At(
                    value = "INVOKE",
                    target = "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$PartSpawn;upOffset()D"
            ),
            remap = false,
            require = 0
    )
    private static double pym$scaleTorsoHeight(RagdollAssemblyHelper.PartSpawn part, Operation<Double> original) {
        return original.call(part) * RagdollScale.spawning();
    }

    @WrapOperation(
            method = "spawn(Lnet/minecraft/server/level/ServerLevel;Lcom/mojang/authlib/GameProfile;"
                    + "Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/phys/Vec3;"
                    + "Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;"
                    + "ZLdev/leo/sableplayerragdoll/api/RagdollLimbOptions;)"
                    + "Ldev/leo/sableplayerragdoll/physics/RagdollAssemblyHelper$Doll;",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/joml/Quaterniond;transform(Lorg/joml/Vector3dc;Lorg/joml/Vector3d;)Lorg/joml/Vector3d;"
            ),
            remap = false,
            require = 0
    )
    private static Vector3d pym$scaleJointOffset(
            Quaterniond orientation, Vector3dc local, Vector3d dest, Operation<Vector3d> original
    ) {
        Vector3d rotated = original.call(orientation, local, dest);
        double scale = RagdollScale.spawning();
        return RagdollScale.differs(scale) ? rotated.mul(scale) : rotated;
    }
}
