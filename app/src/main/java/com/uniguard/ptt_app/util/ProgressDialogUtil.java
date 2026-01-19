package com.uniguard.ptt_app.util;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.ptt_app.R;

public class ProgressDialogUtil {

    private AlertDialog progressDialog;

    public ProgressDialogUtil(Context context) {
        MaterialAlertDialogBuilder builder =
                new MaterialAlertDialogBuilder(context);

        View dialogView = LayoutInflater.from(context)
                .inflate(R.layout.dialog_loading, null);

        builder.setView(dialogView);
        builder.setCancelable(false); // tidak bisa ditutup manual

        progressDialog = builder.create();
    }

    public void show() {
        if (progressDialog != null && !progressDialog.isShowing()) {
            progressDialog.show();
        }
    }

    public void dismiss() {
        if (progressDialog != null && progressDialog.isShowing()) {
            progressDialog.dismiss();
        }
    }
}
