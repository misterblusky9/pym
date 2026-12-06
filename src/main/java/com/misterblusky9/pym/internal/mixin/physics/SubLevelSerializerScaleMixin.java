package com.misterblusky9.pym.internal.mixin.physics;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.scale.ScalePersistence;
import com.misterblusky9.pym.internal.physics.SubLevelLoadGuard;
import com.misterblusky9.pym.internal.scale.SubLevelParentage;
import com.misterblusky9.pym.api.Plots;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.util.SableNBTUtils;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SubLevelSerializer.class, remap = false)
public abstract class SubLevelSerializerScaleMixin {
    @Inject(method = "toData", at = @At("HEAD"), remap = false)
    private static void pym$persistScaleBeforeSerialize(
            ServerSubLevel subLevel,
            java.util.List<java.util.UUID> children,
            CallbackInfoReturnable<SubLevelData> cir
    ) {
        if (subLevel == null || subLevel.getUniqueId() == null) return;
        ScalePersistence.persist(subLevel);
    }

    @WrapMethod(method = "fullyLoad")
    private static ServerSubLevel pym$restoreScaleAfterLoad(
            ServerLevel level,
            SubLevelData data,
            Operation<ServerSubLevel> original
    ) {
        SubLevelLoadGuard.beginLoad();
        ServerSubLevel subLevel;
        try {
            rebase(level, data);
            subLevel = original.call(level, data);
        } finally {
            SubLevelLoadGuard.endLoad();
        }

        if (subLevel != null) {
            SubLevelParentage.restore(subLevel);
            ScalePersistence.restore(subLevel, data.bounds());
        }
        return subLevel;
    }

    private static void rebase(ServerLevel level, SubLevelData data) {
        CompoundTag tag = data.fullTag();
        if (!tag.contains("pose", Tag.TAG_COMPOUND) || !tag.contains("plot", Tag.TAG_COMPOUND)) return;
        Pose3d pose = SableNBTUtils.readPose3d(tag.getCompound("pose"));
        if (Plots.localise(pose.rotationPoint(), level, tag.getCompound("plot")))
            tag.getCompound("pose").merge(SableNBTUtils.writePose3d(pose));
    }
}
