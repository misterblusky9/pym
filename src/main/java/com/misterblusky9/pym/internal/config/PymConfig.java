package com.misterblusky9.pym.internal.config;

import com.misterblusky9.pym.api.client.RenderDetail;
import com.misterblusky9.pym.internal.scale.PlotScan;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PymConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec CLIENT_SPEC;
    public static final double DEFAULT_LOCONAUTICS_TRACK_SCALE_TOLERANCE = 0.1D;

    private static final ModConfigSpec.ConfigValue<List<? extends String>> NO_SHRINK_BLOCKS;
    private static final ModConfigSpec.IntValue SHRUNK_BLOCK_LIMIT;
    private static final ModConfigSpec.BooleanValue RESIZE_ENTITIES_WITH_SUBLEVELS;
    private static final ModConfigSpec.BooleanValue SIMURAIL_SUPPORT;
    private static final ModConfigSpec.BooleanValue TOY_AERODYNAMICS;
    private static final ModConfigSpec.DoubleValue LOCONAUTICS_TRACK_SCALE_TOLERANCE;
    private static final ModConfigSpec.DoubleValue DETAIL_CUTOFF;
    private static final ModConfigSpec.BooleanValue SCALE_SOUND_PITCH;
    private static final ModConfigSpec.BooleanValue SCALE_HEARING_DISTANCE;
    private static final ModConfigSpec.BooleanValue SCALE_VOICE_CHAT;

    private static volatile boolean resizeEntitiesWithSublevels = true;
    private static volatile boolean simurailSupport = false;
    private static volatile boolean toyAerodynamics = false;
    private static volatile double loconauticsTrackScaleTolerance = DEFAULT_LOCONAUTICS_TRACK_SCALE_TOLERANCE;
    private static volatile double detailCutoff = RenderDetail.DEFAULT_RATIO;
    private static volatile boolean scaleSoundPitch = true;
    private static volatile boolean scaleHearingDistance = true;
    private static volatile boolean scaleVoiceChat = false;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("shrinking");
        NO_SHRINK_BLOCKS = builder
                .comment(
                        "Blocks that stop a sublevel from shrinking below 1x, on top of the #pym:noshrink tag.",
                        "Use full registry ids, for example [\"create:steam_engine\"]."
                )
                .defineListAllowEmpty("noShrinkBlocks", List.<String>of(), PymConfig::isBlockId);
        SHRUNK_BLOCK_LIMIT = builder
                .comment("The most blocks a sublevel may hold while it is below 1x. " + Integer.MAX_VALUE + " means no limit.")
                .defineInRange("shrunkBlockLimit", Integer.MAX_VALUE, 1, Integer.MAX_VALUE);
        builder.pop();

        builder.push("entities");
        RESIZE_ENTITIES_WITH_SUBLEVELS = builder
                .comment(
                        "Whether mobs and players standing on a sublevel resize with it.",
                        "Armor stands, paintings, item frames and displays always follow."
                )
                .define("resizeEntitiesWithSublevels", true);
        builder.pop();

        builder.push("flight");
        TOY_AERODYNAMICS = builder
                .comment(
                        "Toy aerodynamics: scaled planes fly like real scale models. A 1/16 plane takes off and cruises at 1/4 the speed,",
                        "a 4x plane at twice the speed, and small planes turn and react much faster.",
                        "Worn builds count as the wearer's size, so they fly the same as with this off until the wearer is resized.",
                        "Off: a scaled plane flies at the same speed and turn rate as the same plane at 1x."
                )
                .define("toyAerodynamics", false);
        builder.pop();

        builder.push("experimental");
        SIMURAIL_SUPPORT = builder
                .comment(
                        "Experimental Simurail support: train cars follow a resized track, and rail guides",
                        "neither carry a resize nor get their limits scaled twice."
                )
                .define("simurailSupport", false);
        builder.pop();

        builder.comment("Create: Loconautics trains.").push("loconautics");
        LOCONAUTICS_TRACK_SCALE_TOLERANCE = builder.comment(
                "How far a train car's scale may differ from its track's scale and still run on it.",
                "0.1 means the larger of the two may be up to 10% bigger than the smaller. 0 means they must match exactly.")
                .defineInRange("trackScaleTolerance", DEFAULT_LOCONAUTICS_TRACK_SCALE_TOLERANCE, 0.0D, 100.0D);
        builder.pop();

        SPEC = builder.build();

        ModConfigSpec.Builder client = new ModConfigSpec.Builder();
        client.push("rendering");
        DETAIL_CUTOFF = client
                .comment(
                        "Skip shadows on a sublevel once the viewer is this many times its scale.",
                        "16 means a 1x player stops drawing them on crafts at 1/16 and smaller."
                )
                .defineInRange("detailCutoffRatio", RenderDetail.DEFAULT_RATIO, 2.0D, 1024.0D);
        client.pop();

        client.push("sounds");
        SCALE_SOUND_PITCH = client
                .comment(
                        "Pitch sounds by the size of whatever makes them compared to your own.",
                        "Things bigger than you sound deeper, things smaller than you sound higher. Background music is never changed."
                )
                .define("scaleSoundPitch", true);
        SCALE_HEARING_DISTANCE = client
                .comment(
                        "Let the size of whatever makes a sound change how far away you can hear it.",
                        "1/16 size carries a quarter as far, 16x size carries four times as far. Background music is never changed."
                )
                .define("scaleHearingDistance", true);
        client.pop();

        client.push("experimental");
        SCALE_VOICE_CHAT = client
                .comment(
                        "Experimental Simple Voice Chat support: pitch nearby players' voices by their size compared to your own.",
                        "Only changes what you hear. Group chat is left alone."
                )
                .define("scaleVoiceChat", true);
        client.pop();
        CLIENT_SPEC = client.build();
    }

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, CLIENT_SPEC);
        modBus.addListener(PymConfig::onLoad);
        modBus.addListener(PymConfig::onReload);
    }

    private static void onLoad(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == SPEC) refresh();
        if (event.getConfig().getSpec() == CLIENT_SPEC) refreshClient();
    }

    private static void onReload(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == SPEC) refresh();
        if (event.getConfig().getSpec() == CLIENT_SPEC) refreshClient();
    }

    public static boolean resizeEntitiesWithSublevels() {
        return resizeEntitiesWithSublevels;
    }

    public static boolean simurailSupport() {
        return simurailSupport;
    }

    public static boolean toyAerodynamics() {
        return toyAerodynamics;
    }

    public static double loconauticsTrackScaleTolerance() {
        return loconauticsTrackScaleTolerance;
    }

    public static double detailCutoff() {
        return detailCutoff;
    }

    public static boolean scaleSoundPitch() {
        return scaleSoundPitch;
    }

    public static boolean scaleHearingDistance() {
        return scaleHearingDistance;
    }

    public static boolean scaleVoiceChat() {
        return scaleVoiceChat;
    }

    private static void refreshClient() {
        detailCutoff = DETAIL_CUTOFF.get();
        scaleSoundPitch = SCALE_SOUND_PITCH.get();
        scaleHearingDistance = SCALE_HEARING_DISTANCE.get();
        scaleVoiceChat = SCALE_VOICE_CHAT.get();
    }

    private static void refresh() {
        Set<Block> noShrink = new HashSet<>();
        for (String raw : NO_SHRINK_BLOCKS.get()) {
            ResourceLocation id = ResourceLocation.tryParse(raw);
            if (id != null) BuiltInRegistries.BLOCK.getOptional(id).ifPresent(noShrink::add);
        }
        PlotScan.configure(noShrink, SHRUNK_BLOCK_LIMIT.get());
        resizeEntitiesWithSublevels = RESIZE_ENTITIES_WITH_SUBLEVELS.get();
        simurailSupport = SIMURAIL_SUPPORT.get();
        toyAerodynamics = TOY_AERODYNAMICS.get();
        loconauticsTrackScaleTolerance = LOCONAUTICS_TRACK_SCALE_TOLERANCE.get();
    }

    private static boolean isBlockId(Object value) {
        return value instanceof String id && ResourceLocation.tryParse(id) != null;
    }

    private PymConfig() {}
}
