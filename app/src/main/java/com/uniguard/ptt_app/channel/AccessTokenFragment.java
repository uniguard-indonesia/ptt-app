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

package com.uniguard.ptt_app.channel;

import android.content.Context;
import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.View.OnClickListener;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.TextView.OnEditorActionListener;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.db.DatabaseProvider;
import com.uniguard.ptt_app.util.HumlaServiceFragment;

public class AccessTokenFragment extends HumlaServiceFragment {
    private static final String TAG = AccessTokenFragment.class.getName();

    public interface AccessTokenListener {
        public void onAccessTokenAdded(long serverId, String token);

        public void onAccessTokenRemoved(long serverId, String token);
    }

    private List<String> mTokens;

    private RecyclerView mTokenList;
    private TokenAdapter mTokenAdapter;
    private EditText mTokenField;

    private DatabaseProvider mProvider;

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);

        mTokens = new ArrayList<String>(getAccessTokens());
        mTokenAdapter = new TokenAdapter();

        try {
            mProvider = (DatabaseProvider) context;
        } catch (ClassCastException e) {
            throw new ClassCastException(context.toString() + " must implement DatabaseProvider");
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_tokens, container, false);

        mTokenList = view.findViewById(R.id.tokenList);
        mTokenList.setLayoutManager(new LinearLayoutManager(requireContext()));
        mTokenList.setAdapter(mTokenAdapter);

        mTokenField = (EditText) view.findViewById(R.id.tokenField);
        mTokenField.setOnEditorActionListener(new OnEditorActionListener() {

            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    addToken();
                    return true;
                }
                return false;
            }
        });

        ImageButton addButton = (ImageButton) view.findViewById(R.id.tokenAddButton);
        addButton.setOnClickListener(new OnClickListener() {

            @Override
            public void onClick(View v) {
                addToken();
            }
        });

        return view;
    }

    private void addToken() {
        String tokenText = mTokenField.getText().toString().trim();

        if (tokenText.equals(""))
            return;

        mTokenField.setText("");

        Log.i(TAG, "Adding a token");

        mTokens.add(tokenText);
        mTokenAdapter.notifyItemInserted(mTokens.size() - 1);

        mTokenList.smoothScrollToPosition(mTokens.size() - 1);
        mProvider.getDatabase().addAccessToken(getServerId(), tokenText);
        if (getService() != null && getService().isConnected()) {
            getService().HumlaSession().sendAccessTokens(mTokens);
        }
    }

    private long getServerId() {
        return getArguments().getLong("server");
    }

    private List<String> getAccessTokens() {
        return getArguments().getStringArrayList("access_tokens");
    }

    private class TokenAdapter extends RecyclerView.Adapter<TokenAdapter.Holder> {

        class Holder extends RecyclerView.ViewHolder {
            final TextView title;
            final ImageButton deleteButton;

            Holder(View view) {
                super(view);
                title = view.findViewById(R.id.tokenItemTitle);
                deleteButton = view.findViewById(R.id.tokenItemDelete);
            }
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.token_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            final String token = mTokens.get(position);
            holder.title.setText(token);
            holder.deleteButton.setOnClickListener(v -> {
                int index = holder.getBindingAdapterPosition();
                if (index == RecyclerView.NO_POSITION) return;
                mTokens.remove(index);
                notifyItemRemoved(index);
                mProvider.getDatabase().removeAccessToken(getServerId(), token);
                if (getService() != null && getService().isConnected()) {
                    getService().HumlaSession().sendAccessTokens(mTokens);
                }
            });
        }

        @Override
        public int getItemCount() {
            return mTokens.size();
        }
    }

}
