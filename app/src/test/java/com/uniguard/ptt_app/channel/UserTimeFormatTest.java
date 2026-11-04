package com.uniguard.ptt_app.channel;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class UserTimeFormatTest {
    @Test
    public void parsesMicrosecondTimestamp_asUtc() {
        // 2026-11-04T04:46:47Z
        assertEquals(1_793_767_607_000L, UserTimeFormat.parseUtcMillis("2026-11-04T04:46:47.103456Z"));
    }

    @Test
    public void parsesWithoutFractionOrZone() {
        assertEquals(UserTimeFormat.parseUtcMillis("2026-11-04T04:46:47Z"),
                UserTimeFormat.parseUtcMillis("2026-11-04T04:46:47"));
    }

    @Test
    public void invalidValuesReturnMinusOne() {
        assertEquals(-1, UserTimeFormat.parseUtcMillis(null));
        assertEquals(-1, UserTimeFormat.parseUtcMillis(""));
        assertEquals(-1, UserTimeFormat.parseUtcMillis("yesterday"));
    }

    @Test
    public void initials() {
        assertEquals("AB", UserDetailBottomSheet.initials("alice bob"));
        assertEquals("A", UserDetailBottomSheet.initials("alice"));
        assertEquals("AC", UserDetailBottomSheet.initials("  alice  b  carol "));
        assertEquals("?", UserDetailBottomSheet.initials(null));
        assertEquals("?", UserDetailBottomSheet.initials("   "));
    }
}
