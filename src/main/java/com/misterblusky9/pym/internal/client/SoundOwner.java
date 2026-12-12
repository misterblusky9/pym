package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.api.Pym;
import com.misterblusky9.pym.api.ScaleBounds;
import com.misterblusky9.pym.internal.sound.SoundEmitters;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;

public final class SoundOwner {
    private static final ClassValue<List<Field>> OWNER_FIELDS = new ClassValue<>() {
        @Override
        protected List<Field> computeValue(Class<?> type) {
            List<Field> fields = new ArrayList<>();
            for (Class<?> at = type; at != null && at != AbstractSoundInstance.class; at = at.getSuperclass()) {
                for (Field field : at.getDeclaredFields()) {
                    if (Modifier.isStatic(field.getModifiers())) continue;
                    if (!Entity.class.isAssignableFrom(field.getType())
                            && !BlockEntity.class.isAssignableFrom(field.getType())) continue;
                    if (field.trySetAccessible()) fields.add(field);
                }
            }
            return List.copyOf(fields);
        }
    };

    private final double sentScale;
    private boolean resolved;
    private Object owner;
    private double last = ScaleBounds.FULL;

    public SoundOwner(double sentScale) {
        this.sentScale = sentScale;
    }

    double scale(SoundInstance sound, boolean framed, SubLevel frame) {
        if (!this.resolved) {
            this.resolved = true;
            this.owner = resolve(sound);
        }
        if (this.owner instanceof BlockEntity block) {
            if (block.getLevel() == null) return this.last;
            return this.last = scaleOf(Sable.HELPER.getContaining(block.getLevel(), block.getBlockPos()));
        }
        if (framed && (frame == null || frame.isRemoved())) return this.last;

        double own = this.sentScale;
        if (!ScaleBounds.isValid(own)) {
            if (this.owner instanceof Entity entity) {
                if (entity.isRemoved()) return this.last;
                own = Pym.entities().scaleOf(entity);
            } else {
                own = ScaleBounds.FULL;
            }
        }
        return this.last = own * scaleOf(frame);
    }

    static double scaleOf(SubLevel subLevel) {
        return subLevel instanceof ClientSubLevel client && !client.isRemoved()
                ? ParticleEmitterSource.scaleOf(client) : ScaleBounds.FULL;
    }

    private Object resolve(SoundInstance sound) {
        if (ScaleBounds.isValid(this.sentScale)) return null;
        for (Field field : OWNER_FIELDS.get(sound.getClass())) {
            try {
                Object value = field.get(sound);
                if (value != null) return value;
            } catch (IllegalAccessException ignored) {
            }
        }
        return SoundEmitters.at(Minecraft.getInstance().level, sound.getX(), sound.getY(), sound.getZ(), sound.getSource());
    }
}
