package com.misterblusky9.pym.internal.compat.create.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.kinetics.deployer.DeployerFakePlayer;
import com.simibubi.create.content.kinetics.deployer.DeployerHandler;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = DeployerHandler.class, remap = false)
public abstract class DeployerFrameMixin {
    @WrapOperation(
            method = "activateInner",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/server/level/ServerLevel;clip(Lnet/minecraft/world/level/ClipContext;)Lnet/minecraft/world/phys/BlockHitResult;")
    )
    private static BlockHitResult pym$clipInTargetFrame(ServerLevel level, ClipContext context,
                                                       Operation<BlockHitResult> original,
                                                       @Local(argsOnly = true) DeployerFakePlayer player,
                                                       @Local(argsOnly = true) BlockPos clicked) {
        SubLevel from = Sable.HELPER.getContaining(level, context.getFrom());
        SubLevel at = Sable.HELPER.getContaining(level, clicked);
        if (from == at) {
            if (from != null) ((ClipContextExtension) context).sable$setDoNotProject(true);
            return original.call(level, context);
        }
        Vec3 ray = context.getTo().subtract(context.getFrom());
        if (from != null) {
            Vec3 look = from.logicalPose().transformNormal(player.getLookAngle()).normalize();
            player.lookAt(EntityAnchorArgument.Anchor.EYES, player.getEyePosition().add(look));
            ray = from.logicalPose().transformNormal(ray);
        }
        BlockHitResult hit = original.call(level, context);
        if (hit.getType() != HitResult.Type.MISS && Sable.HELPER.getContaining(level, hit.getBlockPos()) == at) return hit;
        if (at != null) ray = at.logicalPose().transformNormalInverse(ray);
        Direction face = Direction.getNearest(ray.x, ray.y, ray.z).getOpposite();
        return new BlockHitResult(Vec3.atCenterOf(clicked).relative(face, 0.5), face, clicked, hit.isInside());
    }
}
