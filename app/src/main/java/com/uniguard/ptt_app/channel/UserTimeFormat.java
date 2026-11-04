package com.uniguard.ptt_app.channel;

import androidx.annotation.Nullable;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Parses the backend's UTC timestamps (e.g. {@code 2026-11-04T04:46:47.103456Z}). */
public final class UserTimeFormat {
    private static final Pattern TIMESTAMP =
            Pattern.compile("^(\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2})(?:\\.\\d+)?Z?$");

    private UserTimeFormat() {
    }

    /** @return epoch millis, or -1 if the value is missing or not a recognised timestamp */
    public static long parseUtcMillis(@Nullable String value) {
        if (value == null) {
            return -1;
        }
        Matcher m = TIMESTAMP.matcher(value.trim());
        if (!m.matches()) {
            return -1;
        }
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date date = format.parse(m.group(1));
            return date == null ? -1 : date.getTime();
        } catch (ParseException e) {
            return -1;
        }
    }

    /** Absolute time in the user's own timezone code (falls back to the device timezone). */
    public static String formatAbsolute(long millis, @Nullable String timezoneCode) {
        SimpleDateFormat format = new SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.getDefault());
        format.setTimeZone(timezoneCode != null && !timezoneCode.isEmpty()
                ? TimeZone.getTimeZone(timezoneCode)
                : TimeZone.getDefault());
        return format.format(new Date(millis));
    }
}
