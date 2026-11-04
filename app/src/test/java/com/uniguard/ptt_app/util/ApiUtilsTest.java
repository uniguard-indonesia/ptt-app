package com.uniguard.ptt_app.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ApiUtilsTest {
    @Test
    public void readsMessageField() {
        assertEquals("Invalid credentials", ApiUtils.messageFromJson("{\"message\":\"Invalid credentials\"}"));
    }

    @Test
    public void fallsBackOnMissingEmptyOrInvalid() {
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson("{}"));
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson("{\"message\":\"\"}"));
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson("{\"message\":{\"a\":1}}"));
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson("not json"));
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson(""));
        assertEquals(ApiUtils.UNKNOWN_ERROR, ApiUtils.messageFromJson("[1,2]"));
    }
}
