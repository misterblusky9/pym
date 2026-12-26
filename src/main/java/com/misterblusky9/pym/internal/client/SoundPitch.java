package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.api.client.ScaledSound;
import com.misterblusky9.pym.internal.config.PymConfig;
import com.misterblusky9.pym.internal.mixin.client.MovingSoundInstanceDelegateAccessor;
import com.misterblusky9.pym.internal.network.ScaledSoundPayload;
import dev.ryanhcode.sable.sound.MovingSoundInstanceDelegate;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

public final class SoundPitch {
    private static double sentScale = Double.NaN;

    public static double listenerScale() {
        return PymConfig.scaleSoundPitch() ? cameraScale() : Double.NaN;
    }

    public static double cameraScale() {
        Entity listener = Minecraft.getInstance().getCameraEntity();
        double scale = listener == null ? ScaleBounds.FULL : Pym.entities().scaleOf(listener);
        return ScaleBounds.isValid(scale) ? scale : ScaleBounds.FULL;
    }

    public static float of(SoundInstance sound) {
        if (!followsSize(sound)) return 1.0F;
        double listener = listenerScale();
        if (Double.isNaN(listener)) return 1.0F;
        return (float) between(listener, sourceScale(sound));
    }

    public static double between(double listener, double source) {
        if (!ScaleBounds.isValid(source) || ScaleBounds.same(source, listener)) return 1.0D;
        return ScaledSound.pitch(listener, source);
    }

    public static boolean followsSize(SoundInstance sound) {
        return !sound.isRelative() && !isMusicOrVoice(sound);
    }

    public static double stretch(SoundInstance sound) {
        float relative = of(sound);
        if (relative == 1.0F) return 1.0D;
        float own = sound.getPitch();
        return own > 0.0F ? clamp(own * relative) / clamp(own) : clamp(relative);
    }

    public static double reach(SoundInstance sound) {
        SoundSource source = sound.getSource();
        if (sound.isRelative() || source == SoundSource.MUSIC
                || source == SoundSource.VOICE || source == SoundSource.MASTER) return 1.0D;
        return ScaledSound.reach(sourceScale(sound));
    }

    public static int stretchSteps(SoundInstance sound) {
        return StretchedSounds.steps(stretch(sound));
    }

    private static double clamp(double pitch) {
        return Math.max(0.5D, Math.min(2.0D, pitch));
    }

    public static double sentScale() {
        return sentScale;
    }

    public static void accept(ScaledSoundPayload payload) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        withSentScale(payload.scale(), () -> connection.handleSoundEvent(payload.packet()));
    }

    public static void withSentScale(double scale, Runnable action) {
        double outer = sentScale;
        sentScale = scale;
        try {
            action.run();
        } finally {
            sentScale = outer;
        }
    }

    private static double sourceScale(SoundInstance sound) {
        boolean framed = sound instanceof MovingSoundInstanceDelegate;
        SoundInstance inner = framed ? ((MovingSoundInstanceDelegate) sound).instance : sound;
        SubLevel frame = framed ? ((MovingSoundInstanceDelegateAccessor) sound).pym$subLevel() : null;
        if (inner instanceof AudioStream) return Double.NaN;
        if (inner instanceof ScaledSound scaled) return scaled.soundScale();
        if (inner instanceof OwnedSound owned) return owned.pym$owner().scale(inner, framed, frame);
        return SoundOwner.scaleOf(frame);
    }

    private static boolean isMusicOrVoice(SoundInstance sound) {
        SoundSource source = sound.getSource();
        if (source == SoundSource.RECORDS) return sound.getSound() == null || !sound.getSound().shouldStream();
        return source == SoundSource.MUSIC || source == SoundSource.VOICE || source == SoundSource.MASTER;
    }

    private SoundPitch() {}
}
