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

import androidx.annotation.Nullable;
import androidx.lifecycle.Lifecycle;
import androidx.core.view.MenuProvider;
import androidx.annotation.NonNull;
import android.content.Context;
import com.uniguard.ptt_app.servers.viewmodel.ServerListViewModel;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;
import androidx.lifecycle.ViewModelProvider;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.List;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.db.DatabaseProvider;
import com.uniguard.ptt_app.db.PublicServer;
import com.uniguard.ptt_app.util.GridColumns;
import com.uniguard.ptt_app.util.Event;

/**
 * Displays a list of servers, and allows the user to connect and edit them.
 * 
 * @author morlunk
 *
 */
public class FavouriteServerListFragment extends Fragment
        implements FavouriteServerAdapter.FavouriteServerAdapterMenuListener {

    private ServerConnectHandler mConnectHandler;
    private DatabaseProvider mDatabaseProvider;
    private RecyclerView mServerGrid;
    private View mEmptyView;
    private ServerAdapter<Server> mServerAdapter;
    private SwipeRefreshLayout mSwipeRefresh;
    private ServerListViewModel mViewModel;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mViewModel = new ViewModelProvider(this).get(ServerListViewModel.class);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        try {
            mConnectHandler = (ServerConnectHandler) context;
            mDatabaseProvider = (DatabaseProvider) context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString() + " must implement ServerConnectHandler!");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_server_list, container, false);
        mServerGrid = view.findViewById(R.id.server_list_grid);
        GridColumns.apply(mServerGrid, 320);
        mEmptyView = view.findViewById(R.id.server_list_grid_empty);

        mSwipeRefresh = view.findViewById(R.id.server_list_swipe_refresh);
        mSwipeRefresh.setOnRefreshListener(mViewModel::refreshServers);
        // The only direct child is a FrameLayout; ask the grid whether it can still scroll up.
        mSwipeRefresh.setOnChildScrollUpCallback((parent, child) ->
                mServerGrid.getVisibility() == View.VISIBLE && mServerGrid.canScrollVertically(-1));
        view.findViewById(R.id.server_list_empty_refresh)
                .setOnClickListener(v -> mViewModel.refreshServers());

        mViewModel.isLoading().observe(getViewLifecycleOwner(), loading -> mSwipeRefresh.setRefreshing(loading));
        mViewModel.getMessage().observe(getViewLifecycleOwner(), event -> {
            String text = event == null ? null : event.consume();
            if (text != null) {
                Toast.makeText(requireContext(), text, Toast.LENGTH_LONG).show();
            }
        });
        mViewModel.getServersChanged().observe(getViewLifecycleOwner(), event -> {
            if (event != null && event.consume() != null) {
                updateServers();
            }
        });

        return view;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                FavouriteServerListFragment.this.onCreateMenu(menu, menuInflater);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                return FavouriteServerListFragment.this.onMenuItemSelected(menuItem);
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void onCreateMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.fragment_server_list, menu);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateServers();
    }

    private boolean onMenuItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.menu_add_server_item) {
            addServer();
            return true;
        } else if (itemId == R.id.menu_refresh_servers) {
            mViewModel.refreshServers();
            return true;
        } else if (itemId == R.id.menu_redownload_certificate) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.redownload_certificate)
                    .setMessage(R.string.redownload_certificate_confirm)
                    .setPositiveButton(android.R.string.ok, (d, w) -> mViewModel.redownloadCertificate())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        }
//        else if (itemId == R.id.menu_quick_connect) {
//            ServerEditFragment
//                    .createServerEditDialog(getActivity(), null, ServerEditFragment.Action.CONNECT_ACTION, true)
//                    .show(getParentFragmentManager(), "serverInfo");
//            return true;
//        }
        return false;
    }

    public void addServer() {
        ServerEditFragment.createServerEditDialog(getActivity(), null, ServerEditFragment.Action.ADD_ACTION, false)
                .show(getParentFragmentManager(), "serverInfo");
    }

    public void editServer(Server server) {
        ServerEditFragment.createServerEditDialog(getActivity(), server, ServerEditFragment.Action.EDIT_ACTION, false)
                .show(getParentFragmentManager(), "serverInfo");
    }

    public void shareServer(Server server) {
        // Build Mumble server URL
        String serverUrl = "mumble://" + server.getHost()
                + (server.getPort() == 0 ? "" : ":" + server.getPort()) + "/";

        Intent intent = new Intent();
        intent.setAction(Intent.ACTION_SEND);
        intent.putExtra(Intent.EXTRA_TEXT, getString(R.string.shareMessage, serverUrl));
        intent.setType("text/plain");
        startActivity(intent);
    }

    public void deleteServer(final Server server) {
        new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.confirm_delete_server)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    mDatabaseProvider.getDatabase().removeServer(server);
                    mServerAdapter.remove(server);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();

    }

    public void updateServers() {
        List<Server> servers = getServers();
        mServerAdapter = new FavouriteServerAdapter(getActivity(), servers, this);
        mServerAdapter.setOnServerClickListener(server -> mConnectHandler.connectToServer(server));
        mServerAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
            @Override
            public void onChanged() {
                updateEmptyState();
            }

            @Override
            public void onItemRangeInserted(int positionStart, int itemCount) {
                updateEmptyState();
            }

            @Override
            public void onItemRangeRemoved(int positionStart, int itemCount) {
                updateEmptyState();
            }
        });
        mServerGrid.setAdapter(mServerAdapter);
        updateEmptyState();
    }

    /** Shows the empty-state message (with a refresh button) instead of the list when there are no servers. */
    private void updateEmptyState() {
        boolean empty = mServerAdapter == null || mServerAdapter.getCount() == 0;
        mServerGrid.setVisibility(empty ? View.GONE : View.VISIBLE);
        mEmptyView.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    public List<Server> getServers() {
        List<Server> servers = mDatabaseProvider.getDatabase().getServers();
        return servers;
    }

    public static interface ServerConnectHandler {
        public void connectToServer(Server server);

        public void connectToPublicServer(PublicServer server);
    }
}
