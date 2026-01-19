package com.uniguard.ptt_app.preference;

import static java.util.Objects.requireNonNull;

import android.os.Bundle;

import androidx.preference.Preference;

import com.uniguard.ptt_app.BuildConfig;
import com.uniguard.ptt_app.R;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class AboutSettingsFragment extends MumlaPreferenceFragment {
    private static final String VERSION_KEY = "version";

    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.settings_about, rootKey);

        String details = "";
        if (BuildConfig.FLAVOR.equals("beta")) {
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
            df.setTimeZone(TimeZone.getTimeZone("UTC"));
            details = String.format("Beta flavor with versioncode %s\nBuildtime %s UTC",
                    BuildConfig.VERSION_CODE, df.format(new Date(BuildConfig.TIMESTAMP)));
        } else if (BuildConfig.FLAVOR.equals("donation")) {
            details = String.format("\n*) %s", getString(R.string.donation_thanks));
        }

        Preference versionPreference = getPreferenceScreen().findPreference(VERSION_KEY);
        requireNonNull(versionPreference).setSummary(String.format("%s\n%s", BuildConfig.VERSION_NAME, details));


    }
}

