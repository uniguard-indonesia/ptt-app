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

import androidx.core.content.res.ResourcesCompat;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Drawable.ConstantState;
import android.os.RemoteException;
import android.util.DisplayMetrics;
import android.util.Log;
import com.google.android.material.color.MaterialColors;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

import com.uniguard.humla.HumlaService;
import com.uniguard.humla.IHumlaService;
import com.uniguard.humla.IHumlaSession;
import com.uniguard.humla.model.IChannel;
import com.uniguard.humla.model.IUser;
import com.uniguard.humla.util.VoiceTargetMode;
import com.uniguard.humla.model.WhisperTarget;
import com.uniguard.humla.model.Server;
import com.uniguard.humla.model.TalkState;
import com.uniguard.humla.util.HumlaDisconnectedException;
import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.db.MumlaDatabase;
import com.uniguard.ptt_app.drawable.CircleDrawable;
import com.uniguard.ptt_app.service.MumlaService;

/**
 * Created by andrew on 31/07/13.
 */
public class ChannelListAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder>
        implements UserMenu.IUserLocalStateListener {
    private static final String TAG = ChannelListAdapter.class.getName();

    // Set particular bits to make the integer-based model item ids unique.
    public static final long CHANNEL_ID_MASK = (0x1L << 32);
    public static final long USER_ID_MASK = (0x1L << 33);

    private Context mContext;
    private IHumlaService mService;
    private MumlaDatabase mDatabase;
    private List<Integer> mRootChannels;
    private List<Node> mNodes;
    /**
     * A mapping of user-set channel expansions.
     * If a key is not mapped, default to hiding empty channels.
     */
    private HashMap<Integer, Boolean> mExpandedChannels;
    private OnUserClickListener mUserClickListener;
    private OnChannelClickListener mChannelClickListener;
    private boolean mShowChannelUserCount;
    private final FragmentManager mFragmentManager;

    public ChannelListAdapter(Context context, IHumlaService service, MumlaDatabase database,
            FragmentManager fragmentManager, boolean showPinnedOnly,
            boolean showChannelUserCount) throws RemoteException {
        setHasStableIds(true);
        mContext = context;
        mService = service;
        mDatabase = database;
        mFragmentManager = fragmentManager;
        mShowChannelUserCount = showChannelUserCount;

        mRootChannels = new ArrayList<Integer>();
        if (showPinnedOnly) {
            mRootChannels = mDatabase.getPinnedChannels(mService.getTargetServer().getId());
        } else {
            mRootChannels.add(0);
        }

        // Construct channel tree
        mNodes = new ArrayList<Node>();
        mExpandedChannels = new HashMap<Integer, Boolean>();
        updateChannels();
    }

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup viewGroup, int viewType) {
        LayoutInflater inflater = (LayoutInflater) mContext.getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        View view = inflater.inflate(viewType, viewGroup, false);
        if (viewType == R.layout.channel_row) {
            return new ChannelViewHolder(view);
        } else if (viewType == R.layout.channel_user_row) {
            return new UserViewHolder(view);
        }
        return null;
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder viewHolder, int position) {
        final Node node = mNodes.get(position);
        if (node.isChannel()) {
            final IChannel channel = node.getChannel();
            final ChannelViewHolder cvh = (ChannelViewHolder) viewHolder;
            highlightIfWhisperTarget(cvh.itemView, isShoutTarget(channel));
            cvh.itemView.setOnClickListener(v -> {
                if (mChannelClickListener != null) {
                    mChannelClickListener.onChannelClick(channel);
                }
            });

            final boolean expandUsable = channel.getSubchannels().size() > 0 ||
                    channel.getSubchannelUserCount() > 0;
            cvh.mChannelExpandToggle.setImageResource(
                    node.isExpanded() ? R.drawable.ic_action_expanded : R.drawable.ic_action_collapsed);
            cvh.mChannelExpandToggle.setOnClickListener(v -> {
                mExpandedChannels.put(channel.getId(), !node.isExpanded());
                updateChannels();
            });
            // Dim channel expand toggle when no subchannels exist
            cvh.mChannelExpandToggle.setEnabled(expandUsable);
            cvh.mChannelExpandToggle.setVisibility(expandUsable ? View.VISIBLE : View.INVISIBLE);

            cvh.mChannelName.setText(channel.getName());

            int nameTypeface = Typeface.NORMAL;
            if (mService != null && mService.isConnected()) {
                IHumlaSession session = mService.HumlaSession();
                IChannel ourChan = null;
                try {
                    ourChan = session.getSessionChannel();
                } catch (IllegalStateException e) {
                    Log.d(TAG, "exception in onBindViewHolder: " + e);
                }
                if (ourChan != null) {
                    if (channel.equals(ourChan)) {
                        nameTypeface |= Typeface.BOLD;
                        // Always italicize our current channel if it has a link.
                        if (channel.getLinks().size() > 0) {
                            nameTypeface |= Typeface.ITALIC;
                        }
                    }
                    // Italicize channels in a link with our current channel.
                    if (channel.getLinks().contains(ourChan)) {
                        nameTypeface |= Typeface.ITALIC;
                    }
                }
            }
            cvh.mChannelName.setTypeface(null, nameTypeface);

            if (mShowChannelUserCount) {
                cvh.mChannelUserCount.setVisibility(View.VISIBLE);
                int userCount = channel.getSubchannelUserCount();
                cvh.mChannelUserCount.setText(String.valueOf(userCount));
            } else {
                cvh.mChannelUserCount.setVisibility(View.GONE);
            }

            // Pad the view depending on channel's nested level.
            DisplayMetrics metrics = mContext.getResources().getDisplayMetrics();
            float margin = node.getDepth() * TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 25, metrics);
            cvh.mChannelHolder.setPadding((int) margin,
                    cvh.mChannelHolder.getPaddingTop(),
                    cvh.mChannelHolder.getPaddingRight(),
                    cvh.mChannelHolder.getPaddingBottom());

            cvh.mJoinButton.setOnClickListener(v -> {
                if (mService != null && mService.isConnected()) {
                    mService.HumlaSession().joinChannel(channel.getId());
                }
            });

            cvh.mMoreButton.setOnClickListener(v -> {
                ChannelMenu menu = new ChannelMenu(mContext, channel, mService, mDatabase, mFragmentManager);
                menu.showPopup(v);
            });

            cvh.itemView.setOnLongClickListener(v -> {
                cvh.mMoreButton.performClick();
                return true;
            });
        } else if (node.isUser()) {
            final IUser user = node.getUser();
            final UserViewHolder uvh = (UserViewHolder) viewHolder;
            uvh.itemView.setOnClickListener(v -> {
                if (mUserClickListener != null) {
                    mUserClickListener.onUserClick(user);
                }
            });

            uvh.mUserName.setText(user.getName());
            highlightIfWhisperTarget(uvh.itemView, isWhisperTarget(user));

            final int typefaceStyle;

            int selfSession = -1;
            try {
                if (mService != null) {
                    selfSession = mService.HumlaSession().getSessionId();
                }
            } catch (HumlaDisconnectedException | IllegalStateException e) {
                Log.d(TAG, "exception in onBindViewHolder: " + e);
            }

            if (mService != null && mService.isConnected() && user.getSession() == selfSession) {
                typefaceStyle = Typeface.BOLD;
            } else {
                typefaceStyle = Typeface.NORMAL;
            }
            uvh.mUserName.setTypeface(null, typefaceStyle);

            uvh.mUserTalkHighlight.setImageDrawable(getTalkStateDrawable(user));

            // Pad the view depending on channel's nested level.
            DisplayMetrics metrics = mContext.getResources().getDisplayMetrics();
            float margin = (node.getDepth() + 1) * TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 25, metrics);
            uvh.mUserHolder.setPadding((int) margin,
                    uvh.mUserHolder.getPaddingTop(),
                    uvh.mUserHolder.getPaddingRight(),
                    uvh.mUserHolder.getPaddingBottom());

            uvh.mMoreButton.setOnClickListener(v -> {
                UserMenu menu = new UserMenu(mContext, user, (MumlaService) mService,
                        mFragmentManager, ChannelListAdapter.this);
                if (mUserClickListener != null) {
                    menu.setOnMessageListener(() -> mUserClickListener.onUserMessage(user));
                    menu.setOnMapListener(() -> mUserClickListener.onUserShowOnMap(user));
                }
                menu.showPopup(v);
            });

            uvh.itemView.setOnLongClickListener(v -> {
                uvh.mMoreButton.performClick();
                return true;
            });
        }
    }

    @Override
    public int getItemCount() {
        return mNodes.size();
    }

    @Override
    public int getItemViewType(int position) {
        Node node = mNodes.get(position);
        if (node.isChannel()) {
            return R.layout.channel_row;
        } else if (node.isUser()) {
            return R.layout.channel_user_row;
        } else {
            return 0;
        }
    }

    @Override
    public long getItemId(int position) {
        try {
            return mNodes.get(position).getId();
        } catch (RemoteException e) {
            e.printStackTrace();
        }
        return -1;
    }

    /**
     * Updates the channel tree model.
     * To be used after any channel tree modifications.
     */
    public void updateChannels() {
        if (mService == null || !mService.isConnected()) {
            return;
        }

        IHumlaSession session = mService.HumlaSession();
        List<Node> fresh = new ArrayList<Node>();
        int ourChannelId = -1;
        int selfSession = -1;
        try {
            for (int cid : mRootChannels) {
                IChannel channel = session.getChannel(cid);
                if (channel != null) {
                    constructNodes(null, channel, 0, fresh);
                }
            }
            IChannel ours = session.getSessionChannel();
            if (ours != null) ourChannelId = ours.getId();
            selfSession = session.getSessionId();
        } catch (IllegalStateException | HumlaDisconnectedException e) {
            Log.d(TAG, "exception in updateChannels: " + e);
        }
        // The model objects change in place, so remember what each row looks like right now.
        for (Node node : fresh) {
            node.snapshot(ourChannelId, selfSession);
        }

        // Tell the list exactly what was inserted, removed, moved or changed instead of
        // rebinding every row.
        final List<Node> old = mNodes;
        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new NodeDiff(old, fresh));
        mNodes = fresh;
        diff.dispatchUpdatesTo(this);
    }

    private static class NodeDiff extends DiffUtil.Callback {
        private final List<Node> mOld;
        private final List<Node> mNew;

        NodeDiff(List<Node> oldNodes, List<Node> newNodes) {
            mOld = oldNodes;
            mNew = newNodes;
        }

        @Override
        public int getOldListSize() {
            return mOld.size();
        }

        @Override
        public int getNewListSize() {
            return mNew.size();
        }

        @Override
        public boolean areItemsTheSame(int oldPosition, int newPosition) {
            try {
                return mOld.get(oldPosition).getId().equals(mNew.get(newPosition).getId());
            } catch (RemoteException e) {
                return false;
            }
        }

        @Override
        public boolean areContentsTheSame(int oldPosition, int newPosition) {
            return mOld.get(oldPosition).mSignature.equals(mNew.get(newPosition).mSignature);
        }
    }

    /**
     * Update a user's state icon
     * 
     * @param user The user to update.
     * @param view The view containing this adapter.
     */
    public void updateUserStates(IUser user, RecyclerView view) {
        long itemId = user.getSession() | USER_ID_MASK;
        UserViewHolder uvh = (UserViewHolder) view.findViewHolderForItemId(itemId);
        if (uvh != null) {
            Drawable newState = getTalkStateDrawable(user);
            ConstantState state = uvh.mUserTalkHighlight.getDrawable().getCurrent().getConstantState();
            if (state != null && !state.equals(newState.getConstantState())) {
                uvh.mUserTalkHighlight.setImageDrawable(newState);
            }
        }
    }

    private Drawable getTalkStateDrawable(IUser user) {
        Resources resources = mContext.getResources();
        if (user.isSelfDeafened()) {
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_deafened, null);
        } else if (user.isDeafened()) {
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_server_deafened, null);
        } else if (user.isSelfMuted()) {
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_muted, null);
        } else if (user.isMuted()) {
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_server_muted, null);
        } else if (user.isSuppressed()) {
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_suppressed, null);
        } else if (user.getTalkState() == TalkState.TALKING
                || user.getTalkState() == TalkState.SHOUTING
                || user.getTalkState() == TalkState.WHISPERING) {
            // TODO whisper and shouting?
            return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_talking_on, null);
        } else {
            // Passive drawables
            if (user.getTexture() != null) {
                // FIXME: cache bitmaps
                Bitmap bitmap = BitmapFactory.decodeByteArray(user.getTexture(), 0, user.getTexture().length);
                // yes, decoding can fail
                if (bitmap != null) {
                    return new CircleDrawable(mContext.getResources(), bitmap);
                }
            }
        }
        // "default" symbol, used also if bitmap decoding fails
        return ResourcesCompat.getDrawable(resources, R.drawable.outline_circle_talking_off, null);
    }

    public int getUserPosition(int session) {
        long itemId = session | USER_ID_MASK;
        for (int i = 0; i < mNodes.size(); i++) {
            Node node = mNodes.get(i);
            try {
                if (node.getId() == itemId) {
                    return i;
                }
            } catch (RemoteException e) {
                e.printStackTrace();
            }
        }
        return -1;
    }

    public int getChannelPosition(int channelId) {
        long itemId = channelId | CHANNEL_ID_MASK;
        for (int i = 0; i < mNodes.size(); i++) {
            Node node = mNodes.get(i);
            try {
                if (node.getId() == itemId) {
                    return i;
                }
            } catch (RemoteException e) {
                e.printStackTrace();
            }
        }
        return -1;
    }

    /** Whether the user is the one the talk button currently whispers to. */
    private boolean isWhisperTarget(IUser user) {
        try {
            if (mService != null && mService.isConnected()) {
                IHumlaSession session = mService.HumlaSession();
                if (session.getVoiceTargetMode() == VoiceTargetMode.WHISPER) {
                    WhisperTarget target = session.getWhisperTarget();
                    return target instanceof WhisperTargetUser
                            && ((WhisperTargetUser) target).getSession() == user.getSession();
                }
            }
        } catch (HumlaDisconnectedException | IllegalStateException e) {
            Log.d(TAG, "exception in isWhisperTarget: " + e);
        }
        return false;
    }

    /** Whether the talk button currently shouts to this channel. */
    private boolean isShoutTarget(IChannel channel) {
        try {
            if (mService != null && mService.isConnected()) {
                IHumlaSession session = mService.HumlaSession();
                if (session.getVoiceTargetMode() == VoiceTargetMode.WHISPER) {
                    WhisperTarget target = session.getWhisperTarget();
                    return target instanceof ShoutTarget
                            && ((ShoutTarget) target).getChannelId() == channel.getId();
                }
            }
        } catch (HumlaDisconnectedException | IllegalStateException e) {
            Log.d(TAG, "exception in isShoutTarget: " + e);
        }
        return false;
    }

    /** Tints the row of the whisper target; any other row gets the usual ripple background back. */
    private void highlightIfWhisperTarget(View row, boolean target) {
        if (target) {
            row.setBackgroundColor(MaterialColors.getColor(row,
                    com.google.android.material.R.attr.colorSecondaryContainer, Color.LTGRAY));
            return;
        }
        TypedValue ripple = new TypedValue();
        if (row.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            row.setBackgroundResource(ripple.resourceId);
        }
    }

    /** Re-binds the rows after the whisper target changed. */
    public void refreshWhisperTarget() {
        notifyItemRangeChanged(0, getItemCount());
    }

    public void setOnUserClickListener(OnUserClickListener listener) {
        mUserClickListener = listener;
    }

    public void setOnChannelClickListener(OnChannelClickListener listener) {
        mChannelClickListener = listener;
    }

    /**
     * Sets whether to show the channel user count in a channel row.
     */
    public void setShowChannelUserCount(boolean showUserCount) {
        mShowChannelUserCount = showUserCount;
        notifyItemRangeChanged(0, getItemCount());
    }

    /**
     * Recursively creates a list of {@link Node}s representing the channel
     * hierarchy.
     * 
     * @param parent  The parent node to propagate under.
     * @param channel The parent channel.
     * @param depth   The current depth of the subtree.
     * @param nodes   An accumulator to store generated nodes into.
     */
    private void constructNodes(Node parent, IChannel channel, int depth,
            List<Node> nodes) {
        Node channelNode = new Node(parent, depth, channel);
        nodes.add(channelNode);

        Boolean expandSetting = mExpandedChannels.get(channel.getId());
        if ((expandSetting == null && channel.getSubchannelUserCount() == 0)
                || (expandSetting != null && !expandSetting)) {
            channelNode.setExpanded(false);
            return; // Skip adding children of contracted/empty channels.
        }

        for (IUser user : channel.getUsers()) {
            if (user == null) {
                continue;
            }
            nodes.add(new Node(channelNode, depth, user));
        }
        for (IChannel subc : channel.getSubchannels()) {
            constructNodes(channelNode, subc, depth + 1, nodes);
        }
    }

    /**
     * Changes the service backing the adapter. Updates the list as well.
     * 
     * @param service The new service to retrieve channels from.
     */
    public void setService(IHumlaService service) {
        mService = service;
        if (service.getConnectionState() == HumlaService.ConnectionState.CONNECTED) {
            updateChannels();
        }
    }

    @Override
    public void onLocalUserStateUpdated(final IUser user) {
        notifyItemRangeChanged(0, getItemCount());

        // Add or remove registered user from local mute history
        final Server server = mService.getTargetServer();

        if (user.getUserId() >= 0 && server.isSaved()) {
            new Thread(() -> {
                if (user.isLocalMuted()) {
                    mDatabase.addLocalMutedUser(server.getId(), user.getUserId());
                } else {
                    mDatabase.removeLocalMutedUser(server.getId(), user.getUserId());
                }
                if (user.isLocalIgnored()) {
                    mDatabase.addLocalIgnoredUser(server.getId(), user.getUserId());
                } else {
                    mDatabase.removeLocalIgnoredUser(server.getId(), user.getUserId());
                }
            }).start();
        }
    }

    private static class UserViewHolder extends RecyclerView.ViewHolder {
        public LinearLayout mUserHolder;
        public TextView mUserName;
        // public ImageView mUserAvatar;
        public ImageView mUserTalkHighlight;
        public ImageView mMoreButton;

        public UserViewHolder(View itemView) {
            super(itemView);
            mUserHolder = (LinearLayout) itemView.findViewById(R.id.user_row_title);
            mUserTalkHighlight = (ImageView) itemView.findViewById(R.id.user_row_talk_highlight);
            mUserName = (TextView) itemView.findViewById(R.id.user_row_name);
            mMoreButton = (ImageView) itemView.findViewById(R.id.user_row_more);
        }
    }

    private static class ChannelViewHolder extends RecyclerView.ViewHolder {
        public LinearLayout mChannelHolder;
        public ImageView mChannelExpandToggle;
        public TextView mChannelName;
        public TextView mChannelUserCount;
        public ImageView mJoinButton;
        public ImageView mMoreButton;

        public ChannelViewHolder(View itemView) {
            super(itemView);
            mChannelHolder = (LinearLayout) itemView.findViewById(R.id.channel_row_title);
            mChannelExpandToggle = (ImageView) itemView.findViewById(R.id.channel_row_expand);
            mChannelName = (TextView) itemView.findViewById(R.id.channel_row_name);
            mChannelUserCount = (TextView) itemView.findViewById(R.id.channel_row_count);
            mJoinButton = (ImageView) itemView.findViewById(R.id.channel_row_join);
            mMoreButton = (ImageView) itemView.findViewById(R.id.channel_row_more);
        }
    }

    /**
     * An arbitrary node in the channel-user hierarchy.
     * Can be either a channel or user.
     */
    private static class Node {
        private Node mParent;
        private IChannel mChannel;
        private IUser mUser;
        private int mDepth;
        private boolean mExpanded;
        /** What this row showed when the list was built; used to find rows that need rebinding. */
        private String mSignature = "";

        void snapshot(int ourChannelId, int selfSession) {
            if (mChannel != null) {
                mSignature = "c|" + mChannel.getName() + "|" + mChannel.getSubchannelUserCount()
                        + "|" + mChannel.getSubchannels().size() + "|" + mChannel.getLinks().size()
                        + "|" + mExpanded + "|" + mDepth + "|" + (mChannel.getId() == ourChannelId);
            } else if (mUser != null) {
                byte[] texture = mUser.getTexture();
                mSignature = "u|" + mUser.getName() + "|" + mDepth + "|" + (mUser.getSession() == selfSession)
                        + "|" + mUser.isSelfDeafened() + "|" + mUser.isDeafened() + "|" + mUser.isSelfMuted()
                        + "|" + mUser.isMuted() + "|" + mUser.isSuppressed() + "|" + mUser.getTalkState()
                        + "|" + (texture == null ? 0 : texture.length);
            }
        }

        public Node(Node parent, int depth, IChannel channel) {
            mParent = parent;
            mChannel = channel;
            mDepth = depth;
            mExpanded = true;
        }

        public Node(Node parent, int depth, IUser user) {
            mParent = parent;
            mUser = user;
            mDepth = depth;
        }

        public boolean isChannel() {
            return mChannel != null;
        }

        public boolean isUser() {
            return mUser != null;
        }

        public Node getParent() {
            return mParent;
        }

        public IChannel getChannel() {
            return mChannel;
        }

        public IUser getUser() {
            return mUser;
        }

        public Long getId() throws RemoteException {
            // Apply flags to differentiate integer-length identifiers
            if (isChannel()) {
                return CHANNEL_ID_MASK | mChannel.getId();
            } else if (isUser()) {
                return USER_ID_MASK | mUser.getSession();
            }
            return null;
        }

        public int getDepth() {
            return mDepth;
        }

        public boolean isExpanded() {
            return mExpanded;
        }

        public void setExpanded(boolean expanded) {
            mExpanded = expanded;
        }
    }
}
