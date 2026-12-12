package com.misterblusky9.pym.internal.compat.voicechat;

import com.misterblusky9.pym.internal.PymMod;
import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.ClientReceiveSoundEvent;
import de.maxhenkel.voicechat.api.events.EventRegistration;

@ForgeVoicechatPlugin
public final class PymVoicechatPlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return PymMod.MOD_ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(ClientReceiveSoundEvent.EntitySound.class, PymVoicechatPlugin::onVoice);
    }

    private static void onVoice(ClientReceiveSoundEvent.EntitySound event) {
        short[] audio = event.getRawAudio();
        if (audio == null) return;
        short[] heard = VoicePitch.hear(event.getId(), event.getEntityId(), audio);
        if (heard != audio) event.setRawAudio(heard);
    }
}
