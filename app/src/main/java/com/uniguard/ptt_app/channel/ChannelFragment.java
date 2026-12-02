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

import android.annotation.SuppressLint;
import androidx.lifecycle.Lifecycle;
import androidx.core.view.MenuProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.preference.PreferenceManager;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;

import com.uniguard.humla.HumlaService;
import com.uniguard.humla.IHumlaService;
import com.uniguard.humla.IHumlaSession;
import com.uniguard.humla.model.IUser;
import com.uniguard.humla.model.WhisperTarget;
import com.uniguard.humla.util.HumlaDisconnectedException;
import com.uniguard.humla.util.HumlaObserver;
import com.uniguard.humla.util.IHumlaObserver;
import com.uniguard.humla.util.VoiceTargetMode;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.Settings;
import com.uniguard.ptt_app.util.HumlaServiceFragment;
import com.uniguard.ptt_app.location.MockLocationMonitor;


/**
 * Class to encapsulate both a ChannelListFragment and ChannelChatFragment.
 * Created by andrew on 02/08/13.
 */
public class ChannelFragment extends HumlaServiceFragment
        implements SharedPreferences.OnSharedPreferenceChangeListener, ChatTargetProvider {
    private static final String TAG = ChannelFragment.class.getName();

    private ViewPager2 mViewPager;
    private TabLayout mTabs;
    private Button mTalkButton;
    private View mTalkView;

    private View mTargetPanel;
    private ImageView mTargetPanelCancel;
    private TextView mTargetPanelText;

    private ChatTarget mChatTarget;

    /**
     * Chat target listeners, notified when the chat target is changed.
     */
    private final List<OnChatTargetSelectedListener> mChatTargetListeners = new ArrayList<OnChatTargetSelectedListener>();

    /**
     * True iff the talk button has been hidden (e.g. when muted)
     */
    private boolean mTalkButtonHidden;

    private MockLocationMonitor mMockMonitor;
    private View mMockedPanel;

    private SharedPreferences preferences;

    private final HumlaObserver mObserver = new HumlaObserver() {
        @Override
        public void onUserTalkStateUpdated(IUser user) {
            if (getService() == null || !getService().isConnected()) {
                return;
            }
            int selfSession;
            try {
                selfSession = getService().HumlaSession().getSessionId();
            } catch (HumlaDisconnectedException | IllegalStateException e) {
                Log.d(TAG, "exception in onUserTalkStateUpdated: " + e);
                return;
            }
            if (user != null && user.getSession() == selfSession) {
                // Manually set button selection colour when we receive a talk state update.
                // This allows representation of talk state when using hot corners and PTT
                // toggle.
                switch (user.getTalkState()) {
                    case TALKING:
                    case SHOUTING:
                    case WHISPERING:
                        mTalkButton.setPressed(true);
                        break;
                    case PASSIVE:
                        mTalkButton.setPressed(false);
                        break;
                }
            }
        }

        @Override
        public void onUserStateUpdated(IUser user) {
            if (getService() == null || !getService().isConnected()) {
                return;
            }
            int selfSession;
            try {
                selfSession = getService().HumlaSession().getSessionId();
            } catch (IllegalStateException e) {
                Log.d(TAG, "exception in onUserStateUpdated: " + e);
                return;
            }
            if (user != null && user.getSession() == selfSession) {
                configureInput();
            }
        }

        @Override
        public void onVoiceTargetChanged(VoiceTargetMode mode) {
            configureTargetPanel();
        }
    };

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_channel, container, false);
        mViewPager = view.findViewById(R.id.channel_view_pager);
        mTabs = view.findViewById(R.id.channel_tabs);

        preferences = PreferenceManager.getDefaultSharedPreferences(getContext());
        mTalkView = view.findViewById(R.id.pushtotalk_view);
        mTalkButton = view.findViewById(R.id.pushtotalk);

        mMockedPanel = view.findViewById(R.id.mocked_panel_alert);

        mMockMonitor = new MockLocationMonitor(requireContext());
        mMockMonitor.isMocked().observe(getViewLifecycleOwner(), mocked -> {
            if (mMockedPanel != null) {
                mMockedPanel.setVisibility(mocked ? View.VISIBLE : View.GONE);
            }
            mTalkButton.setEnabled(!mocked);
        });
        mMockMonitor.start();

        setupTalkButton();

        mTargetPanel = view.findViewById(R.id.target_panel);
        mTargetPanelCancel = view.findViewById(R.id.target_panel_cancel);
        mTargetPanelCancel.setOnClickListener(v -> {
            if (getService() == null || !getService().isConnected())
                return;

            IHumlaSession session = getService().HumlaSession();
            if (session.getVoiceTargetMode() == VoiceTargetMode.WHISPER) {
                byte target = session.getVoiceTargetId();
                session.setVoiceTargetId((byte) 0);
                session.unregisterWhisperTarget(target);
            }
        });
        mTargetPanelText = view.findViewById(R.id.target_panel_warning);
        configureInput();
        hideTabsWhileTyping(view);
        return view;
    }

    /** On a tiny screen the keyboard leaves no room for the tabs, so hide them while typing. */
    private void hideTabsWhileTyping(View root) {
        float heightDp = getResources().getDisplayMetrics().heightPixels
                / getResources().getDisplayMetrics().density;
        if (heightDp >= 480) return;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            boolean typing = insets.isVisible(WindowInsetsCompat.Type.ime());
            mTabs.setVisibility(typing ? View.GONE : View.VISIBLE);
            return insets;
        });
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        requireActivity().addMenuProvider(new MenuProvider() {
            @Override
            public void onCreateMenu(@NonNull Menu menu, @NonNull MenuInflater menuInflater) {
                ChannelFragment.this.onCreateMenu(menu, menuInflater);
            }

            @Override
            public boolean onMenuItemSelected(@NonNull MenuItem menuItem) {
                return ChannelFragment.this.onMenuItemSelected(menuItem);
            }
        }, getViewLifecycleOwner(), Lifecycle.State.RESUMED);

        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        preferences.registerOnSharedPreferenceChangeListener(this);

        if (mViewPager != null) { // Phone
            mViewPager.setAdapter(new ChannelPagerAdapter());
            mViewPager.setOffscreenPageLimit(2); // keep all three pages alive, like before
            // Pages change only by tapping a tab; swiping would fight with the map and the chat.
            mViewPager.setUserInputEnabled(false);
            new TabLayoutMediator(mTabs, mViewPager, true, false,
                    (tab, position) -> tab.setText(pageTitle(position))).attach();
        } else { // Tablet
            ChannelListFragment listFragment = new ChannelListFragment();
            Bundle listArgs = new Bundle();
            listArgs.putBoolean("pinned", isShowingPinnedChannels());
            listFragment.setArguments(listArgs);
            ChannelChatFragment chatFragment = new ChannelChatFragment();
            ChannelMapsFragment mapsFragment = new ChannelMapsFragment();

            getChildFragmentManager().beginTransaction()
                    .replace(R.id.list_fragment, listFragment)
                    .replace(R.id.chat_fragment, chatFragment)
                    .replace(R.id.map_fragment, mapsFragment)
                    .commit();
        }
    }

    private void onCreateMenu(Menu menu, MenuInflater inflater) {
        inflater.inflate(R.menu.channel_menu, menu);
    }

    private boolean onMenuItemSelected(MenuItem item) {
        Settings settings = Settings.getInstance(getActivity());
        int itemId = item.getItemId();
        if (itemId == R.id.menu_input_voice) {
            settings.setInputMethod(Settings.ARRAY_INPUT_METHOD_VOICE);
            return true;
        } else if (itemId == R.id.menu_input_ptt) {
            settings.setInputMethod(Settings.ARRAY_INPUT_METHOD_PTT);
            return true;
        } else if (itemId == R.id.menu_input_continuous) {
            settings.setInputMethod(Settings.ARRAY_INPUT_METHOD_CONTINUOUS);
            return true;
        }
        return false;
    }

    /**
     * Push-to-talk: talking starts when the button goes down and stops when it comes up. The
     * button is a press-and-hold control, so the touch listener (not a click listener) drives it;
     * ACTION_UP still calls performClick so accessibility services see the press.
     */
    @SuppressLint("ClickableViewAccessibility")
    private void setupTalkButton() {
        mTalkButton.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    if (getService() != null && !isMocked()) {
                        getService().onTalkKeyDown();
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (getService() != null && !isMocked()) {
                        getService().onTalkKeyUp();
                    }
                    v.performClick(); // lets accessibility services see the press as a click
                    break;
            }
            return true;
        });
    }

    private boolean isMocked() {
        return mMockMonitor != null && Boolean.TRUE.equals(mMockMonitor.isMocked().getValue());
    }

    @Override
    public void onDestroyView() {
        // Stop watching GPS: the monitor would otherwise keep the GPS on.
        if (mMockMonitor != null) {
            mMockMonitor.stop();
            mMockMonitor = null;
        }
        super.onDestroyView();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (getService() != null && getService().isConnected() &&
                !Settings.getInstance(getActivity()).isPushToTalkToggle()) {
            // XXX: This ensures that push to talk is disabled when we pause.
            // We don't want to leave the talk state active if the fragment is paused while
            // pressed.
            getService().HumlaSession().setTalkingState(false);
        }
    }

    @Override
    public void onDestroy() {
        SharedPreferences preferences = PreferenceManager.getDefaultSharedPreferences(getActivity());
        preferences.unregisterOnSharedPreferenceChangeListener(this);
        super.onDestroy();
    }

    @Override
    public IHumlaObserver getServiceObserver() {
        return mObserver;
    }

    @Override
    public void onServiceBound(IHumlaService service) {
        super.onServiceBound(service);
        if (service.getConnectionState() == HumlaService.ConnectionState.CONNECTED) {
            configureTargetPanel();
            configureInput();
        }
    }

    private void configureTargetPanel() {
        if (getService() == null || !getService().isConnected()) {
            return;
        }

        IHumlaSession session = getService().HumlaSession();
        VoiceTargetMode mode = session.getVoiceTargetMode();
        if (mode == VoiceTargetMode.WHISPER) {
            WhisperTarget target = session.getWhisperTarget();
            mTargetPanel.setVisibility(View.VISIBLE);
            mTargetPanelText.setText(target instanceof WhisperTargetUser
                    ? getString(R.string.whisper_user_target, target.getName())
                    : getString(R.string.shout_target, target.getName()));
        } else {
            mTargetPanel.setVisibility(View.GONE);
        }
    }

    /**
     * @return true if the channel fragment is set to display only the user's pinned
     * channels.
     */
    private boolean isShowingPinnedChannels() {
        return getArguments() != null &&
                getArguments().getBoolean("pinned");
    }

    /**
     * Configures the fragment in accordance with the user's interface preferences.
     */
    private void configureInput() {
        Settings settings = Settings.getInstance(getActivity());

        ViewGroup.LayoutParams params = mTalkView.getLayoutParams();
        params.height = settings.getPTTButtonHeight();
        mTalkButton.setLayoutParams(params);

        boolean muted = false;
        if (getService() != null && getService().isConnected()) {
            IUser self = null;
            try {
                self = getService().HumlaSession().getSessionUser();
            } catch (HumlaDisconnectedException | IllegalStateException e) {
                Log.d(TAG, "exception in configureInput: " + e);
            }
            muted = self == null || self.isMuted() || self.isSuppressed() || self.isSelfMuted();
        }
        boolean showPttButton = !muted &&
                settings.isPushToTalkButtonShown() &&
                settings.getInputMethod().equals(Settings.ARRAY_INPUT_METHOD_PTT);
        setTalkButtonHidden(!showPttButton);
    }

    private void setTalkButtonHidden(final boolean hidden) {
        mTalkView.setVisibility(hidden ? View.GONE : View.VISIBLE);
        mTalkButtonHidden = hidden;
    }

    @Override
    public void onSharedPreferenceChanged(SharedPreferences sharedPreferences, String key) {
        if (Settings.PREF_INPUT_METHOD.equals(key)
                || Settings.PREF_PUSH_BUTTON_HIDE_KEY.equals(key)
                || Settings.PREF_PTT_BUTTON_HEIGHT.equals(key))
            configureInput();
    }

    @Override
    public ChatTarget getChatTarget() {
        return mChatTarget;
    }

    @Override
    public void setChatTarget(ChatTarget target) {
        mChatTarget = target;
        for (OnChatTargetSelectedListener listener : mChatTargetListeners)
            listener.onChatTargetSelected(target);
    }

    @Override
    public void registerChatTargetListener(OnChatTargetSelectedListener listener) {
        mChatTargetListeners.add(listener);
    }

    @Override
    public void unregisterChatTargetListener(OnChatTargetSelectedListener listener) {
        mChatTargetListeners.remove(listener);
    }

    private static final int PAGE_COUNT = 3;
    private static final int PAGE_MAPS = 2;

    /** Shows the map page (phone layout); the tablet layout shows the map already. */
    public void showMapsPage() {
        if (mViewPager != null) {
            mViewPager.setCurrentItem(PAGE_MAPS, false);
        }
    }

    private String pageTitle(int position) {
        switch (position) {
            case 0:
                return getString(R.string.channel);
            case 1:
                return getString(R.string.chat);
            default:
                return getString(R.string.maps);
        }
    }

    private class ChannelPagerAdapter extends FragmentStateAdapter {

        ChannelPagerAdapter() {
            // Tie the pages to the view lifecycle: the view is recreated, the fragment is not.
            super(ChannelFragment.this.getChildFragmentManager(),
                    ChannelFragment.this.getViewLifecycleOwner().getLifecycle());
        }

        @NonNull
        @Override
        public Fragment createFragment(int position) {
            Fragment fragment;
            Bundle args = new Bundle();
            switch (position) {
                case 0:
                    fragment = new ChannelListFragment();
                    args.putBoolean("pinned", isShowingPinnedChannels());
                    break;
                case 1:
                    fragment = new ChannelChatFragment();
                    break;
                default:
                    fragment = new ChannelMapsFragment();
                    break;
            }
            fragment.setArguments(args);
            return fragment;
        }

        @Override
        public int getItemCount() {
            return PAGE_COUNT;
        }
    }
}
