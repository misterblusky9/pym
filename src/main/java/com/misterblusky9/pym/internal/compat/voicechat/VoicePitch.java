package com.misterblusky9.pym.internal.compat.voicechat;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.internal.client.SoundPitch;
import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.sound.VoiceShifter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VoicePitch {
    private static final long IDLE_NANOS = 30_000_000_000L;
    private static final Map<UUID, Voice> VOICES = new ConcurrentHashMap<>();
    private static volatile Map<UUID, Double> pitches;

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    public static short[] hear(UUID channel, UUID speaker, short[] audio) {
        Map<UUID, Double> known = pitches;
        if (known == null || channel == null || speaker == null) return audio;
        Double pitch = known.get(speaker);
        Voice voice = pitch == null ? VOICES.get(channel) : VOICES.computeIfAbsent(channel, id -> new Voice());
        if (voice == null) return audio;
        voice.heard = System.nanoTime();
        if (pitch != null) voice.pitch = pitch;
        if (audio.length > 0) return voice.shifter.shift(audio, voice.pitch);
        voice.shifter.reset();
        return audio;
    }

    private static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || !PymConfig.scaleVoiceChat()) {
            pitches = null;
            VOICES.clear();
            return;
        }
        double listener = SoundPitch.cameraScale();
        Map<UUID, Double> next = new HashMap<>();
        for (Player player : level.players()) {
            next.put(player.getUUID(), SoundPitch.between(listener, Pym.entities().scaleOf(player)));
        }
        pitches = next;
        long now = System.nanoTime();
        VOICES.values().removeIf(voice -> now - voice.heard > IDLE_NANOS);
    }

    private static final class Voice {
        private final VoiceShifter shifter = new VoiceShifter();
        private volatile double pitch = 1.0D;
        private volatile long heard = System.nanoTime();
    }

    private VoicePitch() {}
}
