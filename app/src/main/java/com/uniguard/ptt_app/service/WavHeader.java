package com.uniguard.ptt_app.service;

import androidx.annotation.NonNull;

/** Builds the 44-byte header of a PCM WAV file (little endian). Pure, so it can be unit-tested. */
final class WavHeader {
    static final int SIZE = 44;

    private WavHeader() {
    }

    /**
     * @param audioLength number of PCM bytes that follow the header (0 while still recording)
     */
    @NonNull
    static byte[] build(long audioLength, int sampleRate, int channels, int bitsPerSample) {
        long byteRate = (long) sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        byte[] h = new byte[SIZE];
        put(h, 0, "RIFF");
        putInt(h, 4, audioLength + 36); // size of everything after this field
        put(h, 8, "WAVE");
        put(h, 12, "fmt ");
        putInt(h, 16, 16);              // size of the fmt chunk
        putShort(h, 20, 1);             // PCM
        putShort(h, 22, channels);
        putInt(h, 24, sampleRate);
        putInt(h, 28, byteRate);
        putShort(h, 32, blockAlign);
        putShort(h, 34, bitsPerSample);
        put(h, 36, "data");
        putInt(h, 40, audioLength);
        return h;
    }

    private static void put(byte[] h, int at, String tag) {
        for (int i = 0; i < tag.length(); i++) {
            h[at + i] = (byte) tag.charAt(i);
        }
    }

    private static void putInt(byte[] h, int at, long v) {
        h[at] = (byte) (v & 0xff);
        h[at + 1] = (byte) ((v >> 8) & 0xff);
        h[at + 2] = (byte) ((v >> 16) & 0xff);
        h[at + 3] = (byte) ((v >> 24) & 0xff);
    }

    private static void putShort(byte[] h, int at, int v) {
        h[at] = (byte) (v & 0xff);
        h[at + 1] = (byte) ((v >> 8) & 0xff);
    }
}
