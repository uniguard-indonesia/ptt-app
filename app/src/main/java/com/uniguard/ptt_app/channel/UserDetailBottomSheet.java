package com.uniguard.ptt_app.channel;

import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import com.uniguard.ptt_app.R;
import com.uniguard.ptt_app.data.models.Position;
import com.uniguard.ptt_app.data.models.User;

/** Details of one user on the map, with copy and open-in-maps actions. */
public class UserDetailBottomSheet extends BottomSheetDialogFragment {
    private static final String ARG_USER = "user";

    public static UserDetailBottomSheet newInstance(@NonNull User user) {
        UserDetailBottomSheet sheet = new UserDetailBottomSheet();
        Bundle args = new Bundle();
        args.putParcelable(ARG_USER, user);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    @SuppressWarnings("deprecation") // typed getParcelable needs API 33
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.sheet_user_detail, container, false);

        User user = requireArguments().getParcelable(ARG_USER);
        if (user == null) {
            dismiss();
            return view;
        }

        String name = user.getName() != null && !user.getName().isEmpty() ? user.getName() : user.getEmail();
        ((TextView) view.findViewById(R.id.user_avatar)).setText(initials(name));
        ((TextView) view.findViewById(R.id.user_name)).setText(name != null ? name : "-");
        ((TextView) view.findViewById(R.id.user_email)).setText(user.getEmail() != null ? user.getEmail() : "-");

        Position position = user.getPosition();
        String lat = position != null ? position.getLatitude() : null;
        String lon = position != null ? position.getLongitude() : null;
        boolean hasCoordinates = lat != null && lon != null;
        ((TextView) view.findViewById(R.id.user_coordinates)).setText(hasCoordinates ? lat + ", " + lon : "-");

        long seenAt = position != null ? UserTimeFormat.parseUtcMillis(position.getCreatedAt()) : -1;
        TextView lastSeen = view.findViewById(R.id.user_last_seen);
        if (seenAt > 0) {
            CharSequence relative = DateUtils.getRelativeTimeSpanString(seenAt, System.currentTimeMillis(),
                    DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE);
            lastSeen.setText(getString(R.string.user_last_seen_format, relative,
                    UserTimeFormat.formatAbsolute(seenAt, user.getCode())));
        } else {
            lastSeen.setText("-");
        }

        View copy = view.findViewById(R.id.action_copy_coordinates);
        View open = view.findViewById(R.id.action_open_in_maps);
        copy.setEnabled(hasCoordinates);
        open.setEnabled(hasCoordinates);
        if (hasCoordinates) {
            copy.setOnClickListener(v -> copyToClipboard(lat + ", " + lon));
            open.setOnClickListener(v -> openInMaps(lat, lon, name));
        }
        view.findViewById(R.id.action_close).setOnClickListener(v -> dismiss());
        return view;
    }

    static String initials(@Nullable String name) {
        if (name == null || name.trim().isEmpty()) {
            return "?";
        }
        String[] parts = name.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String second = parts.length > 1 ? parts[parts.length - 1].substring(0, 1) : "";
        return (first + second).toUpperCase(java.util.Locale.getDefault());
    }

    private void copyToClipboard(String text) {
        ClipboardManager clipboard = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        clipboard.setPrimaryClip(ClipData.newPlainText(getString(R.string.coordinates), text));
        Toast.makeText(requireContext(), R.string.coordinates_copied, Toast.LENGTH_SHORT).show();
    }

    private void openInMaps(String lat, String lon, @Nullable String label) {
        Uri uri = Uri.parse("geo:" + lat + "," + lon + "?q=" + lat + "," + lon + "(" + Uri.encode(label != null ? label : "") + ")");
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(requireContext(), R.string.no_maps_app, Toast.LENGTH_SHORT).show();
        }
    }
}
