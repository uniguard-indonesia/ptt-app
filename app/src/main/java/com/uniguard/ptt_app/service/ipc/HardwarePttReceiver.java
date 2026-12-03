package com.uniguard.ptt_app.service.ipc;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;

import com.uniguard.ptt_app.service.IMumlaService;

/**
 * Talk key of the TYT TP-760 radio. The radio sends a broadcast when the PTT key goes down and up,
 * which also arrives while the screen is locked, unlike a key event that only reaches the visible
 * activity. See the vendor's "TP760 key Value" document.
 */
public class HardwarePttReceiver extends BroadcastReceiver {
    public static final String ACTION_PTT_DOWN = "unipro.hotkey.ptt.down";
    public static final String ACTION_PTT_UP = "unipro.hotkey.ptt.up";

    private final IMumlaService mService;

    public HardwarePttReceiver(IMumlaService service) {
        mService = service;
    }

    public static IntentFilter filter() {
        IntentFilter filter = new IntentFilter(ACTION_PTT_DOWN);
        filter.addAction(ACTION_PTT_UP);
        return filter;
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ACTION_PTT_DOWN.equals(action)) {
            mService.onTalkKeyDown();
        } else if (ACTION_PTT_UP.equals(action)) {
            mService.onTalkKeyUp();
        }
    }
}
