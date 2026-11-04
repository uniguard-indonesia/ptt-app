/*
 * Copyright (C) 2014 Andrew Comminos
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.uniguard.ptt_app.servers;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.widget.PopupMenu;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.R;

/**
 * Shows servers as cards and pings each one for its status. Keeps the small list API
 * (add/remove/clear/sort/getItem) that the old ArrayAdapter version had.
 *
 * Created by andrew on 05/05/14.
 */
public abstract class ServerAdapter<E extends Server> extends RecyclerView.Adapter<ServerAdapter.Holder> {
    private static final int MAX_ACTIVE_PINGS = 50;

    public interface OnServerClickListener<E extends Server> {
        void onServerClick(@NonNull E server);
    }

    private final ConcurrentHashMap<Server, ServerInfoResponse> mInfoResponses = new ConcurrentHashMap<>();
    private final Set<Server> mPinged = new HashSet<>();
    private final ExecutorService mPingExecutor = Executors.newFixedThreadPool(MAX_ACTIVE_PINGS);
    private final Context mContext;
    private final int mViewResource;
    private final List<E> mItems;
    private OnServerClickListener<E> mClickListener;

    public ServerAdapter(Context context, int viewResource, List<E> servers) {
        mContext = context;
        mViewResource = viewResource;
        mItems = new ArrayList<>(servers);
    }

    protected Context getContext() {
        return mContext;
    }

    public void setOnServerClickListener(OnServerClickListener<E> listener) {
        mClickListener = listener;
    }

    // --- list API (was ArrayAdapter) ---

    public E getItem(int position) {
        return mItems.get(position);
    }

    public int getCount() {
        return mItems.size();
    }

    public void add(E server) {
        mItems.add(server);
        notifyItemInserted(mItems.size() - 1);
    }

    public void remove(E server) {
        int index = mItems.indexOf(server);
        if (index >= 0) {
            mItems.remove(index);
            notifyItemRemoved(index);
        }
    }

    public void clear() {
        int size = mItems.size();
        mItems.clear();
        notifyItemRangeRemoved(0, size);
    }

    public void sort(Comparator<? super E> comparator) {
        Collections.sort(mItems, comparator);
        notifyItemRangeChanged(0, mItems.size());
    }

    @Override
    public int getItemCount() {
        return mItems.size();
    }

    // --- view holder ---

    public static class Holder extends RecyclerView.ViewHolder {
        final TextView name;
        final TextView user;
        final TextView address;
        final ImageView more;
        final TextView version;
        final TextView latency;
        final TextView users;
        final ProgressBar progress;

        Holder(View view) {
            super(view);
            name = view.findViewById(R.id.server_row_name);
            user = view.findViewById(R.id.server_row_user);
            address = view.findViewById(R.id.server_row_address);
            more = view.findViewById(R.id.server_row_more);
            version = view.findViewById(R.id.server_row_version_status);
            latency = view.findViewById(R.id.server_row_latency);
            users = view.findViewById(R.id.server_row_usercount);
            progress = view.findViewById(R.id.server_row_ping_progress);
        }
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(mViewResource, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        final E server = mItems.get(position);

        ServerInfoResponse infoResponse = mInfoResponses.get(server);
        // If there is a null value for the server info (rather than none at all), the
        // request must have failed.
        boolean requestExists = infoResponse != null;
        boolean requestFailure = infoResponse != null && infoResponse.isDummy();

        holder.name.setText(server.getName());
        if (holder.user != null)
            holder.user.setText(server.getUsername());
        if (holder.address != null) {
            holder.address.setText(server.getHost()
                    + (server.getPort() == 0 ? "" : ":" + server.getPort()));
        }

        holder.itemView.setOnClickListener(v -> {
            if (mClickListener != null) mClickListener.onServerClick(server);
        });

        if (holder.more != null) {
            holder.more.setOnClickListener(v -> onServerOptionsClick(server, holder.more));
        }

        holder.version.setVisibility(!requestExists ? View.INVISIBLE : View.VISIBLE);
        holder.users.setVisibility(!requestExists ? View.INVISIBLE : View.VISIBLE);
        holder.latency.setVisibility(!requestExists ? View.INVISIBLE : View.VISIBLE);
        holder.progress.setVisibility(!requestExists ? View.VISIBLE : View.INVISIBLE);

        if (infoResponse != null && !requestFailure) {
            holder.version.setText(mContext.getString(R.string.online) + " (" + infoResponse.getVersionString() + ")");
            holder.users.setText(infoResponse.getCurrentUsers() + "/" + infoResponse.getMaximumUsers());
            holder.latency.setText(infoResponse.getLatency() + "ms");
        } else if (requestFailure) {
            holder.version.setText(R.string.offline);
            holder.users.setText("");
            holder.latency.setText("");
        }

        onBindServer(holder, server);

        // Ping the server once, then refresh just its row.
        if (infoResponse == null && mPinged.add(server)) {
            ServerInfoTask task = new ServerInfoTask() {
                protected void onPostExecute(ServerInfoResponse result) {
                    super.onPostExecute(result);
                    mInfoResponses.put(server, result);
                    int index = mItems.indexOf(server);
                    if (index >= 0) notifyItemChanged(index);
                }
            };
            task.executeOnExecutor(mPingExecutor, server);
        }
    }

    /** Hook for subclasses to bind extra, row-specific views. */
    protected void onBindServer(@NonNull Holder holder, @NonNull E server) {
    }

    private void onServerOptionsClick(final Server server, View optionsButton) {
        PopupMenu popupMenu = new PopupMenu(mContext, optionsButton);
        popupMenu.inflate(getPopupMenuResource());
        popupMenu.setOnMenuItemClickListener(menuItem -> onPopupItemClick(server, menuItem));
        popupMenu.show();
    }

    public abstract int getPopupMenuResource();

    public abstract boolean onPopupItemClick(Server server, MenuItem menuItem);
}
