package com.uniguard.ptt_app.servers;

import android.content.Context;

import java.util.List;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.R;

/** Servers assigned to the signed-in user (synced from the backend). */
public class FavouriteServerAdapter extends ServerAdapter<Server> {

    public FavouriteServerAdapter(Context context, List<Server> servers) {
        super(context, R.layout.server_list_row, servers);
    }
}
