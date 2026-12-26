package com.misterblusky9.pym.internal.mixin.sable;

import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.TickingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

@Mixin(Level.class)
public interface LevelTickersAccessor {
    @Accessor("blockEntityTickers")
    List<TickingBlockEntity> pym$getTickers();

    @Accessor("pendingBlockEntityTickers")
    List<TickingBlockEntity> pym$getPendingTickers();
}
