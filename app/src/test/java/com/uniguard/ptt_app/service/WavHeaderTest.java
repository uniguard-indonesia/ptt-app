package com.uniguard.ptt_app.service;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

public class WavHeaderTest {
    private static ByteBuffer header(long audioLength) {
        return ByteBuffer.wrap(WavHeader.build(audioLength, 48000, 1, 16)).order(ByteOrder.LITTLE_ENDIAN);
    }

    private static String tag(byte[] h, int at) {
        return new String(h, at, 4, StandardCharsets.US_ASCII);
    }

    @Test
    public void isTheRightSizeAndTagged() {
        byte[] h = WavHeader.build(0, 48000, 1, 16);
        assertEquals(44, h.length);
        assertEquals("RIFF", tag(h, 0));
        assertEquals("WAVE", tag(h, 8));
        assertEquals("fmt ", tag(h, 12));
        assertEquals("data", tag(h, 36));
    }

    @Test
    public void describesMono16BitPcmAt48k() {
        ByteBuffer b = header(1000);
        assertEquals(16, b.getInt(16));          // fmt chunk size
        assertEquals(1, b.getShort(20));         // PCM
        assertEquals(1, b.getShort(22));         // channels
        assertEquals(48000, b.getInt(24));       // sample rate
        assertEquals(96000, b.getInt(28));       // byte rate = 48000 * 1 * 2
        assertEquals(2, b.getShort(32));         // block align = channels * bytes per sample
        assertEquals(16, b.getShort(34));        // bits per sample
    }

    @Test
    public void sizesFollowTheAudioLength() {
        ByteBuffer b = header(123456);
        assertEquals(123456 + 36, b.getInt(4));
        assertEquals(123456, b.getInt(40));
    }

    @Test
    public void handlesLengthsAbove16Mb() {
        ByteBuffer b = header(0x01020304L);
        assertEquals(0x01020304, b.getInt(40));
    }
}
