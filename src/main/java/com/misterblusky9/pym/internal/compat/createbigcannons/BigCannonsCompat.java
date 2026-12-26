package com.misterblusky9.pym.internal.compat.createbigcannons;


import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.entity.EntityScaleTracker;
import com.misterblusky9.pym.internal.extension.PymExtensions;
import com.misterblusky9.pym.internal.network.EntityScaleSyncPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class BigCannonsCompat {
    public static void init() {
        PymExtensions.nativeStaticEntity(FireScale::scales);
        NeoForge.EVENT_BUS.addListener(BigCannonsCompat::onStartTracking);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, BreechEject::onJoin);
    }

    private static void onStartTracking(PlayerEvent.StartTracking event) {
        Entity entity = event.getTarget();
        if (!FireScale.scales(entity) || !(event.getEntity() instanceof ServerPlayer player)) return;
        if (EntityScaleTracker.backend(entity) != EntityScaleTracker.Backend.NATIVE_STATIC) return;
        double scale = EntityScaleTracker.factor(entity);
        if (ScaleBounds.same(scale, 1.0D)) return;
        PacketDistributor.sendToPlayer(player, new EntityScaleSyncPayload(entity.getId(), scale, scale, 0));
    }

    private BigCannonsCompat() {}
}
