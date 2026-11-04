package com.uniguard.ptt_app.preference;

import com.google.android.material.slider.Slider;
import static java.util.Objects.requireNonNull;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.preference.PreferenceDialogFragmentCompat;

import com.uniguard.ptt_app.R;

public class SeekBarPreferenceDialogFragment extends PreferenceDialogFragmentCompat {

    private TextView mValueView;
    private int mMultiplier;
    private int mMin;
    private int mCurrentValue;
    private String mSuffix;

    public static SeekBarPreferenceDialogFragment newInstance(String key) {
        final SeekBarPreferenceDialogFragment fragment = new SeekBarPreferenceDialogFragment();
        final Bundle b = new Bundle(1);
        b.putString(ARG_KEY, key);
        fragment.setArguments(b);
        return fragment;
    }

    @Override
    protected void onBindDialogView(@NonNull View view) {
        super.onBindDialogView(view);

        Slider slider = view.findViewById(R.id.seek_bar);
        mValueView = view.findViewById(R.id.seek_bar_value_view);

        SeekBarDialogPreference preference = (SeekBarDialogPreference) getPreference();

        mMultiplier = preference.mMultiplier;
        mMin = preference.mMin;
        mSuffix = preference.mSuffix;
        // The persisted value is always multiplied, but the default value in the XML is not (nor
        // are the min and max values in the XML). Make this variable contain the correct
        // multiplievalue in both cases.
        mCurrentValue = requireNonNull(preference.getSharedPreferences())
                .getInt(preference.getKey(), preference.mDefaultValue * mMultiplier);
        updateValueView();

        // Slider needs valueTo > valueFrom; the persisted value is multiplied, scale it down
        float from = mMin;
        float to = Math.max(preference.mMax, mMin + 1);
        float shown = Math.min(Math.max(mCurrentValue / mMultiplier, from), to);
        slider.setValueFrom(from);
        slider.setValueTo(to);
        slider.setStepSize(1f);
        slider.setValue(shown);

        slider.addOnChangeListener((s, value, fromUser) -> {
            if (fromUser) {
                mCurrentValue = Math.round(value) * mMultiplier;
                updateValueView();
            }
        });
    }

    private void updateValueView() {
        String t = String.valueOf(mCurrentValue);
        mValueView.setText(mSuffix == null ? t : t.concat(mSuffix));
    }

    @Override
    public void onDialogClosed(boolean positiveResult) {
        if (positiveResult) {
            SeekBarDialogPreference preference = (SeekBarDialogPreference) getPreference();
            // Persisting the multiplied value, as was always done
            if (preference.callChangeListener(mCurrentValue)) {
                requireNonNull(preference.getSharedPreferences())
                        .edit().putInt(preference.getKey(), mCurrentValue).apply();
            }
        }
    }
}
