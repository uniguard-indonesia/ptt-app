package com.uniguard.ptt_app.channel;

import com.uniguard.ptt_app.channel.viewmodel.MapsViewModel;
import android.content.Context;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.User;

/**
 * Lists every user from the maps tab. Picking one highlights them on the map. Shares the
 * {@link MapsViewModel} of the parent maps fragment, so the list stays in sync with the map.
 */
public class UserListBottomSheet extends BottomSheetDialogFragment {
    private static final float HEIGHT_FRACTION = 0.6f;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_user_list, container, false);
        // A fixed height lets the list scroll inside the sheet instead of growing past the screen.
        int height = (int) (getResources().getDisplayMetrics().heightPixels * HEIGHT_FRACTION);
        ViewGroup.LayoutParams params = view.getLayoutParams(); // null: a bottom sheet has no container
        if (params == null) {
            params = new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height);
        } else {
            params.height = height;
        }
        view.setLayoutParams(params);

        MapsViewModel viewModel = new ViewModelProvider(requireParentFragment()).get(MapsViewModel.class);

        TextView title = view.findViewById(R.id.user_list_title);
        View empty = view.findViewById(R.id.user_list_empty);
        RecyclerView list = view.findViewById(R.id.user_list);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        UserAdapter adapter = new UserAdapter(user -> {
            viewModel.selectUser(user.getId());
            dismiss();
        });
        list.setAdapter(adapter);

        viewModel.getUsers().observe(getViewLifecycleOwner(), users -> {
            int count = users == null ? 0 : users.size();
            title.setText(getString(R.string.maps_users_title) + " · "
                    + getResources().getQuantityString(R.plurals.maps_user_count, count, count));
            empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
            adapter.submit(users);
        });
        return view;
    }

    private static final class UserAdapter extends RecyclerView.Adapter<UserAdapter.Holder> {
        interface OnUserClick {
            void onClick(@NonNull User user);
        }

        private final OnUserClick listener;
        private List<User> items = new ArrayList<>();

        UserAdapter(OnUserClick listener) {
            this.listener = listener;
        }

        void submit(@Nullable List<User> users) {
            List<User> sorted = users == null ? new ArrayList<>() : new ArrayList<>(users);
            Collections.sort(sorted, (a, b) -> name(a).compareToIgnoreCase(name(b)));
            final List<User> old = items;
            DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
                @Override
                public int getOldListSize() {
                    return old.size();
                }

                @Override
                public int getNewListSize() {
                    return sorted.size();
                }

                @Override
                public boolean areItemsTheSame(int o, int n) {
                    return old.get(o).getId() == sorted.get(n).getId();
                }

                @Override
                public boolean areContentsTheSame(int o, int n) {
                    return summary(old.get(o)).equals(summary(sorted.get(n)));
                }
            });
            items = sorted;
            diff.dispatchUpdatesTo(this);
        }

        /** What a row shows, to tell which rows actually changed. */
        private static String summary(User user) {
            String seen = user.getPosition() == null ? "" : String.valueOf(user.getPosition().getCreatedAt());
            return name(user) + "|" + user.getEmail() + "|" + (ChannelMapsFragment.pointOf(user) != null) + "|" + seen;
        }

        static String name(User user) {
            String name = user.getName() != null && !user.getName().isEmpty() ? user.getName() : user.getEmail();
            return name != null ? name : "";
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new Holder(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_user_row, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            User user = items.get(position);
            Context context = holder.itemView.getContext();
            String name = name(user);
            holder.avatar.setText(UserDetailBottomSheet.initials(name));
            holder.name.setText(name.isEmpty() ? "-" : name);

            boolean hasPosition = ChannelMapsFragment.pointOf(user) != null;
            long seenAt = user.getPosition() != null ? UserTimeFormat.parseUtcMillis(user.getPosition().getCreatedAt()) : -1;
            if (!hasPosition) {
                holder.subtitle.setText(R.string.maps_user_no_location_short);
            } else if (seenAt > 0) {
                holder.subtitle.setText(DateUtils.getRelativeTimeSpanString(seenAt, System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE));
            } else if (user.getEmail() != null) {
                holder.subtitle.setText(user.getEmail());
            } else {
                holder.subtitle.setText("");
            }

            holder.itemView.setAlpha(hasPosition ? 1f : 0.5f);
            holder.itemView.setOnClickListener(v -> listener.onClick(user));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class Holder extends RecyclerView.ViewHolder {
            final TextView avatar;
            final TextView name;
            final TextView subtitle;

            Holder(@NonNull View itemView) {
                super(itemView);
                avatar = itemView.findViewById(R.id.user_avatar);
                name = itemView.findViewById(R.id.user_name);
                subtitle = itemView.findViewById(R.id.user_subtitle);
            }
        }
    }
}
