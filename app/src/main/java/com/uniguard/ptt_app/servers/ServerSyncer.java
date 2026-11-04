package com.uniguard.ptt_app.servers;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.data.models.ServerData;
import com.uniguard.ptt_app.db.MumlaSQLiteDatabase;

/**
 * Replaces the locally cached server list with the one from the backend. Used by login and by
 * the manual refresh, so both behave the same.
 */
public final class ServerSyncer {
    private ServerSyncer() {
    }

    /** Server entries the app can use: a host is required and the port must be 1-65535. */
    static boolean isValid(ServerData data) {
        if (data == null || data.getHost() == null || data.getHost().isEmpty()) {
            return false;
        }
        return data.getPort() >= 1 && data.getPort() <= 65535;
    }

    /**
     * Maps API servers to local ones, skipping invalid entries. {@code email} is the Mumble
     * username; a missing server password becomes an empty one.
     */
    @NonNull
    public static List<Server> toServers(List<ServerApi> apiServers, String email) {
        List<Server> servers = new ArrayList<>();
        if (apiServers == null) {
            return servers;
        }
        for (ServerApi api : apiServers) {
            ServerData data = api == null ? null : api.getServer();
            if (!isValid(data)) {
                continue;
            }
            String password = data.getPassword() == null ? "" : data.getPassword();
            servers.add(new Server(data.getId(), data.getName(), data.getHost(), data.getPort(),
                    email, password));
        }
        return servers;
    }

    /**
     * Blocking: call off the main thread. The delete and re-insert happen in one transaction,
     * so a failure leaves the previous list intact.
     */
    public static void sync(@NonNull Context context, List<ServerApi> apiServers, String email) {
        List<Server> fresh = toServers(apiServers, email);

        MumlaSQLiteDatabase db = new MumlaSQLiteDatabase(context.getApplicationContext());
        try {
            SQLiteDatabase sql = db.getWritableDatabase();
            sql.beginTransaction();
            try {
                for (Server server : db.getServers()) {
                    db.removeServer(server);
                }
                for (Server server : fresh) {
                    db.addServer(server);
                }
                sql.setTransactionSuccessful();
            } finally {
                sql.endTransaction();
            }
        } finally {
            db.close();
        }
    }
}
