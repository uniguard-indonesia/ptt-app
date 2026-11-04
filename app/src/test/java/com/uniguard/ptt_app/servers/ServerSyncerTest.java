package com.uniguard.ptt_app.servers;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.data.models.ServerData;

public class ServerSyncerTest {
    private static final Gson GSON = new Gson();

    private static ServerApi api(String serverJson) {
        return GSON.fromJson("{\"server\":" + serverJson + "}", ServerApi.class);
    }

    private static ServerData data(String json) {
        return GSON.fromJson(json, ServerData.class);
    }

    @Test
    public void validRequiresHostAndPortInRange() {
        assertTrue(ServerSyncer.isValid(data("{\"host\":\"a.b\",\"port\":64738}")));
        assertFalse(ServerSyncer.isValid(data("{\"host\":\"\",\"port\":64738}")));
        assertFalse(ServerSyncer.isValid(data("{\"port\":64738}")));
        assertFalse(ServerSyncer.isValid(data("{\"host\":\"a.b\",\"port\":0}")));
        assertFalse(ServerSyncer.isValid(data("{\"host\":\"a.b\",\"port\":70000}")));
        assertFalse(ServerSyncer.isValid(null));
    }

    @Test
    public void toServers_skipsInvalid_andNeverReturnsNullPassword() {
        List<ServerApi> input = Arrays.asList(
                api("{\"id\":1,\"name\":\"ok\",\"host\":\"h\",\"port\":1,\"password\":\"pw\"}"),
                api("{\"id\":2,\"name\":\"nopass\",\"host\":\"h2\",\"port\":2}"),
                api("{\"id\":3,\"name\":\"nohost\",\"port\":3}"),
                null);

        List<Server> servers = ServerSyncer.toServers(input, "me@x.id");

        assertEquals(2, servers.size());
        assertEquals("pw", servers.get(0).getPassword());
        assertEquals("me@x.id", servers.get(0).getUsername());
        assertEquals("", servers.get(1).getPassword());
    }

    @Test
    public void toServers_nullOrEmptyInput_isEmpty() {
        assertTrue(ServerSyncer.toServers(null, "e").isEmpty());
        assertTrue(ServerSyncer.toServers(Collections.emptyList(), "e").isEmpty());
    }
}
