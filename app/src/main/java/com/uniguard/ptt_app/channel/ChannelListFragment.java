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

import androidx.annotation.Nullable;
import androidx.lifecycle.Lifecycle;
import androidx.core.view.MenuProvider;
import android.graphics.PorterDuffColorFilter;
import androidx.core.content.ContextCompat;
import static android.content.Context.RECEIVER_NOT_EXPORTED;

import android.app.SearchManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.CursorWrapper;
import android.graphics.PorterDuff;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.RemoteException;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.view.ActionMode;
import androidx.appcompat.widget.SearchView;
import androidx.preference.PreferenceManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.SimpleItemAnimator;

import com.uniguard.humla.IHumlaService;
import android.widget.Toast;
import androidx.lifecycle.ViewModelProvider;

import com.uniguard.humla.IHumlaSession;
import com.uniguard.humla.model.WhisperTarget;
import com.uniguard.humla.util.VoiceTargetMode;
import com.uniguard.ptt_app.channel.viewmodel.MapsViewModel;
import com.uniguard.ptt_app.data.models.User;
import com.uniguard.humla.model.IChannel;
import com.uniguard.humla.model.IUser;
import com.uniguard.humla.util.HumlaDisconnectedException;
import com.uniguard.humla.util.HumlaException;
import com.uniguard.humla.util.HumlaObserver;
import com.uniguard.humla.util.IHumlaObserver;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.Settings;
import com.uniguard.ptt_app.db.DatabaseProvider;
import com.uniguard.ptt_app.util.HumlaServiceFragment;

public class ChannelListFragment extends HumlaServiceFragment
        implements OnChannelClickListener, OnUserClickListener, SharedPreferences.OnSharedPreferenceChangeListener {
    private static final String TAG = ChannelListFragment.class.getName();

    private IHumlaObserver mServiceObserver = new HumlaObserver() {
        @Override
        public void onDisconnected(HumlaException e) {
            mChannelView.setAdapter(null);
        }

        @Override
        public void onUserJoinedChannel(IUser user, IChannel newChannel, IChannel oldChannel) {
            mChannelListAdapter.updateChannels();

            if (getService() == null || !getService().isConnected()) {
                return;
            }

            int selfSession;
            try {
                selfSession = getService().HumlaSession().getSessionId();
            } catch (HumlaDisconnectedException | IllegalStateException e) {
                Log.d(TAG, "exception in onUserJoinedChannel: " + e);
                return;
            }

            if (user.getSession() == selfSession) {
                scrollToChannel(newChannel.getId());
            }
        }

        @Override
        public void onChannelAdded(IChannel channel) {
            mChannelListAdapter.updateChannels();
        }

        @Override
        public void onChannelRemoved(IChannel channel) {
            mChannelListAdapter.updateChannels();
        }

        @Override
        public void onChannelStateUpdated(IChannel channel) {
            mChannelListAdapter.updateChannels();
        }

        @Override
        public void onUserConnected(IUser user) {
            mChannelListAdapter.updateChannels();
        }

        @Override
        public void onUserRemoved(IUser user, String reason) {
            // If we are the user being removed, don't update the channel list.
            // We won't be in a synchronized state.
            if (getService() == null || !getService().isConnected()) {
                return;
            }

            mChannelListAdapter.updateChannels();
        }

        @Override
        public void onUserStateUpdated(IUser user) {
            mChannelListAdapter.updateUserStates(user, mChannelView);
            requireActivity().invalidateMenu(); // Update self mute/deafen state
        }

        @Override
        public void onUserTalkStateUpdated(IUser user) {
            mChannelListAdapter.updateUserStates(user, mChannelView);
        }

        @Override
        public void onVoiceTargetChanged(VoiceTargetMode mode) {
            if (mChannelListAdapter != null) {
                mChannelListAdapter.refreshWhisperTarget();
            }
            // The target was cancelled elsewhere (the panel's X): close the app bar as well.
            if (mActionMode != null && mTalkVoiceId >= 0 && getService() != null
                    && getService().isConnected()
                    && !isTalkTargetActive(getService().HumlaSession())) {
                mActionMode.finish();
            }
        }
    };

    private BroadcastReceiver mBluetoothReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (getActivity() != null)
                requireActivity().invalidateMenu(); // Update bluetooth menu item
        }
    };

    private RecyclerView mChannelView;
    private ChannelListAdapter mChannelListAdapter;
    private ChatTargetProvider mTargetProvider;
    private DatabaseProvider mDatabaseProvider;
    private ActionMode mActionMode;
    /** The voice target id this fragment registered for the tapped user or channel, or -1. */
    private int mTalkVoiceId = -1;
    /** Session of the tapped user, or -1. */
    private int mTalkUserSession = -1;
    /** Id of the tapped channel, or -1. */
    private int mTalkChannelId = -1;
    private Settings mSettings;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public void onAttach(@NonNull Context context) {
        super.onAttach(context);
        try {
            mTargetProvider = (ChatTargetProvider) getParentFragment();
        } catch (ClassCastException e) {
            throw new ClassCastException(getParentFragment().toString() + " must implement ChatTargetProvider");
        }
        try {
            mDatabaseProvider = (DatabaseProvider) getActivity();
        } catch (ClassCastException e) {
            throw new ClassCastException(getActivity().toString() + " must implement DatabaseProvider");
        }
        mSettings = Settings.getInstance(context);
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(context);
        preferences.registerOnSharedPreferenceChangeListener(this);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container,
            Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_channel_list, container, false);
        mChannelView = (RecyclerView) view.findViewById(R.id.channelUsers);
        if (mChannelView.getItemAnimator() instanceof SimpleItemAnimator) {
            // Rows are rebound in place when a user's state changes: no cross-fade flicker.
            ((SimpleItemAnimator) mChannelView.getItemAnimator()).setSupportsChangeAnimations(false);
        }
        mChannelView.setLayoutManager(new LinearLayoutManager(getActivity()));

        return view;
    }

    @Override
    public void onDestroyView() {
        // Registered in onViewCreated: balance it with the view, not with the attachment.
        requireActivity().unregisterReceiver(mBluetoothReceiver);
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        preferences.unregisterOnSharedPreferenceChangeListener(this);
    }

    @Override
    public IHumlaObserver getServiceObserver() {
        return mServiceObserver;
    }

    @Override
    public void onServiceBound(IHumlaService service) {
        try {
            if (mChannelListAdapter == null) {
                setupChannelList();
            } else {
                mChannelListAdapter.setService(service);
            }
        } catch (RemoteException e) {
            e.printStackTrace();
        }
    }

    private void onPrepareMenu(Menu menu) {

        MenuItem muteItem = menu.findItem(R.id.menu_mute_button);
        MenuItem deafenItem = menu.findItem(R.id.menu_deafen_button);

        if (getService() != null && getService().isConnected()) {
            IHumlaSession session = getService().HumlaSession();

            // Color the action bar icons to the primary text color of the theme, TODO move
            // this elsewhere
            int foregroundColor = getActivity().getTheme()
                    .obtainStyledAttributes(new int[] { com.google.android.material.R.attr.colorOnSurface }).getColor(0, -1);

            IUser self = session.getSessionUser();
            if (self != null) {
                muteItem.setIcon(
                        self.isSelfMuted() ? R.drawable.ic_action_microphone_muted : R.drawable.ic_action_microphone);
                deafenItem
                        .setIcon(self.isSelfDeafened() ? R.drawable.ic_action_audio_muted : R.drawable.ic_action_audio);
                muteItem.getIcon().mutate().setColorFilter(new PorterDuffColorFilter(foregroundColor, PorterDuff.Mode.MULTIPLY));
                deafenItem.getIcon().mutate().setColorFilter(new PorterDuffColorFilter(foregroundColor, PorterDuff.Mode.MULTIPLY));
            }

            MenuItem bluetoothItem = menu.findItem(R.id.menu_bluetooth);
            bluetoothItem.setChecked(session.usingBluetoothSco());
        }
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        registerForContextMenu(mChannelView);
        ContextCompat.registerReceiver(requireActivity(), mBluetoothReceiver,
                new IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED);
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                ChannelListFragment.this.onCreateMenu(menu, menuInflater);
            }

            @Override
            public void onPrepareMenu(@NonNull Menu menu) {
                ChannelListFragment.this.onPrepareMenu(menu);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                return ChannelListFragment.this.onMenuItemSelected(menuItem);
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);
    }

    private void onCreateMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.fragment_channel_list, menu);

        MenuItem searchItem = menu.findItem(R.id.menu_search);
        SearchManager searchManager = (SearchManager) getActivity().getSystemService(Context.SEARCH_SERVICE);

        final SearchView searchView = (SearchView) searchItem.getActionView();
        searchView.setSearchableInfo(searchManager.getSearchableInfo(getActivity().getComponentName()));
        searchView.setOnSuggestionListener(new SearchView.OnSuggestionListener() {
            @Override
            public boolean onSuggestionSelect(int i) {
                return false;
            }

            @Override
            public boolean onSuggestionClick(int i) {
                if (getService() == null || !getService().isConnected())
                    return false;
                CursorWrapper cursor = (CursorWrapper) searchView.getSuggestionsAdapter().getItem(i);
                int typeColumn = cursor.getColumnIndex(SearchManager.SUGGEST_COLUMN_INTENT_EXTRA_DATA);
                int dataIdColumn = cursor.getColumnIndex(SearchManager.SUGGEST_COLUMN_INTENT_DATA);
                String itemType = cursor.getString(typeColumn);
                int itemId = cursor.getInt(dataIdColumn);

                IHumlaSession session = getService().HumlaSession();
                if (ChannelSearchProvider.INTENT_DATA_CHANNEL.equals(itemType)) {
                    if (session.getSessionChannel().getId() != itemId) {
                        session.joinChannel(itemId);
                    } else {
                        scrollToChannel(itemId);
                    }
                    return true;
                } else if (ChannelSearchProvider.INTENT_DATA_USER.equals(itemType)) {
                    scrollToUser(itemId);
                    return true;
                }
                return false;
            }
        });
    }

    private boolean onMenuItemSelected(MenuItem item) {
        if (getService() == null || !getService().isConnected())
            return false;

        IHumlaSession session = getService().HumlaSession();
        int itemId = item.getItemId();
        if (itemId == R.id.menu_mute_button) {
            IUser self = session.getSessionUser();
            if (self != null) {
                boolean muted = !self.isSelfMuted();
                boolean deafened = self.isSelfDeafened();
                deafened &= muted; // Undeafen if mute is off
                session.setSelfMuteDeafState(muted, deafened);
            }

            requireActivity().invalidateMenu();
            return true;
        } else if (itemId == R.id.menu_deafen_button) {
            IUser self = session.getSessionUser();
            if (self != null) {
                boolean deafened = !self.isSelfDeafened();
                session.setSelfMuteDeafState(deafened, deafened);
            }

            requireActivity().invalidateMenu();
            return true;
        } else if (itemId == R.id.menu_search) {
            return false;
        } else if (itemId == R.id.menu_bluetooth) {
            item.setChecked(!item.isChecked());
            if (item.isChecked()) {
                session.enableBluetoothSco();
            } else {
                session.disableBluetoothSco();
            }
            return true;
        }

        return false;
    }

    private void setupChannelList() throws RemoteException {
        mChannelListAdapter = new ChannelListAdapter(getActivity(), getService(),
                mDatabaseProvider.getDatabase(), getChildFragmentManager(),
                isShowingPinnedChannels(), mSettings.shouldShowUserCount());
        mChannelListAdapter.setOnChannelClickListener(this);
        mChannelListAdapter.setOnUserClickListener(this);
        mChannelView.setAdapter(mChannelListAdapter);
    }

    /**
     * Scrolls to the passed channel.
     */
    public void scrollToChannel(int channelId) {
        int channelPosition = mChannelListAdapter.getChannelPosition(channelId);
        mChannelView.scrollToPosition(channelPosition);
    }

    /**
     * Scrolls to the passed user.
     */
    public void scrollToUser(int userId) {
        int userPosition = mChannelListAdapter.getUserPosition(userId);
        mChannelView.scrollToPosition(userPosition);
    }

    private boolean isShowingPinnedChannels() {
        return getArguments().getBoolean("pinned");
    }

    /**
     * Tapping a channel makes it the target: hold the talk button to speak to everyone in it
     * without joining, and what is typed in the chat goes to it. The app bar shows which channel;
     * closing it (or tapping the channel again) goes back. In your own channel there is nothing to
     * whisper, so only the chat target is set.
     */
    @Override
    public void onChannelClick(IChannel channel) {
        if (getService() == null || !getService().isConnected()) {
            return;
        }
        IHumlaSession session = getService().HumlaSession();
        ChatTargetProvider.ChatTarget chatTarget = mTargetProvider.getChatTarget();
        if (mActionMode != null && (mTalkChannelId == channel.getId()
                || (chatTarget != null && channel.equals(chatTarget.getChannel())))) {
            mActionMode.finish(); // second tap
            return;
        }
        if (mActionMode != null) {
            mActionMode.finish(); // the previous target; this also ends its whisper
        }
        IChannel own = null;
        try {
            own = session.getSessionChannel();
        } catch (IllegalStateException e) {
            Log.d(TAG, "exception in onChannelClick: " + e);
        }
        boolean talk = false;
        if (own == null || own.getId() != channel.getId()) {
            if (!startTalkTarget(session, new ShoutTarget(channel))) {
                return;
            }
            mTalkChannelId = channel.getId();
            talk = true;
        }
        startTargetActionMode(new ChatTargetProvider.ChatTarget(channel), talk);
    }

    /**
     * Tapping a user makes them the target: hold the talk button to speak to just them, even from
     * another channel, and what is typed in the chat goes to them. The app bar shows who it is, as
     * it does for a chat target; closing it (or tapping the user again) goes back to the channel.
     */
    @Override
    public void onUserClick(IUser user) {
        if (getService() == null || !getService().isConnected()) {
            return;
        }
        IHumlaSession session = getService().HumlaSession();
        if (user.getSession() == session.getSessionId()) {
            return; // talking to yourself makes no sense
        }
        if (mActionMode != null && mTalkUserSession == user.getSession()) {
            mActionMode.finish(); // second tap
            return;
        }
        if (mActionMode != null) {
            mActionMode.finish(); // the previous target; this also ends its whisper
        }
        if (!startTalkTarget(session, new WhisperTargetUser(user))) {
            return;
        }
        mTalkUserSession = user.getSession();
        startTargetActionMode(new ChatTargetProvider.ChatTarget(user), true);
    }

    /** Points the talk button at {@code target}. @return false if the server refused the target */
    private boolean startTalkTarget(IHumlaSession session, WhisperTarget target) {
        if (session.getVoiceTargetMode() == VoiceTargetMode.WHISPER) {
            byte old = session.getVoiceTargetId();
            session.setVoiceTargetId((byte) 0);
            session.unregisterWhisperTarget(old);
        }
        byte id = session.registerWhisperTarget(target);
        if (id <= 0) {
            Toast.makeText(requireContext(), R.string.shout_failed, Toast.LENGTH_LONG).show();
            return false;
        }
        mTalkVoiceId = id;
        session.setVoiceTargetId(id);
        return true;
    }

    /** Ends the talk target this fragment set, if the talk button still points at it. */
    private void stopTalkTarget() {
        int voiceId = mTalkVoiceId;
        mTalkVoiceId = -1;
        mTalkUserSession = -1;
        mTalkChannelId = -1;
        if (voiceId < 0 || getService() == null || !getService().isConnected()) {
            return;
        }
        IHumlaSession session = getService().HumlaSession();
        if (session.getVoiceTargetMode() == VoiceTargetMode.WHISPER && session.getVoiceTargetId() == voiceId) {
            session.setVoiceTargetId((byte) 0);
            session.unregisterWhisperTarget((byte) voiceId);
        }
    }

    private boolean isTalkTargetActive(IHumlaSession session) {
        return mTalkVoiceId >= 0 && session.getVoiceTargetMode() == VoiceTargetMode.WHISPER
                && session.getVoiceTargetId() == mTalkVoiceId;
    }

    /**
     * Shows the target in the app bar as the chat target; with {@code talk} it is also the talk
     * target, and closing the bar ends it.
     */
    private void startTargetActionMode(ChatTargetProvider.ChatTarget target, boolean talk) {
        ActionMode.Callback cb = new ChatTargetActionModeCallback(mTargetProvider, target) {
            @Override
            public boolean onCreateActionMode(ActionMode actionMode, Menu menu) {
                boolean created = super.onCreateActionMode(actionMode, menu);
                if (talk) {
                    actionMode.setSubtitle(R.string.talk_and_chat_target);
                }
                return created;
            }

            @Override
            public void onDestroyActionMode(ActionMode actionMode) {
                super.onDestroyActionMode(actionMode);
                mActionMode = null;
                if (talk) {
                    stopTalkTarget();
                }
            }
        };
        mActionMode = ((AppCompatActivity) getActivity()).startSupportActionMode(cb);
    }

    /** From the user's menu: highlights their position on the map and switches to the map page. */
    @Override
    public void onUserShowOnMap(IUser user) {
        MapsViewModel maps = new ViewModelProvider(requireActivity()).get(MapsViewModel.class);
        User located = maps.findUserByEmail(user.getName());
        if (located == null) {
            // Not known to the backend, or the positions are not loaded yet.
            Toast.makeText(requireContext(), R.string.maps_user_no_location, Toast.LENGTH_SHORT).show();
            return;
        }
        maps.selectUser(located.getId());
        if (getParentFragment() instanceof ChannelFragment) {
            ((ChannelFragment) getParentFragment()).showMapsPage();
        }
    }

    /** From the user's menu: pick them as the target of a private chat message only. */
    @Override
    public void onUserMessage(IUser user) {
        if (mActionMode != null) {
            mActionMode.finish();
        }
        startTargetActionMode(new ChatTargetProvider.ChatTarget(user), false);
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        if (Settings.PREF_SHOW_USER_COUNT.equals(key) && mChannelListAdapter != null) {
            mChannelListAdapter.setShowChannelUserCount(mSettings.shouldShowUserCount());
        }
    }
}
