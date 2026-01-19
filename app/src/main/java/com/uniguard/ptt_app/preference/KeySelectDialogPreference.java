package com.uniguard.ptt_app.preference;

import android.content.Context;
import android.util.AttributeSet;
import androidx.preference.DialogPreference;

import com.uniguard.ptt_app.R;

public class KeySelectDialogPreference extends DialogPreference {
    public KeySelectDialogPreference(Context context, AttributeSet attrs) {
        super(context, attrs);

        setDialogLayoutResource(R.layout.dialog_keyselect_preference);
    }
}
