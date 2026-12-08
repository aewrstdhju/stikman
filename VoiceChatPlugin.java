package com.example.stickmen;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import de.maxhenkel.voicechat.api.events.PlayerDisconnectedEvent;
import de.maxhenkel.voicechat.api.opus.OpusDecoder;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Берёт голос из Simple Voice Chat и передаёт на распознавание. */
@ForgeVoicechatPlugin
public class VoiceChatPlugin implements VoicechatPlugin {
    private final Map<UUID, OpusDecoder> decoders = new ConcurrentHashMap<>();

    @Override
    public String getPluginId() {
        return StickmenMod.ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
        registration.registerEvent(PlayerDisconnectedEvent.class, event -> {
            OpusDecoder decoder = decoders.remove(event.getPlayerUuid());
            if (decoder != null) decoder.close();
        });
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection sender = event.getSenderConnection();
        if (sender == null) return;
        UUID id = sender.getPlayer().getUuid();
        OpusDecoder decoder = decoders.computeIfAbsent(id, key -> event.getVoicechat().createDecoder());
        byte[] opus = event.getPacket().getOpusEncodedData();
        if (opus.length == 0) { // игрок замолчал
            decoder.resetState();
            return;
        }
        SpeechRecognition.accept(id, decoder.decode(opus));
    }
}
