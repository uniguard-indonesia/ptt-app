package com.uniguard.ptt_app.preference;

import static com.uniguard.ptt_app.Settings.PREF_LANGUAGE;

import static java.util.Locale.forLanguageTag;

import android.os.Bundle;

import androidx.preference.ListPreference;

import com.uniguard.ptt_app.R;

import java.util.Locale;

public class AppearanceSettingsFragment extends MumlaPreferenceFragment {
    @Override
    public void onCreatePreferences(Bundle savedInstanceState, String rootKey) {
        setPreferencesFromResource(R.xml.settings_appearance, rootKey);

        ListPreference languagePreference = findPreference(PREF_LANGUAGE);
        if (languagePreference != null) {
            String[] codes = getResources().getStringArray(R.array.languageValues);
            String[] listNames = new String[codes.length + 1];
            String[] listCodes = new String[codes.length + 1];
            listNames[0] = getString(R.string.language_system);
            listCodes[0] = "system";
            int dest = 1;
            for (String code : codes) {
                Locale locale = forLanguageTag(code);
                listNames[dest] = locale.getDisplayName(locale);
                listCodes[dest] = code;
                dest++;
            }
            languagePreference.setEntries(listNames);
            languagePreference.setEntryValues(listCodes);
        }

    }
}
