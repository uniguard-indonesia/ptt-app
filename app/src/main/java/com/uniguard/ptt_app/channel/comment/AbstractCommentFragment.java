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

package com.uniguard.ptt_app.channel.comment;

import androidx.annotation.NonNull;
import android.content.Context;
import com.google.android.material.tabs.TabLayout;
import android.app.Activity;
import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.webkit.WebView;
import android.widget.EditText;

import androidx.fragment.app.DialogFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.uniguard.humla.IHumlaService;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.util.HumlaServiceProvider;

/**
 * Fragment to change your comment using basic WYSIWYG tools.
 * Created by andrew on 10/08/13.
 */
public abstract class AbstractCommentFragment extends DialogFragment {

    private TabLayout mTabs;
    private WebView mCommentView;
    private EditText mCommentEdit;
    private HumlaServiceProvider mProvider;
    private String mComment;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        mComment = getArguments().getString("comment");
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        try {
            mProvider = (HumlaServiceProvider) context;
        } catch (ClassCastException e) {
            throw new RuntimeException(context.getClass().getName() + " must implement HumlaServiceProvider!");
        }
    }

    @Override
    public Dialog onCreateDialog(Bundle savedInstanceState) {
        LayoutInflater inflater = LayoutInflater.from(getActivity());
        View view = inflater.inflate(R.layout.dialog_comment, null, false);

        mCommentView = (WebView) view.findViewById(R.id.comment_view);
        mCommentEdit = (EditText) view.findViewById(R.id.comment_edit);

        mTabs = view.findViewById(R.id.comment_tabs);
        final View viewPane = view.findViewById(R.id.comment_tab_view);
        final View editPane = view.findViewById(R.id.comment_tab_edit);

        if (mComment == null) {
            mCommentView.loadData("Loading...", null, null);
            requestComment(mProvider.getService());
        } else {
            loadComment(mComment);
        }

        mTabs.addTab(mTabs.newTab().setText(R.string.comment_view));
        mTabs.addTab(mTabs.newTab().setText(isEditing() ? R.string.comment_edit_source : R.string.comment_view_source));

        mTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                boolean editTab = tab.getPosition() == 1;
                viewPane.setVisibility(editTab ? View.GONE : View.VISIBLE);
                editPane.setVisibility(editTab ? View.VISIBLE : View.GONE);
                if (!editTab) {
                    // When switching back to view tab, update with user's HTML changes.
                    mCommentView.loadData(mCommentEdit.getText().toString(), "text/html", "UTF-8");
                } else if ("".equals(mCommentEdit.getText().toString())) {
                    // Load edittext content for the first time when the tab is selected, to improve
                    // performance with long messages.
                    mCommentEdit.setText(mComment);
                }
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });

        if (isEditing()) {
            TabLayout.Tab edit = mTabs.getTabAt(1);
            if (edit != null) edit.select();
        }

        if (isEditing()) {
            return new MaterialAlertDialogBuilder(requireActivity())
                    .setView(view)
                    .setNegativeButton(R.string.close, null)
                    .setPositiveButton(R.string.save, (dialog, which) ->
                            editComment(mProvider.getService(), mCommentEdit.getText().toString()))
                    .create();
        } else {
            return new MaterialAlertDialogBuilder(requireActivity())
                    .setView(view)
                    .setNegativeButton(R.string.close, null)
                    .create();

        }
    }

    protected void loadComment(String comment) {
        if (mCommentView == null)
            return;
        mCommentView.loadData(comment, "text/html", "UTF-8");
        mComment = comment;
    }

    public boolean isEditing() {
        return getArguments().getBoolean("editing");
    }

    /**
     * Requests a comment from the service. Will not be called if we already have a
     * comment provided.
     * This method is expected to set a callback that will call
     * {@link com.uniguard.ptt_app.channel.comment.AbstractCommentFragment#loadComment(String comment)}.
     * 
     * @param service The bound Humla service to use for remote calls.
     */
    public abstract void requestComment(IHumlaService service);

    /**
     * Asks the service to replace the comment.
     * 
     * @param service The bound Humla service to use for remote calls.
     * @param comment The comment the user has defined.
     */
    public abstract void editComment(IHumlaService service, String comment);
}
