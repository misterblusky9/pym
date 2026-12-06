package com.misterblusky9.pym.api;

import com.misterblusky9.pym.internal.compat.MixinHookCheck;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class MixinHooks {
    public static void warnMissing(String mod, String version, ClassNode target, IMixinInfo mixin) {
        MixinHookCheck.warnMissing(mod, version, target, mixin);
    }

    private MixinHooks() {}
}
