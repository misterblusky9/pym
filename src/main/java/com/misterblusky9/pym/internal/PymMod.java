package com.misterblusky9.pym.internal;

import com.misterblusky9.pym.api.Detached;
import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.internal.compat.createbigcannons.BigCannonsCompat;
import com.misterblusky9.pym.internal.compat.loconautics.LoconauticsCompat;
import com.misterblusky9.pym.internal.compat.pehkui.PehkuiEntityScaling;
import com.misterblusky9.pym.internal.compat.photomancy.BlueprintScales;
import com.misterblusky9.pym.internal.compat.sable_player_ragdoll.RagdollScale;
import com.misterblusky9.pym.internal.compat.simulated.SimulatedCompat;
import com.misterblusky9.pym.internal.compat.simurail.SimurailCompat;
import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.network.ScaleNetwork;
import com.misterblusky9.pym.internal.recovery.LostAndFoundMenu;
import com.misterblusky9.pym.internal.recovery.StoredSubLevels;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;

@Mod(PymMod.MOD_ID)
public final class PymMod {
    public static final String MOD_ID = "pym";

    public PymMod(IEventBus modBus, ModContainer modContainer) {
        PymConfig.register(modBus, modContainer);
        modBus.addListener(ScaleNetwork::register);
        LostAndFoundMenu.MENUS.register(modBus);
        NeoForge.EVENT_BUS.addListener(Detached::tick);
        NeoForge.EVENT_BUS.addListener(Detached::stopped);
        NeoForge.EVENT_BUS.addListener(Hosted::tick);
        NeoForge.EVENT_BUS.addListener(Hosted::stopped);
        NeoForge.EVENT_BUS.addListener(StoredSubLevels::tick);
        NeoForge.EVENT_BUS.addListener(StoredSubLevels::stopping);

        PehkuiEntityScaling.initialize();
        if (ModList.get().isLoaded("simulated")) SimulatedCompat.init();
        if (ModList.get().isLoaded("simurail")) SimurailCompat.init();
        if (ModList.get().isLoaded("createbigcannons")) BigCannonsCompat.init();
        if (ModList.get().isLoaded("loconautics")) LoconauticsCompat.init();
        if (ModList.get().isLoaded("sable_schematic_api")) BlueprintScales.register();
        if (ModList.get().isLoaded(RagdollScale.MOD_ID)) RagdollScale.init();
    }
}
