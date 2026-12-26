package com.misterblusky9.pym.internal.mixin.sable;

import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.SubLevelHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.common.util.FakePlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelHelper.class, remap = false)
public abstract class FakePlayerLocalLookMixin {
    @Unique private static final ThreadLocal<Entity> pym$ALREADY_LOCAL = new ThreadLocal<>();

    @Inject(method = "pushEntityLocal(Ldev/ryanhcode/sable/sublevel/SubLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/commands/arguments/EntityAnchorArgument$Anchor;)V",
            at = @At("HEAD"), cancellable = true)
    private static void pym$keepLocal(SubLevel subLevel, Entity entity, EntityAnchorArgument.Anchor anchor, CallbackInfo ci) {
        if (!(entity instanceof FakePlayer) || Sable.HELPER.getContaining(entity.level(), entity.position()) != subLevel) {
            pym$ALREADY_LOCAL.remove();
            return;
        }
        pym$ALREADY_LOCAL.set(entity);
        ci.cancel();
    }

    @Inject(method = "popEntityLocal(Ldev/ryanhcode/sable/sublevel/SubLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/commands/arguments/EntityAnchorArgument$Anchor;)V",
            at = @At("HEAD"), cancellable = true)
    private static void pym$staysLocal(SubLevel subLevel, Entity entity, EntityAnchorArgument.Anchor anchor, CallbackInfo ci) {
        if (pym$ALREADY_LOCAL.get() != entity) return;
        pym$ALREADY_LOCAL.remove();
        ci.cancel();
    }
}
