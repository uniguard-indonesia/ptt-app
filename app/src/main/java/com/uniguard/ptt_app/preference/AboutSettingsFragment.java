package com.uniguard.ptt_app.preference;

import android.os.Bundle;
import com.uniguard.ptt_app.R;

public class AboutSettingsFragment extends MumlaPreferenceFragment {
    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.settings_about, rootKey);
        PreferenceHelpers.configureAboutPreferences(requireContext(), getPreferenceScreen());
    }
}

