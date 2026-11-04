package com.uniguard.ptt_app.service;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import com.uniguard.humla.protocol.AudioHandler;
import com.uniguard.ptt_app.Constants;
import com.uniguard.ptt_app.data.models.response.ActivityResponse;
import com.uniguard.ptt_app.network.ApiCallback;
import com.uniguard.ptt_app.network.ApiError;
import com.uniguard.ptt_app.repository.UserRepository;

/**
 * Records what the user says while pushing to talk into a WAV file and uploads it as a voice
 * note when the button is released. Owned by {@link MumlaService}.
 */
class VoiceNoteRecorder {
    private static final String TAG = "VoiceNoteRecorder";
    private static final int SAMPLE_RATE = 48000;
    private static final int CHANNELS = 1;
    private static final int BITS_PER_SAMPLE = 16;

    private final Context mContext;
    private final SharedPreferences mPreferences;
    private final UserRepository mUserRepository = new UserRepository();

    @Nullable
    private AudioHandler mAudioHandler;
    @Nullable
    private FileOutputStream mOutput;
    @Nullable
    private File mFile;

    VoiceNoteRecorder(@NonNull Context context) {
        mContext = context.getApplicationContext();
        mPreferences = PreferenceManager.getDefaultSharedPreferences(mContext);
    }

    /** Starts capturing from {@code handler}. Does nothing (but logs) if it cannot. */
    void start(@Nullable AudioHandler handler) {
        String name = mPreferences.getString(Constants.PREF_NAME, null);
        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
        File file = new File(mContext.getExternalFilesDir(null), name + "_" + timestamp + ".wav");

        try {
            Log.d(TAG, "Creating file at: " + file.getAbsolutePath());
            FileOutputStream out = new FileOutputStream(file);
            out.write(WavHeader.build(0, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE));
            mFile = file;
            mOutput = out;

            if (handler == null) {
                Log.e(TAG, "AudioHandler is null");
                return;
            }
            mAudioHandler = handler;
            handler.setRecordListener((frame, frameSize) -> {
                try {
                    FileOutputStream stream = mOutput;
                    if (stream != null) {
                        byte[] bytes = new byte[frame.length * 2];
                        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(frame);
                        stream.write(bytes);
                    }
                } catch (IOException e) {
                    Log.e(TAG, "Error writing audio data", e);
                }
            });
            handler.startFileRecording();
            Log.d(TAG, "Started file recording");
        } catch (IOException e) {
            Log.e(TAG, "Error starting recording", e);
        }
    }

    /** Stops capturing, finalizes the file and uploads it. */
    void stopAndUpload() {
        AudioHandler handler = mAudioHandler;
        if (handler != null) {
            handler.stopFileRecording();
            handler.setRecordListener(null);
            Log.d(TAG, "Stopped file recording");
        }

        FileOutputStream out = mOutput;
        File file = mFile;
        mOutput = null;
        if (out == null || file == null) {
            return;
        }

        try {
            long audioLength = out.getChannel().size() - WavHeader.SIZE;
            // Rewrite the header now that the real length is known.
            out.getChannel().position(0);
            out.write(WavHeader.build(audioLength, SAMPLE_RATE, CHANNELS, BITS_PER_SAMPLE));
            out.close();
        } catch (IOException e) {
            Log.e(TAG, "Error stopping recording", e);
            return;
        }

        if (!file.exists()) {
            Log.e(TAG, "File does not exist: " + file.getAbsolutePath());
            return;
        }
        Log.d(TAG, "File exists, size: " + file.length() + " bytes");
        if (mPreferences.getString(Constants.PREF_TOKEN, null) == null) {
            Log.e(TAG, "Token is null, cannot upload file");
            return;
        }
        mUserRepository.postActivity("Saving voice note", file, new ApiCallback<ActivityResponse>() {
            @Override
            public void onSuccess(@NonNull ActivityResponse response) {
                Log.d(TAG, "File uploaded successfully");
                if (!file.delete()) {
                    Log.e(TAG, "Failed to delete voice record file");
                }
            }

            @Override
            public void onError(@NonNull ApiError error) {
                Log.e(TAG, "Failed to post activity: " + error.getMessage(), error);
            }
        });
    }
}
