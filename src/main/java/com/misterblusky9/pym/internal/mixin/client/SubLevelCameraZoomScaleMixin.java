package com.misterblusky9.pym.internal.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.client.CameraSubLevelScale;
import com.misterblusky9.pym.internal.client.ContraptionCamera;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.mixinterface.camera.camera_zoom.CameraZoomExtension;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.LevelPoseProviderExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Set;

@Mixin(value = Camera.class, priority = 1500)
public abstract class SubLevelCameraZoomScaleMixin {
    @Unique private static final float PYM$ZOOM_SMOOTHING = 0.725F;
    @Unique private static final float PYM$BASE_ZOOM = 1.75F;
    @Unique private static final float PYM$MAX_ZOOM = 4.0F;
    @Unique private static final double PYM$CLIP_MARGIN = 0.1D;

    @Shadow private BlockGetter level;
    @Shadow private Entity entity;
    @Shadow private Vec3 position;
    @Shadow @Final private Vector3f forwards;

    @Unique private float pym$zoom;
    @Unique private float pym$lastZoom;

    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "tick", at = @At("HEAD"))
    private void pym$smoothZoom(CallbackInfo ci) {
        this.pym$lastZoom = this.pym$zoom;
        this.pym$zoom = Mth.lerp(PYM$ZOOM_SMOOTHING, this.pym$zoom,
                ((CameraZoomExtension) this).sable$getZoomAmount());
    }

    @Inject(method = "setup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;getMaxZoom(F)F"))
    private void pym$centreOnGluedCraft(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
                                        float partialTick, CallbackInfo ci) {
        ClientSubLevel focus = ContraptionCamera.gluedFocus();
        if (focus == null) return;
        var centre = focus.renderPose().position();
        this.setPosition(centre.x(), centre.y(), centre.z());
    }

    @WrapMethod(method = "getMaxZoom")
    private float pym$scaleSubLevelCameraZoom(float requestedDistance, Operation<Float> original) {
        ClientSubLevel focus = ContraptionCamera.gluedFocus();
        if (focus == null) return this.pym$scaledSeatZoom(original.call(requestedDistance));

        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        double distance = Math.max(requestedDistance, ContraptionCamera.halfDiagonal(focus))
                * this.pym$zoomScale(CameraSubLevelScale.of(focus, partialTick))
                * (PYM$BASE_ZOOM + this.pym$currentZoom());
        return (float) this.pym$clipPastCraft(distance, ContraptionCamera.wholeCraft(focus));
    }

    @Unique
    private float pym$scaledSeatZoom(float sableDistance) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.cameraEntity == null) return sableDistance;
        if (!ContraptionCamera.active()) return sableDistance;

        double scale = CameraSubLevelScale.current(CameraSubLevelScale.partialTick());
        if (Math.abs(scale - 1.0D) <= ScaleBounds.EPSILON) return sableDistance;
        if (!Float.isFinite(sableDistance)) return sableDistance;

        return (float) (sableDistance * this.pym$zoomScale(scale));
    }

    @Unique
    private double pym$zoomScale(double scale) {
        return Math.pow(scale, 1.0D - this.pym$currentZoom() / PYM$MAX_ZOOM);
    }

    @Unique
    private float pym$currentZoom() {
        float partialTick = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true);
        return Mth.lerp(partialTick, this.pym$lastZoom, this.pym$zoom);
    }

    @Unique
    private double pym$clipPastCraft(double distance, Set<SubLevel> craft) {
        Level world = this.entity.level();
        LevelPoseProviderExtension poses = (LevelPoseProviderExtension) world;
        float partialTick = CameraSubLevelScale.partialTick();
        poses.sable$pushPoseSupplier(part -> ((ClientSubLevel) part).renderPose(partialTick));
        try {
            for (int corner = 0; corner < 8; corner++) {
                Vec3 from = this.position.add(
                        ((corner & 1) * 2 - 1) * PYM$CLIP_MARGIN,
                        ((corner >> 1 & 1) * 2 - 1) * PYM$CLIP_MARGIN,
                        ((corner >> 2 & 1) * 2 - 1) * PYM$CLIP_MARGIN);
                Vec3 to = from.add(new Vec3(this.forwards).scale(-distance));
                ClipContext context = new ClipContext(
                        from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, this.entity);
                ((ClipContextExtension) context).sable$setSubLevelIgnoring(craft::contains);
                HitResult hit = this.level.clip(context);
                if (hit.getType() == HitResult.Type.MISS) continue;
                distance = Math.min(distance, Math.sqrt(
                        Sable.HELPER.distanceSquaredWithSubLevels(world, hit.getLocation(), this.position)));
            }
        } finally {
            poses.sable$popPoseSupplier();
        }
        return distance;
    }
}
