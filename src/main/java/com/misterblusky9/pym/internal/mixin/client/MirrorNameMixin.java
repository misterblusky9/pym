package com.misterblusky9.pym.internal.mixin.client;

import com.misterblusky9.pym.api.client.Mirrors;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundChangeSubLevelNamePacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ClientboundChangeSubLevelNamePacket.class, remap = false)
public abstract class MirrorNameMixin {
    @Inject(method = "handle", at = @At("HEAD"), cancellable = true, remap = false)
    private void pym$renameMirror(CallbackInfo ci) {
        ClientboundChangeSubLevelNamePacket packet = (ClientboundChangeSubLevelNamePacket) (Object) this;
        if (Mirrors.rename(packet.subLevelID(), packet.name())) ci.cancel();
    }
}
