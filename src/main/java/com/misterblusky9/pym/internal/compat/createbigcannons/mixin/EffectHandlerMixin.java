package com.misterblusky9.pym.internal.compat.createbigcannons.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.misterblusky9.pym.internal.compat.createbigcannons.FireScale;
import com.misterblusky9.pym.internal.client.EffectScales;
import org.spongepowered.asm.mixin.Mixin;
import rbasamoyai.createbigcannons.network.CBCClientHandlers;
import rbasamoyai.createbigcannons.network.ClientboundCBCExplodePacket;
import rbasamoyai.createbigcannons.network.ClientboundFluidExplodePacket;
import rbasamoyai.createbigcannons.network.ClientboundPlayBlockHitEffectPacket;

@Mixin(value = CBCClientHandlers.class, remap = false)
public abstract class EffectHandlerMixin {
    @WrapMethod(method = "addExplosionFromServer")
    private static void pym$explosion(ClientboundCBCExplodePacket packet, Operation<Void> original) {
        double scale = EffectScales.take(packet.x(), packet.y(), packet.z());
        if (!FireScale.shrunk(scale)) {
            original.call(packet);
            return;
        }
        ClientboundCBCExplodePacket full = new ClientboundCBCExplodePacket(
                packet.x(), packet.y(), packet.z(),
                (float) (packet.blockPower() / FireScale.power(scale)), (float) (packet.entityPower() / FireScale.power(scale)), packet.toBlow(),
                packet.knockbackX(), packet.knockbackY(), packet.knockbackZ(), packet.explosionType());
        EffectScales.play(scale, () -> original.call(full));
    }

    @WrapMethod(method = "addFluidExplosionFromServer")
    private static void pym$fluidExplosion(ClientboundFluidExplodePacket packet, Operation<Void> original) {
        double scale = EffectScales.take(packet.x(), packet.y(), packet.z());
        if (!FireScale.shrunk(scale)) {
            original.call(packet);
            return;
        }
        double effect = scale / FireScale.power(scale);
        ClientboundFluidExplodePacket sized = new ClientboundFluidExplodePacket(
                packet.x(), packet.y(), packet.z(),
                (float) (packet.blockRadius() * effect), (float) (packet.entityRadius() * effect), packet.toBlow(),
                packet.knockbackX(), packet.knockbackY(), packet.knockbackZ(), packet.fluid());
        EffectScales.play(scale, () -> original.call(sized));
    }

    @WrapMethod(method = "playBlockHitEffect")
    private static void pym$blockHit(ClientboundPlayBlockHitEffectPacket packet, Operation<Void> original) {
        double scale = EffectScales.take(packet.x(), packet.y(), packet.z());
        if (FireScale.shrunk(scale)) EffectScales.play(scale, () -> original.call(packet));
        else original.call(packet);
    }
}
