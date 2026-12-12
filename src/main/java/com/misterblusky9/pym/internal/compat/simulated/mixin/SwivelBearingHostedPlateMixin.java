package com.misterblusky9.pym.internal.compat.simulated.mixin;

import com.misterblusky9.pym.api.Detached;
import com.misterblusky9.pym.api.Hosted;
import com.simibubi.create.content.contraptions.AssemblyException;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.physics.constraint.RotaryConstraintHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.simulated_team.simulated.content.blocks.swivel_bearing.SwivelBearingBlockEntity;
import dev.simulated_team.simulated.index.SimBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.UUID;

@Mixin(value = SwivelBearingBlockEntity.class, remap = false)
public abstract class SwivelBearingHostedPlateMixin {
    @Shadow private RotaryConstraintHandle handle;
    @Shadow protected AssemblyException lastException;
    @Unique private boolean pym$waitingForJoint;

    @Inject(method = "assemble", at = @At("HEAD"), cancellable = true, remap = false)
    private void pym$requirePhysicalParent(CallbackInfo ci) {
        SwivelBearingBlockEntity self = (SwivelBearingBlockEntity) (Object) this;
        if (!(self.getLevel() instanceof ServerLevel)) return;
        if (Sable.HELPER.getContaining(self) instanceof ServerSubLevel parent && Detached.isOpen(parent)) {
            lastException = new AssemblyException(Component.translatable("pym.assembly.host_not_ready"));
            self.sendData();
            ci.cancel();
        }
    }

    @Inject(method = "attachConstraints", at = @At("HEAD"), cancellable = true, remap = false)
    private void pym$adoptPlate(ServerSubLevel plate, Vector3d attachPos, CallbackInfo ci) {
        SwivelBearingBlockEntity self = (SwivelBearingBlockEntity) (Object) this;
        if (!(self.getLevel() instanceof ServerLevel level)) return;
        ServerSubLevel root = Hosted.rootOf(Sable.HELPER.getContaining(self));
        if (root == null) return;
        BlockPos pos = self.getPlatePos();
        if (plate == null || plate.isRemoved() || pos == null
                || Sable.HELPER.getContaining(level, pos) != plate
                || !level.getBlockState(pos).is(SimBlocks.SWIVEL_BEARING_LINK_BLOCK.get())) {
            ci.cancel();
            return;
        }
        ServerSubLevel owner = Hosted.rootOf(plate);
        if (owner == null) {
            if (!Hosted.adopt(root, plate)) {
                ci.cancel();
                return;
            }
        } else if (owner != root || plate == root) {
            ci.cancel();
        }
    }

    @Inject(method = "assemble", at = @At("RETURN"), remap = false)
    private void pym$finishHostedAssembly(CallbackInfo ci) {
        SwivelBearingBlockEntity self = (SwivelBearingBlockEntity) (Object) this;
        if (!(self.getLevel() instanceof ServerLevel level) || !self.isAssembled()
                || Hosted.rootOf(Sable.HELPER.getContaining(self)) == null) return;
        UUID id = self.getSubLevelID();
        BlockPos pos = self.getPlatePos();
        var container = SubLevelContainer.getContainer(level);
        if (id == null || pos == null || container == null
                || !(container.getSubLevel(id) instanceof ServerSubLevel plate) || plate.isRemoved()) {
            pym$markPending(self);
            return;
        }
        if (handle == null || !handle.isValid()) self.reattachConstraint(plate, true);
        if (handle == null || !handle.isValid()) {
            pym$markPending(self);
        } else {
            self.setChanged();
            self.sendData();
        }
    }

    @Unique
    private void pym$markPending(SwivelBearingBlockEntity self) {
        pym$waitingForJoint = true;
        lastException = new AssemblyException(Component.translatable("pym.assembly.hosted_joint_pending"));
        self.setChanged();
        self.sendData();
    }

    @Inject(method = "attachConstraints", at = @At("RETURN"), remap = false)
    private void pym$releaseTemporaryPin(ServerSubLevel plate, Vector3d attachPos, CallbackInfo ci) {
        SwivelBearingBlockEntity self = (SwivelBearingBlockEntity) (Object) this;
        ServerSubLevel root = Hosted.rootOf(Sable.HELPER.getContaining(self));
        if (root == null || plate == null || Hosted.rootOf(plate) != root
                || handle == null || !handle.isValid()) return;
        Hosted.jointAttached(plate);
        if (pym$waitingForJoint) {
            pym$waitingForJoint = false;
            lastException = null;
            self.setChanged();
            self.sendData();
        }
    }
}
