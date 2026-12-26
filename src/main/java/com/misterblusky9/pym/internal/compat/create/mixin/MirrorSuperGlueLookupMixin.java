package com.misterblusky9.pym.internal.compat.create.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.misterblusky9.pym.api.client.Mirrors;
import com.misterblusky9.pym.internal.PlacedSubLevels;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.content.contraptions.glue.SuperGlueSelectionHandler;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = SuperGlueSelectionHandler.class, remap = false)
public abstract class MirrorSuperGlueLookupMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;getEntitiesOfClass(Ljava/lang/Class;"
                    + "Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"),
            remap = false, require = 1)
    private List<SuperGlueEntity> pym$addMirrorGlue(List<SuperGlueEntity> found) {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        LocalPlayer player = minecraft.player;
        if (level == null || player == null) return found;

        AABB area = player.getBoundingBox().inflate(32.0D, 16.0D, 32.0D);
        BoundingBox3d bounds = new BoundingBox3d();
        List<SuperGlueEntity> all = null;

        for (SubLevel placed : PlacedSubLevels.in(level)) {
            if (!(placed instanceof ClientSubLevel mirror) || !Mirrors.isMirror(mirror)) continue;
            for (Entity entity : Mirrors.entities(mirror)) {
                if (!(entity instanceof SuperGlueEntity glue) || found.contains(glue)) continue;
                bounds.set(glue.getBoundingBox()).transform(mirror.logicalPose(), bounds);
                if (!area.intersects(bounds.toMojang())) continue;
                if (all == null) all = new ArrayList<>(found);
                all.add(glue);
            }
        }

        return all == null ? found : all;
    }
}
