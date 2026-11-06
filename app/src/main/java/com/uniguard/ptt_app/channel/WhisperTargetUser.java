package com.uniguard.ptt_app.channel;

import androidx.annotation.NonNull;

import com.uniguard.humla.model.IUser;
import com.uniguard.humla.model.WhisperTarget;
import com.uniguard.humla.protobuf.Mumble;

/** Whisper target that sends the voice to one user, wherever they are (no need to join their channel). */
final class WhisperTargetUser implements WhisperTarget {
    private final int session;
    private final String name;

    WhisperTargetUser(@NonNull IUser user) {
        this.session = user.getSession();
        this.name = user.getName();
    }

    int getSession() {
        return session;
    }

    @Override
    public Mumble.VoiceTarget.Target createTarget() {
        return Mumble.VoiceTarget.Target.newBuilder().addSession(session).build();
    }

    @Override
    public String getName() {
        return name;
    }
}
