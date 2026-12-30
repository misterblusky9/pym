package com.misterblusky9.pym.internal.mixin.sable;

import com.misterblusky9.pym.internal.recovery.LastSeen;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelData;
import dev.ryanhcode.sable.sublevel.storage.serialization.SubLevelSerializer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;
import java.util.UUID;

@Mixin(value = SubLevelSerializer.class, remap = false)
public abstract class StoredItemsLastSeenMixin {
    @Inject(method = "toData", at = @At("RETURN"), remap = false)
    private static void pym$lastSeen(ServerSubLevel subLevel, List<UUID> dependencies,
                                     CallbackInfoReturnable<SubLevelData> cir) {
        LastSeen.saved(subLevel, cir.getReturnValue().fullTag().getCompound("plot"));
    }
}
