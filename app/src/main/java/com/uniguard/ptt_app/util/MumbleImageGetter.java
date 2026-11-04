/*
 * Copyright (C) 2014 Andrew Comminos
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.uniguard.ptt_app.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.text.Html;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.util.Log;

import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLDecoder;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.uniguard.ptt_app.Settings;

/**
 * Implementation of ImageGetter designed for Mumble MOTDs and messages.
 * Reads base64-embedded images right away. External images are downloaded in the background
 * (never on the main thread): until one arrives {@link #getDrawable} returns null, and the
 * listener is told when it is ready so the text can be bound again. Caches the results.
 * Created by andrew on 07/02/14.
 */
public class MumbleImageGetter implements Html.ImageGetter {
    private static final String TAG = MumbleImageGetter.class.getName();

    /** The maximum image size in bytes to load. */
    private static final int MAX_LENGTH = 64000;
    private static final int TIMEOUT_MS = 5000;

    /** Called on the main thread when an external image finished loading. */
    public interface OnImageLoadedListener {
        void onImageLoaded();
    }

    private final Context mContext;
    private final Settings mSettings;
    private final Map<String, Drawable> mBitmapCache = new ConcurrentHashMap<>();
    private final Set<String> mLoading = Collections.newSetFromMap(new ConcurrentHashMap<>());
    @Nullable
    private final OnImageLoadedListener mListener;

    public MumbleImageGetter(Context context) {
        this(context, null);
    }

    public MumbleImageGetter(Context context, @Nullable OnImageLoadedListener listener) {
        mContext = context;
        mSettings = Settings.getInstance(context);
        mListener = listener;
    }

    @Override
    public Drawable getDrawable(String source) {
        Drawable cachedDrawable = mBitmapCache.get(source);
        if (cachedDrawable != null)
            return cachedDrawable;

        String decodedSource; // Decode from URL encoding
        try {
            decodedSource = URLDecoder.decode(source, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            e.printStackTrace();
            return null;
        }

        if (decodedSource.startsWith("data:image")) {
            try {
                Bitmap bitmap = getBase64Image(decodedSource.split(",")[1]);
                return cache(source, bitmap);
            } catch (IllegalArgumentException | ArrayIndexOutOfBoundsException e) {
                Log.w(TAG, "exception when decoding data:image: " + e.toString());
                return null;
            }
        }

        if (mSettings.shouldLoadExternalImages() && mLoading.add(source)) {
            AppExecutors.get().io().execute(() -> {
                Bitmap bitmap = getURLImage(decodedSource);
                AppExecutors.get().main().execute(() -> {
                    if (cache(source, bitmap) != null && mListener != null) {
                        mListener.onImageLoaded();
                    }
                });
            });
        }
        return null;
    }

    @Nullable
    private Drawable cache(String source, @Nullable Bitmap bitmap) {
        if (bitmap == null)
            return null;
        BitmapDrawable drawable = new BitmapDrawable(mContext.getResources(), bitmap);
        DisplayMetrics metrics = mContext.getResources().getDisplayMetrics(); // Use display metrics to scale image to
                                                                              // mdpi
        drawable.setBounds(0, 0, (int) ((float) drawable.getIntrinsicWidth() * metrics.density),
                (int) ((float) drawable.getIntrinsicHeight() * metrics.density));
        mBitmapCache.put(source, drawable);
        return drawable;
    }

    private Bitmap getBase64Image(String base64) throws IllegalArgumentException {
        byte[] src = Base64.decode(base64, Base64.DEFAULT);
        return BitmapFactory.decodeByteArray(src, 0, src.length);
    }

    /** Downloads an external image off the main thread; null if it is missing, too big or fails. */
    @Nullable
    private Bitmap getURLImage(String source) {
        HttpURLConnection conn = null;
        try {
            URLConnection connection = new URL(source).openConnection();
            if (!(connection instanceof HttpURLConnection))
                return null; // only http(s)
            conn = (HttpURLConnection) connection;
            conn.setConnectTimeout(TIMEOUT_MS);
            conn.setReadTimeout(TIMEOUT_MS);
            if (conn.getContentLength() > MAX_LENGTH)
                return null;
            try (InputStream in = conn.getInputStream()) {
                byte[] data = readBounded(in, MAX_LENGTH);
                return data == null ? null : BitmapFactory.decodeByteArray(data, 0, data.length);
            }
        } catch (IOException e) {
            Log.w(TAG, "Could not load image: " + e);
            return null;
        } finally {
            if (conn != null)
                conn.disconnect();
        }
    }

    /**
     * Reads the whole stream, but gives up (null) once it exceeds {@code max} bytes. The
     * advertised Content-Length can be missing or wrong, so the size is enforced while reading.
     */
    @Nullable
    static byte[] readBounded(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int total = 0;
        int read;
        while ((read = in.read(buffer)) != -1) {
            total += read;
            if (total > max)
                return null;
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
