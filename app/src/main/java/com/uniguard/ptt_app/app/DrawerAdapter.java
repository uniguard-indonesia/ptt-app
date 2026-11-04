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

package com.uniguard.ptt_app.app;

import android.content.Context;
import android.graphics.PorterDuff;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.R;

/**
 * The navigation drawer: a logo, section headers and items. Items that need a connection are
 * greyed out and not clickable while disconnected.
 *
 * Created by andrew on 01/08/13.
 */
public class DrawerAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    /**
     * Provides context for the drawer module.
     */
    public interface DrawerDataProvider {

        /**
         * @return true if connected, false otherwise.
         */
        boolean isConnected();

        /**
         * @return The name of the connected server. If not connected, then null.
         */
        String getConnectedServerName();
    }

    /** Called with the row id of the item the user tapped. */
    public interface OnItemClickListener {
        void onItemClick(int itemId);
    }

    // Drawer rows, integer value is id
    public static final int HEADER_CONNECTED_SERVER = 0;
    public static final int ITEM_SERVER = 1;
    public static final int ITEM_PINNED_CHANNELS = 2;
    public static final int ITEM_INFO = 3;
    public static final int ITEM_ACCESS_TOKENS = 4;
    public static final int HEADER_SERVERS = 5;
    public static final int ITEM_FAVOURITES = 6;
    // public static final int ITEM_LAN = 7;
    public static final int ITEM_PUBLIC = 8;
    public static final int HEADER_GENERAL = 9;
    public static final int ITEM_SETTINGS = 10;
    public static final int ITEM_LOGOUT = 11;

    private static final int LOGO_TYPE = 0;
    private static final int HEADER_TYPE = 1;
    private static final int ITEM_TYPE = 2;

    public static class DrawerRow {
        int id;
        String title;

        private DrawerRow(int id, String title) {
            this.id = id;
            this.title = title;
        }
    }

    public static class DrawerHeader extends DrawerRow {

        public DrawerHeader(int id, String title) {
            super(id, title);
        }
    }

    public static class DrawerItem extends DrawerRow {
        int icon;

        public DrawerItem(int id, String title, int icon) {
            super(id, title);
            this.icon = icon;
        }
    }

    private final DrawerDataProvider mProvider;
    private final List<DrawerRow> mRows = new ArrayList<>();
    private OnItemClickListener mListener;

    public DrawerAdapter(Context context, DrawerDataProvider provider) {
        mProvider = provider;
        mRows.add(new DrawerHeader(HEADER_CONNECTED_SERVER, context.getString(R.string.drawer_not_connected)));
        mRows.add(new DrawerItem(ITEM_SERVER, context.getString(R.string.drawer_server),
                R.drawable.ic_action_channels));
        mRows.add(new DrawerItem(ITEM_PINNED_CHANNELS,
                context.getString(R.string.drawer_pinned), R.drawable.ic_action_comment));
        mRows.add(new DrawerItem(ITEM_INFO, context.getString(R.string.information),
                R.drawable.ic_action_info_dark));
        mRows.add(new DrawerHeader(HEADER_SERVERS, context.getString(R.string.drawer_header_servers)));
        mRows.add(new DrawerItem(ITEM_FAVOURITES, context.getString(R.string.drawer_favorites),
                R.drawable.ic_action_favourite_on));
        mRows.add(new DrawerHeader(HEADER_GENERAL, context.getString(R.string.general)));
        mRows.add(new DrawerItem(ITEM_SETTINGS, context.getString(R.string.action_settings),
                R.drawable.ic_action_settings));
        mRows.add(new DrawerItem(ITEM_LOGOUT, context.getString(R.string.logout_yes),
                R.drawable.ic_logout));
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        mListener = listener;
    }

    /** Re-evaluates connection-dependent rows (enabled state, connected server name). */
    public void refresh() {
        notifyItemRangeChanged(0, getItemCount());
    }

    public DrawerRow getItemWithId(int id) {
        for (DrawerRow row : mRows) {
            if (row.id == id)
                return row;
        }
        return null;
    }

    // Position 0 is the logo; rows follow.
    private DrawerRow rowAt(int position) {
        return mRows.get(position - 1);
    }

    private boolean isRowEnabled(DrawerRow row) {
        if (row instanceof DrawerItem) {
            switch (row.id) {
                case ITEM_SERVER:
                case ITEM_INFO:
                case ITEM_ACCESS_TOKENS:
                case ITEM_PINNED_CHANNELS:
                    return mProvider.isConnected();
                default:
                    return true;
            }
        }
        return false; // Headers are not clickable
    }

    @Override
    public int getItemCount() {
        return mRows.size() + 1;
    }

    @Override
    public int getItemViewType(int position) {
        if (position == 0)
            return LOGO_TYPE;
        return rowAt(position) instanceof DrawerHeader ? HEADER_TYPE : ITEM_TYPE;
    }

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        int layout = viewType == LOGO_TYPE ? R.layout.list_drawer_headerlogo
                : viewType == HEADER_TYPE ? R.layout.list_drawer_header
                : R.layout.list_drawer_item;
        return new RecyclerView.ViewHolder(inflater.inflate(layout, parent, false)) {
        };
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        View v = holder.itemView;
        int viewType = getItemViewType(position);
        if (viewType == LOGO_TYPE) {
            return;
        }

        DrawerRow row = rowAt(position);
        if (viewType == HEADER_TYPE) {
            TextView title = v.findViewById(R.id.drawer_header_title);
            if (row.id == HEADER_CONNECTED_SERVER && mProvider.isConnected()) {
                title.setText(mProvider.getConnectedServerName());
            } else {
                title.setText(row.title);
            }
            v.setOnClickListener(null);
            v.setClickable(false);
        } else {
            DrawerItem item = (DrawerItem) row;
            TextView title = v.findViewById(R.id.drawer_item_title);
            ImageView icon = v.findViewById(R.id.drawer_item_icon);
            title.setText(item.title);
            icon.setImageResource(item.icon);

            boolean enabled = isRowEnabled(row);

            // Set text and icon color+alpha based on enabled/disabled state
            int textColor = title.getTextColors().getDefaultColor();
            textColor &= 0x00FFFFFF; // Clear alpha bits
            textColor |= enabled ? 0xFF000000 : 0x55000000; // Set alpha bits depending on enabled state
            title.setTextColor(textColor);
            icon.setColorFilter(textColor, PorterDuff.Mode.MULTIPLY);

            v.setEnabled(enabled);
            v.setClickable(enabled);
            v.setOnClickListener(enabled ? view -> {
                if (mListener != null) mListener.onItemClick(item.id);
            } : null);
        }
    }
}
