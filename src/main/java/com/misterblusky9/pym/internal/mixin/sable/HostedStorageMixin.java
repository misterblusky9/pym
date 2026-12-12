package com.misterblusky9.pym.internal.mixin.sable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.misterblusky9.pym.api.Hosted;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.holding.SubLevelHoldingChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.ArrayList;
import java.util.List;

@Mixin(value = SubLevelHoldingChunkMap.class, remap = false)
public abstract class HostedStorageMixin {
    @ModifyExpressionValue(
            method = "saveAll",
            at = @At(value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/sublevel/ServerSubLevelContainer;getAllSubLevels()Ljava/util/List;"),
            remap = false
    )
    private List<ServerSubLevel> pym$neverSaveHosted(List<ServerSubLevel> original) {
        return Hosted.visible(original);
    }

    @ModifyExpressionValue(
            method = "processUnload",
            at = @At(value = "INVOKE",
                    target = "Ldev/ryanhcode/sable/api/sublevel/SubLevelContainer;queryIntersecting(Ldev/ryanhcode/sable/companion/math/BoundingBox3dc;)Ljava/lang/Iterable;"),
            remap = false,
            require = 1
    )
    private Iterable<SubLevel> pym$neverUnloadHosted(Iterable<SubLevel> original) {
        List<SubLevel> found = new ArrayList<>();
        original.forEach(found::add);
        return Hosted.visible(found);
    }
}
