package com.uniguard.ptt_app.app;

import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.humla.IHumlaService;
import com.uniguard.humla.model.Server;
import com.uniguard.humla.protobuf.Mumble;
import com.uniguard.humla.util.HumlaException;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.Settings;

/**
 * The dialogs that follow the connection state of the Mumble service: "connecting..." while a
 * connection is being made and the error / reconnect / wrong-password dialog when it is lost.
 * Owned by {@link MumlaActivity}.
 */
class ConnectionStateDialogs {
    private final MumlaActivity mActivity;
    private final Settings mSettings;
    private AlertDialog mConnectingDialog;
    private AlertDialog mErrorDialog;

    ConnectionStateDialogs(MumlaActivity activity, Settings settings) {
        mActivity = activity;
        mSettings = settings;
    }

    /** Dismisses whatever is showing, e.g. when the activity pauses. */
    void dismiss() {
        if (mErrorDialog != null)
            mErrorDialog.dismiss();
        if (mConnectingDialog != null)
            mConnectingDialog.dismiss();
    }

    /**
     * Shows the dialog that matches the service's current connection state, replacing any
     * previous one. Catches up if the activity was not bound when the state changed.
     */
        void update(IHumlaService service) {
        if (mConnectingDialog != null)
            mConnectingDialog.dismiss();
        if (mErrorDialog != null)
            mErrorDialog.dismiss();

        switch (mActivity.getService().getConnectionState()) {
            case CONNECTING:
                Server server = service.getTargetServer();
                // SRV lookup is done later, so we no longer show the port in the connection
                // progress dialog (and only the configured hostname)
                mConnectingDialog = new MaterialAlertDialogBuilder(mActivity)
                        .setTitle(mActivity.getString(R.string.connecting_to_server, server.getHost()) + (mSettings.isTorEnabled() ? " (Tor)" : ""))
                        .setView(R.layout.dialog_progress)
                        .setCancelable(true)
                        .setOnCancelListener(dialog -> {
                            mActivity.getService().disconnect();
                            Toast.makeText(mActivity, R.string.cancelled,
                                    Toast.LENGTH_SHORT).show();
                        })
                        .create();
                mConnectingDialog.show();
                break;
            case CONNECTION_LOST:
                // Only bother the user if the error hasn't already been shown.
                if (mActivity.getService() != null && !mActivity.getService().isErrorShown()) {
                    // TODO? bail out if service gone -- it is happening!
                    if (mActivity.getService() == null) {
                        break;
                    }
                    MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(mActivity);
                    builder.setTitle(mActivity.getString(R.string.connectionRefused) + (mSettings.isTorEnabled() ? " (Tor)" : ""));
                    HumlaException error = mActivity.getService().getConnectionError();
                    if (error != null && mActivity.getService().isReconnecting()) {
                        builder.setMessage(error.getMessage() + "\n\n"
                                + mActivity.getString(R.string.attempting_reconnect,
                                error.getCause() != null ? error.getCause().getMessage() : "unknown"));
                        builder.setPositiveButton(R.string.cancel_reconnect, (dialog, which) -> {
                            if (mActivity.getService() != null) {
                                mActivity.getService().cancelReconnect();
                                mActivity.getService().markErrorShown();
                            }
                        });
                    } else if (error != null &&
                            error.getReason() == HumlaException.HumlaDisconnectReason.REJECT &&
                            (error.getReject().getType() == Mumble.Reject.RejectType.WrongUserPW ||
                                    error.getReject().getType() == Mumble.Reject.RejectType.WrongServerPW)) {
                        final EditText passwordField = new EditText(mActivity);
                        passwordField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
                        passwordField.setHint(R.string.password);
                        builder.setTitle(R.string.invalid_password);
                        builder.setMessage(error.getMessage());
                        builder.setView(passwordField);
                        builder.setPositiveButton(R.string.reconnect, (dialog, which) -> {
                            Server server1 = mActivity.getService().getTargetServer();
                            if (server1 == null) {
                                return;
                            }
                            String password = passwordField.getText().toString();
                            server1.setPassword(password);
                            if (server1.isSaved()) {
                                mActivity.getDatabase().updateServer(server1);
                            }
                            mActivity.connectToServer(server1);
                        });
                        builder.setNegativeButton(android.R.string.cancel, (dialog, which) -> {
                            if (mActivity.getService() != null) {
                                mActivity.getService().markErrorShown();
                            }
                        });
                    } else {
                        String msg = error != null ? error.getMessage() : mActivity.getString(R.string.unknown);
                        builder.setMessage(msg);
                        builder.setPositiveButton(android.R.string.ok, (dialog, which) -> {
                            if (mActivity.getService() != null) {
                                mActivity.getService().markErrorShown();
                            }
                        });
                    }
                    builder.setCancelable(false);
                    mErrorDialog = builder.show();
                }
                break;

        }
    }
}
