package com.uniguard.ptt_app.channel;

import androidx.annotation.NonNull;

import com.uniguard.humla.model.IChannel;
import com.uniguard.humla.model.WhisperTargetChannel;

/** Whisper target for everyone in one channel (no subchannels or links), remembering which channel. */
final class ShoutTarget extends WhisperTargetChannel {
    private final int channelId;

    ShoutTarget(@NonNull IChannel channel) {
        super(channel, false, false, null);
        this.channelId = channel.getId();
    }

    int getChannelId() {
        return channelId;
    }
}
