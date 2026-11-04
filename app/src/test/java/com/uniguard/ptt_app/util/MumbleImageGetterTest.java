package com.uniguard.ptt_app.util;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

public class MumbleImageGetterTest {
    @Test
    public void readBounded_returnsDataWithinLimit() throws IOException {
        byte[] data = new byte[10_000];
        for (int i = 0; i < data.length; i++) data[i] = (byte) i;
        assertArrayEquals(data, MumbleImageGetter.readBounded(new ByteArrayInputStream(data), 64_000));
    }

    @Test
    public void readBounded_acceptsExactlyTheLimit() throws IOException {
        byte[] data = new byte[1000];
        assertArrayEquals(data, MumbleImageGetter.readBounded(new ByteArrayInputStream(data), 1000));
    }

    @Test
    public void readBounded_givesUpWhenOverTheLimit() throws IOException {
        assertNull(MumbleImageGetter.readBounded(new ByteArrayInputStream(new byte[1001]), 1000));
    }

    @Test
    public void readBounded_handlesEmptyStream() throws IOException {
        assertArrayEquals(new byte[0], MumbleImageGetter.readBounded(new ByteArrayInputStream(new byte[0]), 10));
    }
}
