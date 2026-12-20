package com.misterblusky9.pym.internal.collision;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SableStepMixinPlugin implements IMixinConfigPlugin {
    private static final Map<String, String> REQUIRED_METHODS = Map.of(
            "com.misterblusky9.pym.internal.mixin.collision.SubLevelEntityCollisionLegacyStepMixin", "hasCollision",
            "com.misterblusky9.pym.internal.mixin.collision.SubLevelEntityCollisionStepMixin", "shouldStopStepUp");

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String method = REQUIRED_METHODS.get(mixinClassName);
        if (method == null) return true;
        try {
            ClassNode node = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName.replace('.', '/'));
            return node.methods.stream().anyMatch(candidate -> candidate.name.equals(method));
        } catch (ClassNotFoundException | IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
