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

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import androidx.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.AdapterView.OnItemClickListener;
import android.widget.GridView;
import android.widget.Toast;

import androidx.fragment.app.Fragment;

import java.util.List;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.humla.model.Server;
import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.ServerApi;
import com.uniguard.ptt_app.db.DatabaseCertificate;
import com.uniguard.ptt_app.db.DatabaseProvider;
import com.uniguard.ptt_app.db.MumlaDatabase;
import com.uniguard.ptt_app.db.MumlaSQLiteDatabase;
import com.uniguard.ptt_app.db.PublicServer;
import com.uniguard.ptt_app.repository.ServerRepository;
import com.uniguard.ptt_app.util.DownloadCertificateTask;
import com.uniguard.ptt_app.util.ProgressDialogUtil;
import com.uniguard.ptt_app.util.SaveCertificateDownload;

/**
 * Displays a list of servers, and allows the user to connect and edit them.
 * 
 * @author morlunk
 *
 */
public class FavouriteServerListFragment extends Fragment
        implements OnItemClickListener, FavouriteServerAdapter.FavouriteServerAdapterMenuListener {

    private ServerConnectHandler mConnectHandler;
    private DatabaseProvider mDatabaseProvider;
    private GridView mServerGrid;
    private ServerAdapter<Server> mServerAdapter;
    private ServerRepository serverRepository;
    private MumlaDatabase mDatabase;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setHasOptionsMenu(true);
    }

    @Override
    public void onAttach(Activity activity) {
        super.onAttach(activity);

        try {
            mConnectHandler = (ServerConnectHandler) activity;
            mDatabaseProvider = (DatabaseProvider) activity;
        } catch (ClassCastException e) {
            throw new ClassCastException(activity.toString() + " must implement ServerConnectHandler!");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_server_list, container, false);
        mServerGrid = (GridView) view.findViewById(R.id.server_list_grid);
        mServerGrid.setOnItemClickListener(this);
        mServerGrid.setEmptyView(view.findViewById(R.id.server_list_grid_empty));

        serverRepository = new ServerRepository();
        mDatabase = new MumlaSQLiteDatabase(getContext());
        mDatabase.open();

        registerForContextMenu(mServerGrid);
        return view;
    }

    @Override
    public void onCreateOptionsMenu(Menu menu, MenuInflater inflater) {
        super.onCreateOptionsMenu(menu, inflater);
        inflater.inflate(R.menu.fragment_server_list, menu);
    }

    @Override
    public void onResume() {
        super.onResume();
        updateServers();
    }

    @Override
    public void onDestroy() {
        mDatabase.close();
        super.onDestroy();
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int itemId = item.getItemId();
        if (itemId == R.id.menu_add_server_item) {
            addServer();
            return true;
        } else if (itemId == R.id.menu_refresh_servers) {
            refreshServers();
            return true;
        } else if (itemId == R.id.menu_redownload_certificate) {
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.redownload_certificate)
                    .setMessage(R.string.redownload_certificate_confirm)
                    .setPositiveButton(android.R.string.ok, (d, w) -> redownloadCertificate())
                    .setNegativeButton(android.R.string.cancel, null)
                    .show();
            return true;
        }
//        else if (itemId == R.id.menu_quick_connect) {
//            ServerEditFragment
//                    .createServerEditDialog(getActivity(), null, ServerEditFragment.Action.CONNECT_ACTION, true)
//                    .show(getFragmentManager(), "serverInfo");
//            return true;
//        }
        return super.onOptionsItemSelected(item);
    }

    private void redownloadCertificate() {
        final Activity activity = getActivity();
        if (activity == null) return;
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(activity);
        final String token = preferences.getString(Constants.PREF_TOKEN, null);
        String name = preferences.getString(Constants.PREF_NAME, "certificate");
        if (token == null) {
            Toast.makeText(activity, "Unauthorized: Token is missing", Toast.LENGTH_SHORT).show();
            return;
        }
        final String fileName = name.replace(" ", "-") + ".p12";
        final String url = Constants.API_URL + "auth/certificate/download";

        final ProgressDialogUtil progressDialog = new ProgressDialogUtil(activity);
        progressDialog.show();

        // The download and save tasks block until finished, so keep them off the main thread.
        new Thread(() -> new DownloadCertificateTask(activity, fileName,
                new DownloadCertificateTask.DownloadListener() {
                    @Override
                    public void onDownloadComplete(String filePath) {
                        // Only replace the old certificate once the new one is downloaded.
                        for (DatabaseCertificate certificate : mDatabase.getCertificates()) {
                            mDatabase.removeCertificate(certificate.getId());
                        }
                        new SaveCertificateDownload(activity, filePath).save();
                        activity.runOnUiThread(() -> {
                            progressDialog.dismiss();
                            Toast.makeText(activity, "Certificate downloaded successfully", Toast.LENGTH_SHORT).show();
                        });
                    }

                    @Override
                    public void onDownloadFailed() {
                        activity.runOnUiThread(() -> {
                            progressDialog.dismiss();
                            Toast.makeText(activity, "Failed to download certificate", Toast.LENGTH_LONG).show();
                        });
                    }
                }).execute(url, token)).start();
    }

    private void refreshServers() {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        String token = preferences.getString(Constants.PREF_TOKEN, null);
        String email = preferences.getString(Constants.PREF_EMAIL, "");

        if (token == null) {
            Toast.makeText(getActivity(), "Unauthorized: Token is missing", Toast.LENGTH_SHORT).show();
            return;
        }

        final ProgressDialogUtil progressDialog = new ProgressDialogUtil(getActivity());
        progressDialog.show();

        serverRepository.getServers(token, new ServerRepository.GetServerCallback() {
            @Override
            public void onSuccess(List<ServerApi> apiServers) {
                progressDialog.dismiss();
                if (apiServers == null) {
                    apiServers = new java.util.ArrayList<>();
                }

                // Clear existing servers from database
                List<Server> currentServers = mDatabase.getServers();
                for (Server server : currentServers) {
                    mDatabase.removeServer(server);
                }

                // Add refreshed servers
                for (ServerApi serverApi : apiServers) {
                    if (validate(serverApi)) {
                        Server server = new Server(
                                serverApi.getServer().getId(),
                                serverApi.getServer().getName(),
                                serverApi.getServer().getHost(),
                                serverApi.getServer().getPort(),
                                email,
                                serverApi.getServer().getPassword()
                        );
                        mDatabase.addServer(server);
                    }
                }

                // Refresh UI
                updateServers();
                Toast.makeText(getActivity(), "Servers refreshed successfully", Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(Throwable t) {
                progressDialog.dismiss();
                Toast.makeText(getActivity(), "Failed to refresh servers: " + t.getMessage(), Toast.LENGTH_LONG).show();
            }
        });
    }

    private boolean validate(ServerApi serverApi) {
        String valueOf = String.valueOf(serverApi.getServer().getPort());
        if (serverApi.getServer().getHost().isEmpty()) {
            return false;
        }
        try {
            int parseInt = Integer.parseInt(valueOf);
            if (parseInt < 1 || parseInt > 65535) {
                return false;
            }
        } catch (NumberFormatException unused) {
        }
        return true;
    }

    public void addServer() {
        ServerEditFragment.createServerEditDialog(getActivity(), null, ServerEditFragment.Action.ADD_ACTION, false)
                .show(getFragmentManager(), "serverInfo");
    }

    public void editServer(Server server) {
        ServerEditFragment.createServerEditDialog(getActivity(), server, ServerEditFragment.Action.EDIT_ACTION, false)
                .show(getFragmentManager(), "serverInfo");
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
        mServerGrid.setAdapter(mServerAdapter);
    }

    public List<Server> getServers() {
        List<Server> servers = mDatabaseProvider.getDatabase().getServers();
        return servers;
    }

    @Override
    public void onItemClick(AdapterView<?> arg0, View arg1, int arg2, long arg3) {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        String token = preferences.getString(Constants.PREF_TOKEN, null);

        serverRepository.getServers(token, new ServerRepository.GetServerCallback() {
            @Override
            public void onSuccess(List<ServerApi> response) {
                mConnectHandler.connectToServer(mServerAdapter.getItem(arg2));
            }

            @Override
            public void onError(Throwable t) {
                if (t instanceof ServerRepository.UnauthorizedException) {
                    // Handled globally by AuthInterceptor.
                } else {
                    android.util.Log.e("FavouriteServerList", "Failed to refresh servers on item click (network/timeout): " + t.getMessage());
                    mConnectHandler.connectToServer(mServerAdapter.getItem(arg2));
                }
            }
        });

    }

    public static interface ServerConnectHandler {
        public void connectToServer(Server server);

        public void connectToPublicServer(PublicServer server);
    }
}
